"use client";

import { useRef, useState } from "react";
import { useLeave } from "@/components/admin/leave-guard";
import { SpinnerIcon } from "@/components/icons";
import { useToast } from "@/components/toast";
import { logout } from "@/lib/api";
import { AFTER_LOGOUT_PATH } from "@/lib/routes";

/*
 * 로그아웃 버튼. 누르면 로그아웃하고 홈으로 간다.
 * 브라우저에서 백엔드로 보내야 해서 클라이언트 컴포넌트다.
 */
export function LogoutButton() {
  const showToast = useToast();
  const leave = useLeave();
  const [sending, setSending] = useState(false);
  /** 보내는 중인지. 상태(sending)는 화면이 다시 그려진 뒤에야 바뀌어서, 바로 바뀌는 값으로 한 번 더 막는다. */
  const locked = useRef(false);

  async function handleClick() {
    if (locked.current) {
      return;
    }
    locked.current = true;
    setSending(true);

    const result = await logout();
    if (result.ok) {
      /*
       * 화면을 통째로 새로 연다. 화면 안에서만 옮겨 가면(router) 브라우저가 기억해 둔
       * 관리자 화면이 남아서, 로그아웃한 뒤에도 뒤로 가기로 다시 보일 수 있다.
       * 화면이 바뀔 때까지 "처리 중" 그대로 둔다.
       */
      window.location.assign(AFTER_LOGOUT_PATH);
      return;
    }
    locked.current = false;
    setSending(false);
    showToast("failure", "로그아웃하지 못했어요. 다시 시도해 주세요.");
  }

  return (
    // 보내는 동안에도 포커스를 잃지 않도록 disabled 대신 aria-disabled를 쓴다.
    <button
      type="button"
      aria-disabled={sending}
      // 에디터에 저장하지 않은 내용이 있으면 먼저 묻는다.
      onClick={() => leave(() => void handleClick())}
      className="flex min-h-11 items-center justify-center gap-2 rounded-pill border border-line-strong bg-surface px-6 text-small font-semibold aria-disabled:border-line aria-disabled:bg-surface-sunken aria-disabled:text-ink-muted"
    >
      {sending ? (
        <>
          <SpinnerIcon />
          로그아웃하고 있어요
        </>
      ) : (
        "로그아웃"
      )}
    </button>
  );
}
