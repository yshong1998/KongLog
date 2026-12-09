import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { AdminPosts } from "@/components/admin/admin-posts";
import {
  PostsError,
  PostsLoading,
  PostsPageTitle,
} from "@/components/admin/posts-page-parts";
import { adminMetadata, checkAdmin } from "@/lib/admin";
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

/**
 * 관리자에게만 화면을 그린다.
 *
 * 레이아웃도 관리자인지 확인하지만, 레이아웃과 화면은 서버에서 따로따로 그려진다.
 * 여기서 확인하지 않으면 화면 제목과 "새 글" 버튼 같은 이 화면의 틀이 관리자가 아닌 사람에게도 내려간다.
 * 화면에는 보이지 않아도 받은 내용 안에 들어 있게 된다. 한 요청 안에서는 백엔드에 한 번만 묻는다.
 */
async function AdminPostsContent() {
  const check = await checkAdmin();
  if (check.state === "denied") {
    notFound();
  }
  if (check.state === "unknown") {
    throw new Error("관리자인지 확인하지 못했어요");
  }

  return (
    // 글은 요청마다 새로 읽는다. 캐시하지 않는다. 읽는 동안에는 표 자리에 불러오는 중 표시가 보인다.
    <Suspense
      fallback={
        <>
          <PostsPageTitle />
          <PostsLoading />
        </>
      }
    >
      <Posts session={check.session} />
    </Suspense>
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
