const DEFAULT_API_BASE_URL = "http://localhost:8080";

/** 백엔드 주소와 경로를 이어 붙인다. 슬래시가 겹치거나 빠져도 하나로 맞춘다. */
export function apiUrl(
  path: string,
  baseUrl: string = process.env.API_BASE_URL ?? DEFAULT_API_BASE_URL,
): string {
  const base = baseUrl.replace(/\/+$/, "");
  const rest = path.replace(/^\/+/, "");
  return `${base}/${rest}`;
}

const REQUEST_TIMEOUT_MS = 5000;

/** 백엔드 호출의 결과. 연결 실패, 오류 응답, 약속과 다른 모양은 모두 ok: false다. */
export type ApiResult<T> = { ok: true; data: T } | { ok: false };

/** 글 목록에 실리는 글 하나. 본문은 들어 있지 않다. */
export type PostSummary = {
  title: string;
  slug: string;
  summary: string;
  /** 태그 이름들. 태그가 없으면 빈 배열이다. */
  tags: string[];
  /** 발행 시각. 항상 UTC로 온다. 예: "2026-11-18T00:00:00Z" */
  publishedAt: string;
};

export type PostList = {
  posts: PostSummary[];
  /** 조건에 맞는 게시 글의 전체 수. 이번에 받은 개수가 아니다. */
  totalCount: number;
  /** 이어서 받을 때 넣는 값. 더 받을 글이 없으면 null이다. */
  nextCursor: string | null;
};

export type Tag = {
  name: string;
  /** 이 태그가 붙은 게시 글 수. */
  postCount: number;
};

/** JSON 응답을 읽는다. 연결하지 못했거나 오류 응답이면 undefined를 돌려준다. */
async function getJson(path: string): Promise<unknown> {
  try {
    const response = await fetch(apiUrl(path), {
      signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
    });
    if (!response.ok) {
      return undefined;
    }
    return await response.json();
  } catch {
    return undefined;
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null;
}

function isPostSummary(value: unknown): value is PostSummary {
  return (
    isRecord(value) &&
    typeof value.title === "string" &&
    typeof value.slug === "string" &&
    typeof value.summary === "string" &&
    Array.isArray(value.tags) &&
    value.tags.every((tag) => typeof tag === "string") &&
    typeof value.publishedAt === "string" &&
    !Number.isNaN(Date.parse(value.publishedAt))
  );
}

function isPostList(value: unknown): value is PostList {
  return (
    isRecord(value) &&
    Array.isArray(value.posts) &&
    value.posts.every(isPostSummary) &&
    typeof value.totalCount === "number" &&
    (value.nextCursor === null || typeof value.nextCursor === "string")
  );
}

function isTag(value: unknown): value is Tag {
  return (
    isRecord(value) &&
    typeof value.name === "string" &&
    typeof value.postCount === "number"
  );
}

/**
 * 게시 글 목록을 발행일 최신순으로 받는다.
 * - size: 받을 개수(1부터 20까지). 넣지 않으면 백엔드 기본값인 20개다.
 * - tag: 이 태그가 붙은 글만 받는다. 태그 이름 그대로 넣는다.
 * - cursor: 앞선 응답의 nextCursor. 그다음 글부터 받는다. 이어 받을 때는 tag와 size를 처음과 같게 넣는다.
 */
export async function getPosts({
  size,
  tag,
  cursor,
}: { size?: number; tag?: string; cursor?: string } = {}): Promise<
  ApiResult<PostList>
> {
  // 태그 이름에 한글이나 띄어쓰기가 있을 수 있다. URLSearchParams가 인코딩해 준다.
  const params = new URLSearchParams();
  if (size !== undefined) {
    params.set("size", String(size));
  }
  if (tag !== undefined) {
    params.set("tag", tag);
  }
  if (cursor !== undefined) {
    params.set("cursor", cursor);
  }
  const query = params.size > 0 ? `?${params}` : "";
  const body = await getJson(`/api/posts${query}`);
  return isPostList(body) ? { ok: true, data: body } : { ok: false };
}

/**
 * 게시 글을 처음부터 끝까지 모두 받는다. 사이트맵이 쓴다.
 * 한 번에 받을 수 있는 만큼(20개)씩 이어 받는다. 중간에 한 번이라도 실패하면 전체를 실패로 본다.
 * 일부만 받은 목록을 돌려주면 빠진 글이 없는 것처럼 보이기 때문이다.
 */
export async function getAllPosts(): Promise<ApiResult<PostSummary[]>> {
  const posts: PostSummary[] = [];
  let cursor: string | undefined;
  do {
    const page = await getPosts({ cursor });
    if (!page.ok) {
      return { ok: false };
    }
    posts.push(...page.data.posts);
    // 글 없이 다음 묶음만 가리키는 응답이 오면 끝없이 돌지 않게 멈춘다.
    cursor =
      page.data.posts.length > 0
        ? (page.data.nextCursor ?? undefined)
        : undefined;
  } while (cursor !== undefined);
  return { ok: true, data: posts };
}

/** 글 한 편. 글 상세 화면에서 쓴다. */
export type Post = PostSummary & {
  /** 마크다운 원문 */
  content: string;
  /** 게시한 뒤 본문을 고친 시각. 고친 적이 없으면 null이다. 항상 UTC로 온다. */
  editedAt: string | null;
};

/** 글 한 편을 받은 결과. 없는 글과 초안은 notFound로 구분한다. */
export type PostResult = ApiResult<Post> | { ok: false; notFound: true };

function isPost(value: unknown): value is Post {
  if (!isRecord(value) || !isPostSummary(value)) {
    return false;
  }
  const rest: Record<string, unknown> = value;
  return (
    typeof rest.content === "string" &&
    (rest.editedAt === null ||
      (typeof rest.editedAt === "string" &&
        !Number.isNaN(Date.parse(rest.editedAt))))
  );
}

/**
 * 게시 글 한 편을 슬러그로 받는다.
 * 없는 글과 초안은 백엔드가 똑같이 404로 준다. 슬러그 모양이 잘못돼 400이 와도 없는 글로 본다.
 */
export async function getPost(slug: string): Promise<PostResult> {
  try {
    const response = await fetch(
      apiUrl(`/api/posts/${encodeURIComponent(slug)}`),
      { signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS) },
    );
    if (response.status === 404 || response.status === 400) {
      return { ok: false, notFound: true };
    }
    if (!response.ok) {
      return { ok: false };
    }
    const body: unknown = await response.json();
    return isPost(body) ? { ok: true, data: body } : { ok: false };
  } catch {
    return { ok: false };
  }
}

