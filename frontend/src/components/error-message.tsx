"use client";

/**
 * 화면을 그리다 오류가 났을 때 보여 주는 문구와 "다시 시도" 버튼.
 * 오류 화면 두 곳(app/(site)/error.tsx, app/error.tsx)이 함께 쓴다.
 */
export function ErrorMessage({ retry }: { retry: () => void }) {
  return (
    <div
      role="alert"
      className="mx-auto flex max-w-content flex-col gap-6 pt-16"
    >
      <div className="flex flex-col gap-2">
        <h1 className="text-h1">잠시 문제가 생겼어요</h1>
        <p className="text-ink-muted">
          내용을 불러오지 못했어요. 잠시 뒤에 다시 시도해 주세요.
        </p>
      </div>
      <div className="flex">
        <button
          type="button"
          onClick={() => retry()}
          className="flex min-h-11 items-center rounded-pill bg-bean px-6 text-small font-semibold text-on-bean"
        >
          다시 시도
        </button>
      </div>
    </div>
  );
}
