/** 여러 화면이 함께 쓰는 사이트 정보. 헤더, 푸터, 페이지 제목이 여기서 읽는다. */

export const SITE_NAME = "KongLog";

/**
 * 사이트 주소. 끝에 슬래시가 없다. 예: "https://konglog.my"
 * canonical 주소, 사이트맵, 공유용 이미지 주소처럼 주소 전체를 적어야 하는 곳에 쓴다.
 *
 * NEXT_PUBLIC_으로 시작하는 값은 빌드할 때 코드에 그대로 들어간다.
 * 그래서 미리 만들어 두는 화면(홈, 소개)과 요청 때 만드는 화면(글 상세)이 같은 값을 쓴다.
 * 값이 없거나 비어 있으면 로컬 개발 주소를 쓴다.
 */
export const SITE_URL = (
  process.env.NEXT_PUBLIC_SITE_URL || "http://localhost:3000"
).replace(/\/+$/, "");

/** 블로그를 한 줄로 알리는 문구. 홈의 큰 제목과 검색 결과의 설명에 쓴다. */
export const SITE_TAGLINE = "개발하다 만난 문제를 콩알만큼씩 적어 둬요.";

/** 글 목록 화면을 알리는 문구. 검색 결과의 설명에 쓴다. */
export const POSTS_DESCRIPTION = "KongLog에 올린 글을 태그로 골라 볼 수 있어요.";

/** 홈 소개 영역에 보이는 한두 줄 소개. */
export const SITE_INTRO =
  "일하다 막혔던 문제와 풀어 간 과정을 짧게 남기는 기술 블로그예요.";

/** 저작권 표기에 쓰는 연도. 블로그를 처음 만든 해. */
export const COPYRIGHT_YEAR = 2026;

/** 소개 화면 맨 위의 이름. 본문은 src/content/about.md에 있다. */
export const AUTHOR_NAME = "Kong";

/** 소개 화면에서 이름 아래 보이는 한 줄 소개. */
export const AUTHOR_TAGLINE =
  "막혔던 문제를 하나씩 풀어 가며 배우는 주니어 개발자예요.";

export const GITHUB_URL = "https://github.com/yshong1998";

export type MenuItem = {
  label: string;
  href: string;
};

/** 헤더의 주 메뉴. 순서대로 보인다. */
export const MAIN_MENU: MenuItem[] = [
  { label: "글", href: "/posts" },
  { label: "소개", href: "/about" },
];
