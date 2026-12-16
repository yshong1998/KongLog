import { AdminNav } from "@/components/admin/admin-nav";
import { GuardedLink } from "@/components/admin/leave-guard";
import { LogoutButton } from "@/components/admin/logout-button";
import { SITE_NAME } from "@/lib/site";

/**
 * 관리자 화면 위쪽에 보이는 상단 메뉴. 블로그 헤더 대신 쓴다.
 * 블로그 이름과 "관리자" 표시, 관리자 메뉴, 블로그로 가는 링크, 로그아웃 버튼이 있다.
 * 관리자인 것이 확인된 뒤에만 그린다(app/admin/layout.tsx).
 */
export function AdminHeader() {
  return (
    <header className="border-b border-line">
      <div className="mx-auto flex max-w-admin flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2">
        <GuardedLink href="/" className="flex min-h-11 items-center gap-2">
          <span
            aria-hidden="true"
            className="block size-4 rounded-pill border border-bean-deep bg-bean"
          />
          <span className="font-display text-wordmark">{SITE_NAME}</span>
        </GuardedLink>
        <span className="rounded-pill bg-surface-sunken px-4 py-1 text-small font-semibold">
          관리자
        </span>
        <AdminNav />
        <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
          <GuardedLink
            href="/"
            className="flex min-h-11 items-center text-small text-link underline"
          >
            블로그 보기
          </GuardedLink>
          <LogoutButton />
        </div>
      </div>
    </header>
  );
}
