import { SiteFooter } from "@/components/site-footer";
import { SiteHeader } from "@/components/site-header";

/**
 * 공개 화면의 틀. 블로그 헤더, 본문 자리, 푸터다.
 * 공개 화면의 레이아웃(app/(site)/layout.tsx)이 쓰고, 어느 레이아웃에도 속하지 않는
 * "페이지를 찾을 수 없음" 화면과 오류 화면(app/not-found.tsx, app/error.tsx)도 같은 틀을 쓴다.
 * 관리자 화면은 이 틀을 쓰지 않는다.
 */
export function SiteShell({ children }: { children: React.ReactNode }) {
  return (
    <>
      <SiteHeader />
      <main className="mx-auto w-full max-w-wide flex-1 px-4">{children}</main>
      <SiteFooter />
    </>
  );
}
