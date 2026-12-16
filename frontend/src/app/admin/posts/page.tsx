import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { AdminMain } from "@/components/admin/admin-main";
import { AdminPosts } from "@/components/admin/admin-posts";
import {
  PostsError,
  PostsLoading,
  PostsPageTitle,
} from "@/components/admin/posts-page-parts";
import { adminMetadata, requireAdmin } from "@/lib/admin";
import { getAdminPosts } from "@/lib/api";

/*
 * 제목만 넣는다. 관리자 화면은 검색 결과에 나올 이유가 없어서(robots.ts에서 막는다)
 * canonical 주소와 공유용 정보를 넣는 pageMetadata()를 쓰지 않는다.
 */
export function generateMetadata(): Promise<Metadata> {
  return adminMetadata("글 관리");
}

/** 글 관리. 초안을 포함한 모든 글을 보고, 게시, 게시 취소, 삭제를 한다. */
export default function AdminPostsPage() {
  return (
    // 관리자인지 확인하는 동안에는 이 화면의 것을 아무것도 내보내지 않는다. 레이아웃의 문구가 보인다.
    <Suspense fallback={null}>
      <AdminPostsContent />
    </Suspense>
  );
}

/** 관리자에게만 화면을 그린다. 레이아웃과 따로 한 번 더 확인하는 이유는 requireAdmin에 적혀 있다. */
async function AdminPostsContent() {
  const session = await requireAdmin();

  return (
    // 글은 요청마다 새로 읽는다. 캐시하지 않는다. 읽는 동안에는 표 자리에 불러오는 중 표시가 보인다.
    <AdminMain>
      <Suspense
        fallback={
          <>
            <PostsPageTitle />
            <PostsLoading />
          </>
        }
      >
        <Posts session={session} />
      </Suspense>
    </AdminMain>
  );
}

async function Posts({ session }: { session: string }) {
  const posts = await getAdminPosts(session);
  if (!posts.ok) {
    // 그 사이 로그인이 끝났으면 관리자가 아닌 사람과 똑같이 대한다.
    if ("denied" in posts) {
      notFound();
    }
    return (
      <>
        <PostsPageTitle />
        <PostsError />
      </>
    );
  }
  return <AdminPosts posts={posts.data} />;
}
