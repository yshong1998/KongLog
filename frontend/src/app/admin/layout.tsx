import { notFound } from "next/navigation";
import { Suspense } from "react";
import { AdminHeader } from "@/components/admin/admin-header";
import { ToastProvider } from "@/components/toast";
import { checkAdmin } from "@/lib/admin";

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

/**
 * 관리자에게만 안쪽을 보여 준다.
 * - 로그인하지 않았거나 관리자가 아니면 "페이지를 찾을 수 없음" 화면을 보여 준다(app/not-found.tsx).
 *   관리자 화면이 있다는 것을 알리지 않으려고 로그인 화면으로 보내지 않는다.
 * - 확인하지 못했으면(백엔드에 닿지 못함) 오류 화면을 보여 준다(app/error.tsx).
 */
async function AdminOnly({ children }: { children: React.ReactNode }) {
  const check = await checkAdmin();
  if (check.state === "denied") {
    notFound();
  }
  if (check.state === "unknown") {
    throw new Error("관리자인지 확인하지 못했어요");
  }

  return (
    // 짧은 알림은 로그아웃 버튼과 각 화면이 함께 쓴다. 그래서 상단 메뉴까지 감싼다.
    <ToastProvider>
      <AdminHeader />
      <main className="mx-auto flex w-full max-w-admin flex-1 flex-col gap-4 px-4 pt-6 pb-16 md:gap-6 md:pt-10">
        {children}
      </main>
    </ToastProvider>
  );
}
