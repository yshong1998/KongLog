/*
 * 글 캐시를 비우는 길.
 *
 * 글 상세와 사이트맵은 백엔드에서 받은 글을 Next.js 서버에 캐시한다.
 * 글을 바꾸는 요청은 브라우저가 백엔드에 바로 보내서, Next.js 서버는 글이 바뀐 것을 모른다.
 * 그래서 글을 바꾼 화면이 clearPostCache()를 불러 알려 준다.
 */

/**
 * 글에서 나온 캐시에 모두 붙이는 이름표. 글을 캐시하는 함수를 새로 만들면 cacheTag로 이것을 붙인다.
 *
 * 글마다 따로 두지 않고 하나만 둔다. 글마다 두면 바뀐 글의 슬러그를 알려 줘야 하는데,
 * 화면이 아는 슬러그가 예전 것이면 엉뚱한 글을 비우고 바뀐 글은 독자에게 계속 보인다.
 * 한 번에 다 비워도 다음에 열 때 글마다 한 번씩 다시 만들 뿐이다.
 */
export const POST_CACHE_TAG = "posts";

/** 글 캐시를 비우는 주소. DELETE로 부른다. 관리자만 쓸 수 있다. */
const POST_CACHE_PATH = "/internal/posts/cache";

const REQUEST_TIMEOUT_MS = 5000;

/** 글은 바꿨는데 캐시를 비우지 못했을 때, 끝났다는 알림 뒤에 붙이는 문구. */
export const CACHE_LEFT_MESSAGE =
  "독자 화면에는 예전 내용이 한동안 보일 수 있어요.";

/**
 * 글 캐시를 비운다. 브라우저에서만 부른다. 독자에게 보이는 글이 바뀌었으면 부른다.
 * 비우고 나면 다음에 글을 여는 사람은 백엔드에서 새로 읽은 글을 본다.
 *
 * 실패하면 한 번만 더 보낸다. 그래도 안 되면 false다. 이때 글은 이미 바뀌었고 독자 화면에만 예전 것이 남는다.
 */
export async function clearPostCache(): Promise<boolean> {
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      const response = await fetch(POST_CACHE_PATH, {
        method: "DELETE",
        signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
      });
      if (response.ok) {
        return true;
      }
    } catch {
      // 연결하지 못했거나 시간이 지났다. 아래에서 한 번 더 보낸다.
    }
  }
  return false;
}
