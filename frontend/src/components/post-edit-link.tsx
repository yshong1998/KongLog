import Link from "next/link";
import { PencilIcon } from "@/components/icons";
import { checkAdmin } from "@/lib/admin";
import { getAdminPosts } from "@/lib/api";
import { editPostPath } from "@/lib/routes";

/**
 * 글 상세의 글 머리에 놓는 "수정" 링크. 관리자에게만 보이고, 누르면 그 글의 에디터가 열린다.
 *
 * - 요청마다 세션 쿠키를 읽는다. 글 본문을 기다리게 하지 않도록 <Suspense> 안에 두고, 캐시하는 함수 안에 넣지 않는다.
 *   캐시에 들어가면 관리자가 먼저 연 글의 링크가 독자에게도 내려간다.
 * - 관리자가 아니거나, 확인하지 못했거나, 글을 찾지 못하면 아무것도 그리지 않는다. 없어도 글을 읽는 데 지장이 없어서 오류로 알리지 않는다.
 * - 놓인 자리(relative인 부모)의 오른쪽 끝에 겹쳐 놓는다. 늦게 나타나도 본문이 밀리지 않는다.
 */
export async function PostEditLink({ slug }: { slug: string }) {
  const check = await checkAdmin();
  if (check.state !== "admin") {
    return null;
  }
  // 에디터는 글을 id로 가리키는데 공개 글에는 id가 없다. 관리자 글 목록에서 슬러그로 찾는다.
  const posts = await getAdminPosts(check.session);
  const post = posts.ok
    ? posts.data.find((candidate) => candidate.slug === slug)
    : undefined;
  if (post === undefined) {
    return null;
  }
  return (
    <Link
      href={editPostPath(post.id)}
      // 글을 읽기만 할 때가 많다. 에디터를 미리 받아 두지 않는다.
      prefetch={false}
      aria-label="이 글 수정"
      className="absolute top-1/2 right-0 flex min-h-11 -translate-y-1/2 items-center gap-1 pl-2 text-link underline"
    >
      <PencilIcon />
      수정
    </Link>
  );
}
