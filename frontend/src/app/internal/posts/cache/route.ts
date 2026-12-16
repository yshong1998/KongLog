import { revalidateTag } from "next/cache";
import { checkAdmin } from "@/lib/admin";
import { POST_CACHE_TAG } from "@/lib/post-cache";

/*
 * 글 캐시를 비운다. 관리자 화면이 글을 바꾼 뒤 브라우저에서 부른다(src/lib/post-cache.ts의 clearPostCache).
 *
 * 주소를 알면 누구나 요청을 보낼 수 있어서, 비우기 전에 관리자인지 백엔드에 확인한다.
 * 아무나 비울 수 있으면 캐시를 계속 비워 서버에 부담을 줄 수 있다.
 * 다른 사이트가 관리자의 브라우저를 이용해 보내는 요청은 세션 쿠키(SameSite=Lax)가 붙지 않아 여기서 막힌다.
 */
export async function DELETE() {
  const check = await checkAdmin();
  if (check.state === "denied") {
    return Response.json({ message: "관리자만 할 수 있어요" }, { status: 403 });
  }
  if (check.state === "unknown") {
    // 백엔드에 닿지 못해 관리자인지 알 수 없다. 비우지 않는다.
    return Response.json(
      { message: "관리자인지 확인하지 못했어요" },
      { status: 502 },
    );
  }

  // expire: 0은 예전 것을 한 번도 더 보여 주지 않는다는 뜻이다.
  // Next.js가 권하는 "max"는 다음 사람에게 예전 것을 한 번 더 보여 주고 뒤에서 새로 읽어서, 게시를 취소한 글이 보인다.
  revalidateTag(POST_CACHE_TAG, { expire: 0 });
  return new Response(null, { status: 204 });
}
