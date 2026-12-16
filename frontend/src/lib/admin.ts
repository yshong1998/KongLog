/*
 * 관리자 화면이 서버에서 쓰는 확인. 서버 컴포넌트에서만 부른다.
 * 화면에서 가리는 것은 편의일 뿐이다. 관리자 API는 백엔드가 요청마다 관리자인지 확인한다.
 */

import type { Metadata } from "next";
import { cookies } from "next/headers";
import { notFound } from "next/navigation";
import { cache } from "react";
import { getMe, SESSION_COOKIE_NAME } from "@/lib/api";

/**
 * 지금 화면을 연 사람이 관리자인지 확인한 결과.
 * - admin: 관리자다. session은 백엔드를 부를 때 실어 보낼 세션 쿠키의 값이다.
 * - denied: 로그인하지 않았거나 관리자가 아니다.
 * - unknown: 확인하지 못했다. 백엔드에 닿지 못한 경우다.
 */
export type AdminCheck =
  | { state: "admin"; session: string }
  | { state: "denied" }
  | { state: "unknown" };

/**
 * 지금 화면을 연 사람이 관리자인지 확인한다.
 * 한 요청 안에서는 여러 번 불러도 백엔드에 한 번만 묻는다(cache). 레이아웃, 화면, 화면 제목이 함께 쓴다.
 */
export const checkAdmin = cache(async (): Promise<AdminCheck> => {
  const session = (await cookies()).get(SESSION_COOKIE_NAME)?.value;
  // 세션 쿠키가 없으면 로그인한 적이 없다. 백엔드에 묻지 않는다.
  if (session === undefined) {
    return { state: "denied" };
  }
  const me = await getMe(session);
  if (me.ok) {
    return me.data.admin ? { state: "admin", session } : { state: "denied" };
  }
  return "loggedOut" in me ? { state: "denied" } : { state: "unknown" };
});

/**
 * 관리자일 때만 다음으로 넘어가고, 백엔드를 부를 때 쓸 세션 쿠키의 값을 돌려준다.
 * - 로그인하지 않았거나 관리자가 아니면 "페이지를 찾을 수 없음" 화면을 보여 준다(app/not-found.tsx).
 *   관리자 화면이 있다는 것을 알리지 않으려고 로그인 화면으로 보내지 않는다.
 * - 확인하지 못했으면(백엔드에 닿지 못함) 오류 화면을 보여 준다(app/error.tsx).
 *
 * 레이아웃과 화면 양쪽에서 부른다. 레이아웃과 화면은 서버에서 따로따로 그려져서, 레이아웃에서만 확인하면
 * 화면의 틀(제목, 버튼 등)이 관리자가 아닌 사람에게도 내려간다. 화면에는 보이지 않아도 받은 내용 안에 들어 있게 된다.
 */
export async function requireAdmin(): Promise<string> {
  const check = await checkAdmin();
  if (check.state === "denied") {
    notFound();
  }
  if (check.state === "unknown") {
    throw new Error("관리자인지 확인하지 못했어요");
  }
  return check.session;
}

/**
 * 관리자 화면의 제목. 관리자에게만 화면 이름을 보여 준다.
 * 관리자가 아닌 사람에게는 "페이지를 찾을 수 없음" 화면과 같은 제목을 써서, 탭 제목으로 어떤 화면인지 드러나지 않게 한다.
 * 확인하지 못했으면 제목 없이 둔다. 화면은 오류 화면이 맡는다.
 */
export async function adminMetadata(title: string): Promise<Metadata> {
  const check = await checkAdmin();
  if (check.state === "admin") {
    return { title };
  }
  if (check.state === "denied") {
    return { title: "페이지를 찾을 수 없음" };
  }
  return {};
}
