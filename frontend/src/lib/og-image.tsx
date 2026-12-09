import { readFile } from "node:fs/promises";
import path from "node:path";
import { ImageResponse } from "next/og";
import { OG_IMAGE_SIZE } from "@/lib/metadata";
import { SITE_NAME } from "@/lib/site";

/*
 * 공유용 미리보기 이미지를 그린다. 메신저나 SNS에 링크를 붙였을 때 보이는 그림이다.
 * 글마다 이미지를 준비하지 않고, 제목을 넣어 자동으로 만든다.
 *
 * 이미지는 브라우저가 아니라 서버가 그려서 CSS 파일과 Tailwind 이름(bg-bean 등)을 쓸 수 없다.
 * 그래서 색과 글자 크기를 globals.css에서 읽어 오고, 글꼴 파일을 직접 넘겨준다.
 * 값을 여기에 한 번 더 적지 않으려는 것이다. 디자인 시스템의 값은 globals.css에만 둔다.
 */

/** 이미지(1200×630)는 화면보다 커서 디자인 시스템의 크기를 두 배로 쓴다. */
const SCALE = 2;

/** 이미지를 그릴 때 쓰는 재료: globals.css에서 읽은 값과 글꼴 파일. */
type OgAssets = {
  color: { bg: string; ink: string; bean: string; beanDeep: string };
  wordmark: { fontSize: number; lineHeight: string };
  title: { fontSize: number; lineHeight: string; fontWeight: number };
  fonts: { juaLatin: Buffer; plexLatin: Buffer; plexKorean: Buffer };
};

/*
 * 파일을 읽어 재료를 만든다.
 * 경로는 풀어서 적는다. Next.js가 배포용 파일을 모을 때 이 경로를 보고 파일을 함께 담는다.
 */
async function readOgAssets(): Promise<OgAssets> {
  const [css, juaLatin, plexLatin, plexKorean] = await Promise.all([
    readFile(path.join(process.cwd(), "src/app/globals.css"), "utf8"),
    readFile(
      path.join(
        process.cwd(),
        "node_modules/@fontsource/jua/files/jua-latin-400-normal.woff",
      ),
    ),
    readFile(
      path.join(
        process.cwd(),
        "node_modules/@fontsource/ibm-plex-sans-kr/files/ibm-plex-sans-kr-latin-700-normal.woff",
      ),
    ),
    readFile(
      path.join(
        process.cwd(),
        "node_modules/@fontsource/ibm-plex-sans-kr/files/ibm-plex-sans-kr-korean-700-normal.woff",
      ),
    ),
  ]);

  /** globals.css에서 변수의 값을 읽는다. 같은 이름이 여러 번 나오면 첫 번째(밝은 모드)를 쓴다. */
  function cssValue(name: string): string {
    const match = new RegExp(`(?<![\\w-])--${name}:\\s*([^;]+);`).exec(css);
    if (match === null) {
      throw new Error(`globals.css에 --${name}이 없어요`);
    }
    return match[1].trim();
  }

  /** px로 적힌 값을 숫자로 읽어 이미지 크기에 맞게 키운다. */
  function scaledPx(name: string): number {
    return Number.parseFloat(cssValue(name)) * SCALE;
  }

  return {
    color: {
      bg: cssValue("bg"),
      ink: cssValue("ink"),
      bean: cssValue("bean"),
      beanDeep: cssValue("bean-deep"),
    },
    wordmark: {
      fontSize: scaledPx("text-wordmark"),
      lineHeight: `${scaledPx("text-wordmark--line-height")}px`,
    },
    title: {
      fontSize: scaledPx("text-h1"),
      lineHeight: `${scaledPx("text-h1--line-height")}px`,
      fontWeight: Number(cssValue("text-h1--font-weight")),
    },
    fonts: { juaLatin, plexLatin, plexKorean },
  };
}