/** 게시 글이 있는 태그를 글이 많은 순으로 받는다. */
export async function getTags(): Promise<ApiResult<Tag[]>> {
  const body = await getJson("/api/tags");
  if (
    !isRecord(body) ||
    !Array.isArray(body.tags) ||
    !body.tags.every(isTag)
  ) {
    return { ok: false };
  }
  return { ok: true, data: body.tags };
}

/*
 * 로그인.
 *
 * 로그인은 세션 쿠키 방식이다. 쿠키는 자바스크립트에서 읽을 수 없고(HttpOnly) 브라우저가 알아서 보낸다.
 * 그래서 로그인 요청은 브라우저가 직접 보내야 한다. Next.js 서버가 대신 보내면 쿠키가 브라우저에 남지 않는다.
 *
 * - 서버에서 부르는 것: getMe. 위의 글 API처럼 API_BASE_URL로 백엔드를 부른다.
 * - 브라우저에서 부르는 것: login, logout. 지금 사이트의 /api/...를 부른다. 백엔드로 가는 길은 next.config.ts에 적혀 있다.
 */

/** 백엔드가 로그인 세션을 담아 두는 쿠키의 이름. */
export const SESSION_COOKIE_NAME = "SESSION";

/** 로그인한 회원. */
export type Me = {
  email: string;
  /** 관리자인지. 화면에서 가리는 것은 편의일 뿐이고, 실제로 막는 것은 백엔드다. */
  admin: boolean;
};

/** 내 정보를 받은 결과. 로그인하지 않았거나 로그인이 끝났으면 loggedOut으로 구분한다. */
export type MeResult = ApiResult<Me> | { ok: false; loggedOut: true };

function isMe(value: unknown): value is Me {
  return (
    isRecord(value) &&
    typeof value.email === "string" &&
    typeof value.admin === "boolean"
  );
}

/**
 * 로그인한 회원의 정보를 받는다. 서버에서 화면을 만들 때 쓴다.
 *
 * 세션 쿠키는 브라우저에 있어서, Next.js 서버가 백엔드를 부를 때는 따라가지 않는다.
 * 브라우저가 보낸 세션 쿠키의 값을 받아 백엔드 요청에 그대로 실어 보낸다.
 */
