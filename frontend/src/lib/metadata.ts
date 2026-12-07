import type { Metadata } from "next";
import { SITE_NAME, SITE_TAGLINE } from "@/lib/site";

/** 공유용 이미지의 표준 크기와 형식. 이미지를 그리는 쪽(og-image.tsx)과 메타 태그가 함께 쓴다. */
export const OG_IMAGE_SIZE = { width: 1200, height: 630 };
export const OG_IMAGE_CONTENT_TYPE = "image/png";

/** 글이 아닌 화면이 함께 쓰는 공유용 이미지의 설명. 이미지를 볼 수 없을 때 대신 읽힌다. */
export const SITE_OG_IMAGE_ALT = `${SITE_NAME}. ${SITE_TAGLINE}`;

/** 글이 아닌 화면이 함께 쓰는 공유용 이미지. app/opengraph-image.tsx가 이 주소에서 그린다. */
const SITE_OG_IMAGE = {
  url: "/opengraph-image",
  ...OG_IMAGE_SIZE,
  type: OG_IMAGE_CONTENT_TYPE,
  alt: SITE_OG_IMAGE_ALT,
};

type PageMetadataInput = {
  /** 화면 제목. 넣지 않으면 블로그 이름만 쓴다(홈). */
  title?: string;
  description: string;
  /** 이 화면의 대표 주소(canonical). 사이트 주소를 뺀 경로로 넣는다. 예: "/posts" */
  path: string;
  /** 글일 때만 넣는다. 공유용 정보에 발행 시각, 수정 시각, 태그가 함께 실린다. */
  article?: {
    publishedTime: string;
    modifiedTime?: string;
    tags: string[];
  };
};

/**
 * 한 화면의 메타 태그를 만든다. 제목, 설명, canonical 주소, 공유용 미리보기 정보가 들어간다.
 *
 * - canonical: 같은 내용이 여러 주소로 열릴 때 검색엔진에 알려 주는 대표 주소.
 * - 공유용 미리보기 정보(Open Graph): 메신저나 SNS에 링크를 붙였을 때 보이는 제목, 설명, 이미지.
 *
 * 주소는 경로만 넣는다. 사이트 주소는 app/layout.tsx의 metadataBase가 붙인다.
 */
export function pageMetadata({
  title,
  description,
  path,
  article,
}: PageMetadataInput): Metadata {
  const shared = {
    // 공유용 제목에는 "| KongLog"를 붙이지 않는다. 블로그 이름은 siteName으로 따로 나간다.
    title: title ?? SITE_NAME,
    description,
    url: path,
    siteName: SITE_NAME,
    locale: "ko_KR",
  };

  return {
    // 제목이 없으면 항목째 뺀다. 빈 값으로 넣으면 layout.tsx의 기본 제목까지 지워진다.
    ...(title !== undefined && { title }),
    description,
    alternates: { canonical: path },
    openGraph: article
      ? // 글의 이미지는 여기서 넣지 않는다. posts/[slug]/opengraph-image.tsx가 있어서 Next.js가 넣어 준다.
        { ...shared, type: "article", ...article }
      : // 화면이 openGraph를 정하면 위 폴더에서 물려받던 이미지가 빠진다. 그래서 직접 넣는다.
        { ...shared, type: "website", images: [SITE_OG_IMAGE] },
  };
}