/*
 * 파일은 요청과 상관없이 같아서 처음 그릴 때 한 번만 읽고 다음부터는 같은 것을 쓴다.
 *
 * 이 파일을 불러오는 순간에 읽으면 안 된다. 화면들도 메타 태그를 만들면서 이 파일을 함께 불러와서,
 * 읽기에 실패하면 공유용 이미지뿐 아니라 화면 전체가 500으로 응답한다.
 * 그릴 때 읽으면 실패해도 공유용 이미지 주소만 오류가 된다.
 * 실패한 결과는 남기지 않아서 다음 요청에 다시 읽는다.
 */
let ogAssets: Promise<OgAssets> | undefined;

function loadOgAssets(): Promise<OgAssets> {
  ogAssets ??= readOgAssets().catch((error: unknown) => {
    ogAssets = undefined;
    throw error;
  });
  return ogAssets;
}

/** 간격 눈금 한 칸(4px)을 이미지 크기에 맞게 키운 값. space(10)은 화면의 p-10에 해당한다. */
function space(step: 1 | 2 | 4 | 6 | 10 | 16): number {
  return step * 4 * SCALE;
}

/*
 * IBM Plex Sans KR은 영문 파일과 한글 파일이 나뉘어 있다.
 * 같은 이름으로 넘기면 한 파일만 쓰여서 이름을 다르게 붙이고, 글자마다 앞에서부터 찾게 한다.
 */
const PLEX_LATIN = "IBM Plex Sans KR Latin";
const PLEX_KOREAN = "IBM Plex Sans KR Korean";
const TITLE_FONT_FAMILY = `"${PLEX_LATIN}", "${PLEX_KOREAN}"`;

/** 제목이 길 때 보여 줄 최대 줄 수. 넘치면 말줄임표로 끝난다. */
const TITLE_MAX_LINES = 3;

/**
 * 블로그 이름과 큰 글자 한 덩이로 된 공유용 이미지를 만든다.
 * 글 상세는 글 제목을, 그 밖의 화면은 블로그 소개 문구를 넣는다.
 */
export async function renderOgImage(text: string): Promise<ImageResponse> {
  const { color, wordmark, title, fonts } = await loadOgAssets();
  return new ImageResponse(
    (
      <div
        style={{
          width: "100%",
          height: "100%",
          display: "flex",
          flexDirection: "column",
          justifyContent: "space-between",
          padding: space(10),
          backgroundColor: color.bg,
          borderBottom: `${space(4)}px solid ${color.bean}`,
          color: color.ink,
        }}
      >
        {/* 헤더의 블로그 이름과 같은 모양: 콩 모양 점과 이름 */}
        <div style={{ display: "flex", alignItems: "center", gap: space(2) }}>
          <div
            style={{
              width: space(4),
              height: space(4),
              borderRadius: "50%",
              backgroundColor: color.bean,
              border: `${SCALE}px solid ${color.beanDeep}`,
            }}
          />
          <div style={{ fontFamily: "Jua", ...wordmark }}>{SITE_NAME}</div>
        </div>

        <div
          style={{
            fontFamily: TITLE_FONT_FAMILY,
            ...title,
            // 한글 낱말 중간에서 줄이 바뀌지 않게 한다.
            wordBreak: "keep-all",
            // 줄 수 제한은 display가 block일 때만 적용된다. 기본값(flex)에서는 무시된다.
            display: "block",
            lineClamp: TITLE_MAX_LINES,
          }}
        >
          {text}
        </div>
      </div>
    ),
    {
      ...OG_IMAGE_SIZE,
      fonts: [
        { name: "Jua", data: fonts.juaLatin, weight: 400, style: "normal" },
        { name: PLEX_LATIN, data: fonts.plexLatin, weight: 700, style: "normal" },
        { name: PLEX_KOREAN, data: fonts.plexKorean, weight: 700, style: "normal" },
      ],
    },
  );
}