export async function getMe(sessionCookie: string): Promise<MeResult> {
  try {
    const response = await fetch(apiUrl("/api/auth/me"), {
      headers: { Cookie: `${SESSION_COOKIE_NAME}=${sessionCookie}` },
      signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
    });
    if (response.status === 401) {
      return { ok: false, loggedOut: true };
    }
    if (!response.ok) {
      return { ok: false };
    }
    const body: unknown = await response.json();
    return isMe(body) ? { ok: true, data: body } : { ok: false };
  } catch {
    return { ok: false };
  }
}

/**
 * CSRF 토큰. 다른 사이트가 로그인한 사람의 브라우저를 이용해 몰래 보내는 요청을 막는 값이다.
 * 내용을 바꾸는 요청(POST, PUT, DELETE)에 headerName 이름의 헤더로 token을 넣어 보낸다.
 */
type CsrfToken = { headerName: string; token: string };

function isCsrfToken(value: unknown): value is CsrfToken {
  return (
    isRecord(value) &&
    typeof value.headerName === "string" &&
    typeof value.token === "string"
  );
}

/*
 * 받아 둔 CSRF 토큰. 브라우저에서만 쓰고, 메모리(이 변수)에만 둔다.
 * localStorage 같은 브라우저 저장소에 넣지 않는다. 화면을 새로 열면 없어지고, 필요할 때 다시 받는다.
 */
let csrfToken: CsrfToken | undefined;

/**
 * CSRF 토큰을 돌려준다. 받아 둔 것이 없으면 새로 받는다. 받지 못하면 undefined다.
 * 세션이 없을 때 부르면 백엔드가 세션을 만들고 쿠키를 내려준다. 그래서 화면을 열 때가 아니라 보낼 때 받는다.
 */
async function loadCsrfToken(): Promise<CsrfToken | undefined> {
  if (csrfToken !== undefined) {
    return csrfToken;
  }
  try {
    const response = await fetch("/api/auth/csrf", {
      signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
    });
    if (!response.ok) {
      return undefined;
    }
    const body: unknown = await response.json();
    if (!isCsrfToken(body)) {
      return undefined;
    }
    csrfToken = body;
    return body;
  } catch {
    return undefined;
  }
}

/**
 * 로그인한 결과.
 * - rejected: 이메일이 없거나 비밀번호가 틀렸다. 어느 쪽인지는 백엔드가 알려 주지 않는다.
 * - failed: 그 밖의 실패. 연결 실패, 서버 오류, 약속과 다른 응답.
 */
export type LoginResult =
  | { ok: true }
  | { ok: false; reason: "rejected" | "failed" };

/**
 * 이메일과 비밀번호로 로그인한다. 브라우저에서만 부른다.
 * 성공하면 브라우저에 세션 쿠키가 남는다. 프론트가 저장하거나 꺼내 쓸 값은 없다.
 *
 * 같은 요청을 동시에 두 번 보내면 백엔드가 한쪽에 500을 준다. 응답이 오기 전에 다시 부르지 않는다.
 */
export async function login(
  email: string,
  password: string,
): Promise<LoginResult> {
  // 토큰이 맞지 않으면(403) 새로 받아 한 번만 더 보낸다. 세션이 끝나 토큰을 쓸 수 없게 된 경우다.
  for (let attempt = 0; attempt < 2; attempt++) {
    const csrf = await loadCsrfToken();
    if (csrf === undefined) {
      return { ok: false, reason: "failed" };
    }

    let response: Response;
    try {
      response = await fetch("/api/auth/login", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          [csrf.headerName]: csrf.token,
        },
        body: JSON.stringify({ email, password }),
        signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
      });
    } catch {
      return { ok: false, reason: "failed" };
    }

    if (response.status === 403) {
      csrfToken = undefined;
      continue;
    }
    if (response.status === 401) {
      return { ok: false, reason: "rejected" };
    }
    if (!response.ok) {
      return { ok: false, reason: "failed" };
    }

    // 로그인 전에 받은 토큰은 로그인 뒤에 쓸 수 없다. 버려 두면 다음에 쓸 때 새로 받는다.
    csrfToken = undefined;
    try {
      const body: unknown = await response.json();
      return isMe(body) ? { ok: true } : { ok: false, reason: "failed" };
    } catch {
      return { ok: false, reason: "failed" };
    }
  }
  return { ok: false, reason: "failed" };
}

