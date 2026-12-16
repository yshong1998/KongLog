"use client";

import { usePathname } from "next/navigation";
import { GuardedLink } from "@/components/admin/leave-guard";
import { ADMIN_POSTS_PATH } from "@/lib/routes";

/** 관리자 메뉴. 순서대로 보인다. 지금은 글 관리 하나다. 댓글 관리는 5단계에서 더한다. */
const ADMIN_MENU = [{ label: "글 관리", href: ADMIN_POSTS_PATH }];

/*
 * 관리자 상단 메뉴의 메뉴 줄. 지금 보고 있는 메뉴를 표시한다.
 * 지금 주소를 알아야 해서 클라이언트 컴포넌트다.
 */
export function AdminNav() {
  const pathname = usePathname();

  return (
    <nav aria-label="관리자 메뉴" className="flex grow gap-2">
      {ADMIN_MENU.map((item) => {
        // 그 메뉴의 화면이거나 그 아래 화면(글 관리 아래의 에디터)이면 지금 메뉴다.
        const current =
          pathname === item.href || pathname.startsWith(`${item.href}/`);
        return (
          <GuardedLink
            key={item.href}
            href={item.href}
            // 그 화면 자체일 때만 "page"다. 아래 화면에서는 이 메뉴에 속한다는 뜻의 "true"를 쓴다.
            aria-current={
              pathname === item.href ? "page" : current ? "true" : undefined
            }
            // 지금 메뉴는 색만이 아니라 굵은 글자와 밑줄로도 구분한다.
            className={`flex min-h-11 items-center px-4 ${
              current
                ? "font-bold text-link underline decoration-2 underline-offset-8"
                : "font-semibold hover:underline"
            }`}
          >
            {item.label}
          </GuardedLink>
        );
      })}
    </nav>
  );
}
