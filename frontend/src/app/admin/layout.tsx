import { Suspense } from "react";
import { AdminHeader } from "@/components/admin/admin-header";
import { LeaveGuardProvider } from "@/components/admin/leave-guard";
import { ToastProvider } from "@/components/toast";
import { requireAdmin } from "@/lib/admin";

/**
 * 관리자 화면의 레이아웃. /admin 아래의 모든 화면에 적용된다.
 * 관리자인지 먼저 확인하고, 관리자에게만 관리자 상단 메뉴와 화면을 보여 준다.
 */
export default function AdminLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    /*
     * 관리자인지는 쿠키를 읽어야 알 수 있어서 요청마다 확인한다. 미리 만들어 둘 수 없다.
     * 확인하는 동안 보이는 것에는 관리자 메뉴를 넣지 않는다. 관리자가 아닌 사람에게도 보이기 때문이다.
     */
    <Suspense
      fallback={
        <p className="mx-auto w-full max-w-admin px-4 pt-10 text-ink-muted">
          불러오고 있어요.
        </p>
      }
    >
      <AdminOnly>{children}</AdminOnly>
    </Suspense>
  );
}

/** 관리자에게만 안쪽을 보여 준다. 관리자가 아니면 requireAdmin이 다른 화면으로 바꾼다. */
async function AdminOnly({ children }: { children: React.ReactNode }) {
  await requireAdmin();

  return (
    // 짧은 알림은 로그아웃 버튼과 각 화면이 함께 쓴다. 그래서 상단 메뉴까지 감싼다.
    // 나가기 전에 묻는 장치도 상단 메뉴의 링크와 에디터가 함께 쓴다. 본문의 폭은 각 화면이 정한다(AdminMain).
    <ToastProvider>
      <LeaveGuardProvider>
        <AdminHeader />
        {children}
      </LeaveGuardProvider>
    </ToastProvider>
  );
}
