import type { Metadata } from "next";
import { Suspense } from "react";
import { PostEditor } from "@/components/admin/editor/post-editor";
import { adminMetadata, requireAdmin } from "@/lib/admin";
import { getAdminTags } from "@/lib/api";
import { renderPreview } from "@/lib/render-preview";

export function generateMetadata(): Promise<Metadata> {
  return adminMetadata("새 글");
}

/** 새 글 쓰기. 빈 에디터로 시작한다. 처음 저장하면 글이 만들어지고 그 글의 주소(/admin/posts/{id})로 옮겨 간다. */
export default function NewPostPage() {
  return (
    // 관리자인지 확인하는 동안에는 이 화면의 것을 아무것도 내보내지 않는다. 레이아웃의 문구가 보인다.
    <Suspense fallback={null}>
      <NewPost />
    </Suspense>
  );
}

async function NewPost() {
  const session = await requireAdmin();
  const tags = await getAdminTags(session);
  return (
    <PostEditor
      post={null}
      // 태그를 받지 못해도 글은 쓸 수 있다. 추천만 나오지 않는다.
      knownTags={tags.ok ? tags.data : []}
      initialPreview={null}
      renderPreview={renderPreview}
    />
  );
}
