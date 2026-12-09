"use client";

import { useRouter } from "next/navigation";
import { useTransition } from "react";
import { SpinnerIcon } from "@/components/icons";

/*
 * "다시 시도" 버튼. 누르면 지금 화면을 서버에서 다시 받아 그린다.
 * 버튼을 누르는 것을 받아야 해서 클라이언트 컴포넌트다.
 */
export function RetryButton() {
  const router = useRouter();
  // 다시 받는 동안에는 pending이 true다. 받은 화면으로 바뀌면 false가 된다.
  const [pending, startRetry] = useTransition();

  return (
    // 불러오는 동안에도 포커스를 잃지 않도록 disabled 대신 aria-disabled를 쓴다.
    <button
      type="button"
      aria-disabled={pending}
      onClick={() => {
        if (!pending) {
          startRetry(() => router.refresh());
        }
      }}
      className="flex min-h-11 items-center justify-center gap-2 rounded-pill border border-line-strong bg-surface px-6 text-small font-semibold aria-disabled:border-line aria-disabled:bg-surface-sunken aria-disabled:text-ink-muted"
    >
      {pending ? (
        <>
          <SpinnerIcon />
          불러오고 있어요
        </>
      ) : (
        "다시 시도"
      )}
    </button>
  );
}