/**
 * 내용을 바꾸는 요청(POST, PUT, DELETE)을 CSRF 토큰과 함께 보낸다. 브라우저에서만 부른다.
 * 연결하지 못했거나 토큰을 받지 못하면 undefined다. 그 밖에는 받은 응답을 그대로 돌려준다.
 *
 * 토큰이 맞지 않으면(403) 새로 받아 한 번만 더 보낸다. 로그인하거나 세션이 끝나 토큰을 쓸 수 없게 된 경우다.
 * 두 번째에도 403이면 그 응답을 돌려준다. 백엔드는 관리자가 아닐 때도 403을 주고, 응답으로는 둘을 구분할 수 없다.
 */
async function sendWithCsrf(
  path: string,
  method: "POST" | "PUT" | "DELETE",
): Promise<Response | undefined> {
  let response: Response | undefined;
  for (let attempt = 0; attempt < 2; attempt++) {
    const csrf = await loadCsrfToken();
    if (csrf === undefined) {
      return undefined;
    }
    try {
      response = await fetch(path, {
        method,
        headers: { [csrf.headerName]: csrf.token },
        signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
      });
    } catch {
      return undefined;
    }
    if (response.status !== 403) {
      return response;
    }
    csrfToken = undefined;
  }
  return response;
}

/**
 * 로그아웃한다. 브라우저에서만 부른다. 백엔드가 세션을 바로 지운다.
 * 로그인하지 않은 상태에서 불러도 성공이다.
 */
export async function logout(): Promise<{ ok: boolean }> {
  const response = await sendWithCsrf("/api/auth/logout", "POST");
  if (response === undefined || !response.ok) {
    return { ok: false };
  }
  // 로그아웃하면 토큰도 함께 없어진다. 버려 두면 다음에 쓸 때 새로 받는다.
  csrfToken = undefined;
  return { ok: true };
}

/*
 * 관리자 글 API. 관리자로 로그인한 세션 쿠키가 있어야 한다. 실제로 막는 것은 백엔드다.
 *
 * - 서버에서 부르는 것: getAdminPosts. 화면을 만들 때 브라우저의 세션 쿠키를 실어 보낸다.
 * - 브라우저에서 부르는 것: publishPost, unpublishPost, deletePost. 내용을 바꾸는 요청이라 CSRF 토큰을 넣는다.
 *
 * 글은 슬러그가 아니라 id(숫자)로 가리킨다. 초안은 슬러그가 없을 수 있다.
 */

/** 글의 상태. DRAFT는 초안, PUBLISHED는 게시다. */
export type PostStatus = "DRAFT" | "PUBLISHED";

/** 관리자 글 목록에 실리는 글 하나. 초안도 들어 있다. 본문과 요약은 없다. */
export type AdminPostSummary = {
  id: number;
  title: string;
  /** 정하지 않은 초안은 null이다. */
  slug: string | null;
  /** 게시 중인지는 이 값으로 판단한다. publishedAt으로 판단하면 안 된다. */
  status: PostStatus;
  /** 태그 이름들. 이름순이고, 없으면 빈 배열이다. */
  tags: string[];
  /** 마지막 수정 시각. 무엇이든 바뀌면 달라진다. 항상 UTC로 온다. */
  updatedAt: string;
  /** 처음 게시한 시각. 한 번도 게시하지 않았으면 null이다. 게시를 취소해도 남는다. */
  publishedAt: string | null;
};

/** 관리자 글 목록을 받은 결과. 로그인이 끝났거나 관리자가 아니면 denied로 구분한다. */
export type AdminPostsResult =
  | ApiResult<AdminPostSummary[]>
  | { ok: false; denied: true };

function isTimestamp(value: unknown): value is string {
  return typeof value === "string" && !Number.isNaN(Date.parse(value));
}

function isAdminPostSummary(value: unknown): value is AdminPostSummary {
  return (
    isRecord(value) &&
    typeof value.id === "number" &&
    typeof value.title === "string" &&
    (value.slug === null || typeof value.slug === "string") &&
    (value.status === "DRAFT" || value.status === "PUBLISHED") &&
    Array.isArray(value.tags) &&
    value.tags.every((tag) => typeof tag === "string") &&
    isTimestamp(value.updatedAt) &&
    (value.publishedAt === null || isTimestamp(value.publishedAt))
  );
}

