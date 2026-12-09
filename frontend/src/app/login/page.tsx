import type { Metadata } from "next";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { Suspense } from "react";
import { LoginForm } from "@/components/login-form";
import { getMe, SESSION_COOKIE_NAME } from "@/lib/api";
import { AFTER_LOGIN_PATH } from "@/lib/routes";

/*
 * 제목만 넣는다. 로그인 화면은 검색 결과에 나올 이유가 없어서(robots.ts에서 막는다)
 * canonical 주소와 공유용 정보를 넣는 pageMetadata()를 쓰지 않는다.
 */
export const metadata: Metadata = {
  title: "로그인",
};

/**
 * 로그인. 한 가지 일만 하는 좁은 폼 화면이다.
 * 헤더에 이 화면으로 오는 버튼은 없다. 관리자가 /login 주소로 직접 들어온다.
 */
export default function LoginPage() {
  return (
    <div className="mx-auto flex max-w-form flex-col gap-6 pt-16">
      <h1 className="text-h1">로그인</h1>
      {/* 쿠키는 요청마다 달라서 미리 만들어 둘 수 없다. 확인하는 동안에는 아래 문구가 먼저 보인다. */}
      <Suspense fallback={<p className="text-ink-muted">불러오고 있어요.</p>}>
        <LoginFormUnlessLoggedIn />
      </Suspense>
    </div>
  );
}

/**
 * 이미 로그인한 사람은 폼을 보여 주지 않고 바로 보낸다. 그 밖에는 폼을 보여 준다.
 * 로그인했는지 확인하지 못했을 때(백엔드에 닿지 못함)도 폼을 보여 준다. 로그인을 시도하면 거기서 실패를 알린다.
 */
async function LoginFormUnlessLoggedIn() {
  const session = (await cookies()).get(SESSION_COOKIE_NAME)?.value;
  // 세션 쿠키가 없으면 로그인한 적이 없다. 백엔드에 묻지 않는다.
  if (session !== undefined) {
    const me = await getMe(session);
    if (me.ok) {
      redirect(AFTER_LOGIN_PATH);
    }
  }
  return <LoginForm />;
}
