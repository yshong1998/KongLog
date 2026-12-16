import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { cache, Suspense } from "react";
import { AdminMain } from "@/components/admin/admin-main";
import { PostEditor } from "@/components/admin/editor/post-editor";
import { PostsError, PostsLoading } from "@/components/admin/posts-page-parts";
import { adminMetadata, checkAdmin, requireAdmin } from "@/lib/admin";
import { getAdminPost, getAdminTags, type AdminPostResult } from "@/lib/api";
import { renderMarkdown } from "@/lib/markdown";
import { renderPreview } from "@/lib/render-preview";

/** 주소의 id로 글을 읽는다. 화면과 제목이 함께 쓴다. 한 요청 안에서는 백엔드에 한 번만 묻는다. */
const loadPost = cache(
  async (session: string, id: string): Promise<AdminPostResult> => {
    // 숫자가 아닌 id는 백엔드가 400으로 거절한다. 없는 글과 똑같이 대한다.
    if (!/^\d+$/.test(id) || !Number.isSafeInteger(Number(id))) {
      return { ok: false, notFound: true };
    }
    return getAdminPost(session, Number(id));
  },
);

export async function generateMetadata({
  params,
}: PageProps<"/admin/posts/[id]">): Promise<Metadata> {
  const check = await checkAdmin();
  if (check.state === "admin") {
    const post = await loadPost(check.session, (await params).id);
    if (!post.ok && "notFound" in post) {
      return { title: "페이지를 찾을 수 없음" };
    }
  }
  return adminMetadata("글 수정");
}

/** 글 수정. 초안과 게시된 글을 모두 연다. */
export default function EditPostPage({
  params,
}: PageProps<"/admin/posts/[id]">) {
  return (
    // 관리자인지 확인하는 동안에는 이 화면의 것을 아무것도 내보내지 않는다. 레이아웃의 문구가 보인다.
    <Suspense fallback={null}>
      <EditPost params={params} />
    </Suspense>
  );
}

async function EditPost({
  params,
}: Pick<PageProps<"/admin/posts/[id]">, "params">) {
  const session = await requireAdmin();
  const { id } = await params;
  return (
    <Suspense
      fallback={
        <AdminMain>
          <PostsLoading />
        </AdminMain>
      }
    >
      <Editor session={session} id={id} />
    </Suspense>
  );
}

async function Editor({ session, id }: { session: string; id: string }) {
  const [post, tags] = await Promise.all([
    loadPost(session, id),
    getAdminTags(session),
  ]);
  if (!post.ok) {
    // 없는 글이거나 그 사이 로그인이 끝났다. 관리자가 아닌 사람과 똑같이 대한다.
    if ("notFound" in post || "denied" in post) {
      notFound();
    }
    return (
      <AdminMain>
        <PostsError />
      </AdminMain>
    );
  }
  const { body } = await renderMarkdown(post.data.content);
  return (
    <PostEditor
      post={post.data}
      // 태그를 받지 못해도 글은 고칠 수 있다. 추천만 나오지 않는다.
      knownTags={tags.ok ? tags.data : []}
      initialPreview={body}
      renderPreview={renderPreview}
    />
  );
}
