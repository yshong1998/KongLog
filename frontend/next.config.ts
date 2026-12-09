import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  /* config options here */
  /*
   * 빌드할 때 실행에 필요한 파일만 .next/standalone 폴더에 모은다. 배포용 이미지는 이 폴더를 담는다.
   * 실행 중에 읽는 소스 파일(src/app/globals.css, src/content/about.md, 글꼴)도 Next.js가 찾아서 함께 넣는다.
   * 코드에 경로를 풀어서 적어 둔 파일만 찾아낸다. 찾지 못하는 파일이 생기면 outputFileTracingIncludes에 적는다.
   */
  output: "standalone",
  cacheComponents: true,
  partialPrefetching: true,
  /*
   * 메타 태그를 항상 <head> 안에 넣어서 보낸다.
   * 기본 동작은 화면을 먼저 보내고 메타 태그를 뒤따라 보내는 것(<body> 안에 들어간다)이고,
   * Next.js가 아는 수집기(구글, 페이스북 등)에만 <head>에 넣어 준다.
   * 그 목록에 카카오톡, 텔레그램, 라인의 미리보기 수집기가 없어서, 글 링크를 붙여도 미리보기가 안 나올 수 있다.
   * 그래서 누가 요청하든 <head>에 넣는다. 글 상세는 글을 다 읽은 뒤에 응답을 시작하게 된다.
   */
  htmlLimitedBots: /.*/,
  /*
   * 브라우저가 부르는 /api/...를 백엔드로 넘겨준다. 로그인처럼 브라우저가 세션 쿠키를 직접 받아야 하는 호출이 쓴다.
   * 브라우저는 항상 지금 사이트의 /api/...를 부르고, 백엔드 주소는 모른다.
   *
   * - 배포 환경: /api로 시작하는 주소는 Caddy가 먼저 받아 백엔드로 보낸다. 이 설정까지 오지 않는다.
   * - 로컬: Caddy가 없어서 Next.js 서버가 받는다. 여기서 백엔드로 넘겨준다.
   *
   * 주소는 빌드할 때(개발 서버는 뜰 때) 한 번 읽어 고정된다. 빌드한 뒤에 API_BASE_URL을 바꿔도 여기에는 반영되지 않는다.
   * 프론트의 화면만 쓰는 데이터 주소는 /api가 아니라 /internal 아래에 둔다(src/lib/routes.ts).
   */
  async rewrites() {
    const backend = (
      process.env.API_BASE_URL ?? "http://localhost:8080"
    ).replace(/\/+$/, "");
    return [{ source: "/api/:path*", destination: `${backend}/api/:path*` }];
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
