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
