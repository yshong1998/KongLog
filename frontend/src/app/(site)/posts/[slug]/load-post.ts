import { cacheLife, cacheTag } from "next/cache";
import type { ReactNode } from "react";
import { getPost, type Post } from "@/lib/api";
import { renderMarkdown, type Heading } from "@/lib/markdown";
import { POST_CACHE_TAG } from "@/lib/post-cache";

export type LoadedPost = {
  post: Omit<Post, "content">;
  body: ReactNode;
  headings: Heading[];
};

/**
 * 글을 받고, 결과에 따라 캐시할 기간을 정한다. 아래의 캐시 함수 안에서만 부른다.
 * 글은 자주 바뀌지 않아서 1시간마다 새로 읽는다. 관리자가 글을 바꾸면 기다리지 않고 바로 비운다(POST_CACHE_TAG).
 * - 없는 글과 초안은 null이다. 곧 게시될 수 있어서 짧게(몇 분) 캐시한다.
 * - 연결 실패와 서버 오류는 던진다. 던진 결과는 캐시에 남지 않아서 다음 요청이 다시 시도한다.
 */
async function fetchPost(slug: string): Promise<Post | null> {
  // 없는 글이라는 결과에도 붙는다. 초안일 때 캐시된 것이 게시할 때 함께 비워진다.
  cacheTag(POST_CACHE_TAG);
  const result = await getPost(slug);
  if (result.ok) {
    cacheLife("hours");
    return result.data;
  }
  if ("notFound" in result) {
    cacheLife("minutes");
    return null;
  }
  throw new Error(`글을 불러오지 못했어요: ${slug}`);
}

/** 글을 받아 본문을 변환한 결과를 캐시한다. 글 상세 화면과 그 화면의 메타 태그가 함께 쓴다. */
export async function loadPost(slug: string): Promise<LoadedPost | null> {
  "use cache";
  const fetched = await fetchPost(slug);
  if (fetched === null) {
    return null;
  }
  const { content, ...post } = fetched;
  const { body, headings } = await renderMarkdown(content);
  return { post, body, headings };
}

/**
 * 글 제목만 캐시한다. 공유용 이미지가 쓴다.
 *
 * loadPost를 같이 쓰지 않는 이유: loadPost의 결과에는 변환한 본문이 들어 있고,
 * 본문에는 브라우저에서 움직이는 부품(코드 복사 버튼 등)이 섞여 있다.
 * 이미지를 만드는 쪽은 화면이 아니라서 그 부품을 풀지 못하고 오류를 낸다.
 */
export async function loadPostTitle(slug: string): Promise<string | null> {
  "use cache";
  const fetched = await fetchPost(slug);
  return fetched === null ? null : fetched.title;
}
