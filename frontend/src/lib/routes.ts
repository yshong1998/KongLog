/** 화면 주소를 만드는 함수. 주소 모양을 한곳에서만 정하려고 둔다. */

import { SITE_URL } from "@/lib/site";

/** 사이트 주소까지 붙인 전체 주소. 사이트맵처럼 주소 전체를 적어야 하는 곳에 쓴다. */
export function absoluteUrl(path: string): string {
  return `${SITE_URL}${path}`;
}

/** 글 상세 화면의 주소. */
export function postPath(slug: string): string {
  return `/posts/${encodeURIComponent(slug)}`;
}

/** 글 목록 화면의 주소. */
export const POSTS_PATH = "/posts";

/** 관리자 글 관리 화면의 주소. */
export const ADMIN_POSTS_PATH = "/admin/posts";

/** 새 글을 쓰는 에디터의 주소. */
export const NEW_POST_PATH = `${ADMIN_POSTS_PATH}/new`;

/** 글 하나를 고치는 에디터의 주소. 글은 슬러그가 아니라 id로 가리킨다. 초안은 슬러그가 없을 수 있다. */
export function editPostPath(id: number): string {
  return `${ADMIN_POSTS_PATH}/${id}`;
}

/**
 * 로그인한 뒤에 가는 화면의 주소. 이미 로그인한 사람이 로그인 화면에 왔을 때도 여기로 보낸다.
 * 지금 로그인하는 사람은 관리자뿐이라 글 관리 화면으로 보낸다.
 */
export const AFTER_LOGIN_PATH = ADMIN_POSTS_PATH;

/** 로그아웃한 뒤에 가는 화면의 주소. */
export const AFTER_LOGOUT_PATH = "/";

/** 한 태그로 거른 글 목록 화면의 주소. 태그 이름에 한글이나 띄어쓰기가 있을 수 있어 인코딩한다. */
export function tagPath(tag: string): string {
  return `${POSTS_PATH}?tag=${encodeURIComponent(tag)}`;
}

/**
 * 글 목록의 다음 묶음을 JSON으로 받는 주소. 글 목록 화면의 "더 보기"가 브라우저에서 부른다.
 * 배포 환경에서 /api로 시작하는 주소는 백엔드로 가기 때문에,
 * 프론트의 화면이 부르는 데이터 주소는 /internal 아래에 모은다.
 */
export function morePostsPath(cursor: string, tag?: string): string {
  const params = new URLSearchParams({ cursor });
  if (tag !== undefined) {
    params.set("tag", tag);
  }
  return `/internal/posts?${params}`;
}
