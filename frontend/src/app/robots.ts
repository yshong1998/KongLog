import type { MetadataRoute } from "next";
import { absoluteUrl } from "@/lib/routes";

/**
 * /robots.txt. 검색엔진에 들어오면 안 되는 주소와 사이트맵 위치를 알려 준다.
 * 관리자, 로그인, 계정 화면은 검색 결과에 나올 이유가 없어서 수집하지 않게 한다.
 */
export default function robots(): MetadataRoute.Robots {
  return {
    rules: {
      userAgent: "*",
      allow: "/",
      // 적힌 글자로 시작하는 주소가 모두 막힌다. /admin은 /admin/posts도 막는다.
      // /me만 적으면 /media처럼 me로 시작하는 다른 주소까지 막혀서, 정확히 /me($는 주소의 끝)와 그 아래만 적는다.
      disallow: ["/admin", "/login", "/me$", "/me/"],
    },
    sitemap: absoluteUrl("/sitemap.xml"),
  };
}
