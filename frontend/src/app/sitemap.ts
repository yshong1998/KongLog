import type { MetadataRoute } from "next";
import { cacheLife, cacheTag } from "next/cache";
import { connection } from "next/server";
import { getAllPosts } from "@/lib/api";
import { POST_CACHE_TAG } from "@/lib/post-cache";
import { absoluteUrl, POSTS_PATH, postPath } from "@/lib/routes";

/**
 * 게시 글의 슬러그를 모두 받아 캐시한다. 글은 자주 바뀌지 않아서 1시간마다 새로 읽는다.
 * 관리자가 글을 바꾸면 기다리지 않고 바로 비운다(POST_CACHE_TAG).
 * 백엔드는 게시 글만 내려 주므로 초안은 들어오지 않는다.
 * 불러오지 못하면 던진다. 던진 결과는 캐시에 남지 않아서 다음 요청이 다시 시도한다.
 */
async function loadPostSlugs(): Promise<string[]> {
  "use cache";
  cacheLife("hours");
  cacheTag(POST_CACHE_TAG);
  const result = await getAllPosts();
  if (!result.ok) {
    throw new Error("사이트맵에 넣을 글을 불러오지 못했어요");
  }
  return result.data.map((post) => post.slug);
}

/**
 * /sitemap.xml. 검색엔진에 주는 주소 목록이다. 홈, 글 목록, 소개, 게시된 글 전부가 들어간다.
 *
 * 글을 불러오지 못하면 글이 빠진 목록을 내보내지 않고 오류로 응답한다.
 * 글이 빠진 사이트맵을 검색엔진이 읽으면 그 글이 없어진 것으로 볼 수 있다.
 */
export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  // 빌드할 때는 백엔드가 없을 수 있다. 미리 만들지 않고 요청이 왔을 때 만들게 한다.
  await connection();
  const slugs = await loadPostSlugs();

  return [
    { url: absoluteUrl("/") },
    { url: absoluteUrl(POSTS_PATH) },
    { url: absoluteUrl("/about") },
    ...slugs.map((slug) => ({ url: absoluteUrl(postPath(slug)) })),
  ];
}
