"use client";

import {
  createContext,
  use,
  useCallback,
  useEffect,
  useRef,
  useState,
} from "react";
import { AlertIcon, CheckIcon, CloseIcon } from "@/components/icons";

/** 알림의 종류. success는 잠깐 떴다 사라지고, failure는 닫을 때까지 남는다. */
type ToastTone = "success" | "failure";

type Toast = { id: number; tone: ToastTone; message: string };

/** 짧은 알림을 띄운다. 이미 떠 있는 알림은 새 알림으로 바뀐다. */
export type ShowToast = (tone: ToastTone, message: string) => void;

const ToastContext = createContext<ShowToast | null>(null);

/** 성공 알림이 떠 있는 시간. */
const SUCCESS_TOAST_MS = 4000;

/*
 * 짧은 알림을 띄우는 자리. 저장, 게시, 삭제처럼 방금 한 동작의 결과를 한 문장으로 알린다.
 * 화면 아래 가운데에 뜬다. 이 안쪽의 컴포넌트가 useToast()로 알림을 띄운다.
 * 떠 있는 알림을 기억해야 해서 클라이언트 컴포넌트다.
 */
export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [toast, setToast] = useState<Toast | null>(null);
  const lastId = useRef(0);

  const show = useCallback<ShowToast>((tone, message) => {
    lastId.current += 1;
    setToast({ id: lastId.current, tone, message });
  }, []);

  // 성공 알림은 몇 초 뒤에 사라진다. 그 사이 다른 알림으로 바뀌었으면 건드리지 않는다.
  useEffect(() => {
    if (toast === null || toast.tone !== "success") {
      return;
    }
    const timer = setTimeout(() => {
      setToast((current) => (current?.id === toast.id ? null : current));
    }, SUCCESS_TOAST_MS);
    return () => clearTimeout(timer);
  }, [toast]);

  return (
    <ToastContext value={show}>
      {children}
      {/*
       * 화면 낭독기가 새 알림을 읽도록, 알림이 없을 때도 이 자리는 화면에 남겨 둔다.
       * 자리 자체는 눌리지 않게 하고(pointer-events-none) 알림만 눌리게 한다.
       */}
      <div
        role="status"
        className="pointer-events-none fixed inset-x-0 bottom-6 z-10 flex justify-center px-4"
      >
        {toast !== null && (
          <div
            key={toast.id}
            className={`pointer-events-auto flex min-h-11 items-center gap-2 rounded-md bg-ink pl-4 text-small font-semibold text-bg ${
              toast.tone === "failure" ? "" : "pr-4"
            }`}
          >
            {/* 성공과 실패를 색이 아니라 아이콘과 문구로 구분한다. */}
            {toast.tone === "success" ? <CheckIcon /> : <AlertIcon />}
            {/* 문구가 길어 두 줄이 되면 위아래에 여백이 생기게 한다. 한 줄일 때는 알림의 높이가 그대로다. */}
            <span className="py-2">{toast.message}</span>
            {toast.tone === "failure" && (
              <button
                type="button"
                aria-label="알림 닫기"
                onClick={() => setToast(null)}
                className="flex size-11 shrink-0 items-center justify-center rounded-pill"
              >
                <CloseIcon />
              </button>
            )}
          </div>
        )}
      </div>
    </ToastContext>
  );
}

/** 짧은 알림을 띄우는 함수를 돌려준다. ToastProvider 안쪽에서만 쓴다. */
export function useToast(): ShowToast {
  const show = use(ToastContext);
  if (show === null) {
    throw new Error("useToast는 ToastProvider 안쪽에서만 쓸 수 있어요");
  }
  return show;
}