/**
 * 초안을 포함한 전체 글을 받는다. 서버에서 화면을 만들 때 쓴다.
 * 한 번에 모두 온다. 순서는 마지막 수정 시각 최신순이고, 받은 순서를 바꾸지 않는다.
 */
export async function getAdminPosts(
  sessionCookie: string,
): Promise<AdminPostsResult> {
  try {
    const response = await fetch(apiUrl("/api/admin/posts"), {
      headers: { Cookie: `${SESSION_COOKIE_NAME}=${sessionCookie}` },
      signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
    });
    if (response.status === 401 || response.status === 403) {
      return { ok: false, denied: true };
    }
    if (!response.ok) {
      return { ok: false };
    }
    const body: unknown = await response.json();
    if (
      !isRecord(body) ||
      !Array.isArray(body.posts) ||
      !body.posts.every(isAdminPostSummary)
    ) {
      return { ok: false };
    }
    return { ok: true, data: body.posts };
  } catch {
    return { ok: false };
  }
}

/** 게시하려면 채워져 있어야 하는 칸. */
export type PublishField = "title" | "slug" | "summary" | "content";

const PUBLISH_FIELDS: readonly string[] = ["title", "slug", "summary", "content"];

function isPublishField(value: unknown): value is PublishField {
  return typeof value === "string" && PUBLISH_FIELDS.includes(value);
}

/**
 * 글에 동작(게시, 게시 취소, 삭제)을 한 결과.
 * - loggedOut: 로그인이 끝났다.
 * - notFound: 그 글이 없다. 다른 곳에서 이미 지운 경우다.
 * - missingForPublish: 게시에 필요한 칸이 비어 있다. missing에 빈 칸의 이름이 들어 있다.
 * - failed: 그 밖의 실패. 연결 실패, 서버 오류, 약속과 다른 응답.
 */
export type PostActionResult =
  | { ok: true }
  | { ok: false; reason: "loggedOut" | "notFound" | "failed" }
  | { ok: false; reason: "missingForPublish"; missing: PublishField[] };

/** 게시하지 못한 까닭이 빈 칸이면 그 칸들을 돌려준다. 다른 까닭이거나 읽지 못하면 undefined다. */
async function readMissingFields(
  response: Response,
): Promise<PublishField[] | undefined> {
  try {
    const body: unknown = await response.json();
    if (
      !isRecord(body) ||
      body.code !== "MISSING_FOR_PUBLISH" ||
      !Array.isArray(body.missing)
    ) {
      return undefined;
    }
    const missing = body.missing.filter(isPublishField);
    return missing.length > 0 ? missing : undefined;
  } catch {
    return undefined;
  }
}

/** 관리자 글 하나에 동작을 보내고, 응답의 상태 코드를 결과로 바꾼다. */
async function sendPostAction(
  path: string,
  method: "POST" | "DELETE",
): Promise<PostActionResult> {
  const response = await sendWithCsrf(path, method);
  if (response === undefined) {
    return { ok: false, reason: "failed" };
  }
  if (response.ok) {
    return { ok: true };
  }
  if (response.status === 401) {
    return { ok: false, reason: "loggedOut" };
  }
  if (response.status === 404) {
    return { ok: false, reason: "notFound" };
  }
  if (response.status === 400) {
    const missing = await readMissingFields(response);
    if (missing !== undefined) {
      return { ok: false, reason: "missingForPublish", missing };
    }
  }
  return { ok: false, reason: "failed" };
}

/**
 * 글을 게시한다. 브라우저에서만 부른다.
 * 제목, 슬러그, 요약, 본문이 모두 있어야 한다. 빈 것이 있으면 missingForPublish다.
 * 이미 게시된 글을 게시해도 오류가 아니다.
 */
export function publishPost(id: number): Promise<PostActionResult> {
  return sendPostAction(`/api/admin/posts/${id}/publish`, "POST");
}

/**
 * 글의 게시를 취소한다. 브라우저에서만 부른다. 글이 초안으로 돌아가고 독자에게 보이지 않는다.
 * 초안을 게시 취소해도 오류가 아니다.
 */
export function unpublishPost(id: number): Promise<PostActionResult> {
  return sendPostAction(`/api/admin/posts/${id}/unpublish`, "POST");
}

/** 글을 지운다. 브라우저에서만 부른다. 되돌릴 수 없다. */
export function deletePost(id: number): Promise<PostActionResult> {
  return sendPostAction(`/api/admin/posts/${id}`, "DELETE");
}
