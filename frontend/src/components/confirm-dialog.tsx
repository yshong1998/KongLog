"use client";

import { useId, useLayoutEffect, useRef } from "react";

const BUTTON =
  "flex min-h-11 items-center justify-center rounded-pill border px-6 text-small";

const BUTTON_TONES = {
  /** 보조 버튼. */
  secondary: `${BUTTON} border-line-strong bg-surface font-semibold text-ink`,
  /** 기본 버튼. 내용을 지키는 선택처럼 권하는 쪽이 있을 때 쓴다. */
  primary: `${BUTTON} border-bean-deep bg-bean font-bold text-on-bean`,
  /** 위험 버튼. 삭제를 실행하는 버튼에만 쓴다. */
  danger: `${BUTTON} border-danger bg-surface font-semibold text-danger`,
};

/*
 * 확인 창. 되돌리기 어렵거나 내용을 잃을 수 있는 동작 앞에서 한 번 더 묻는다.
 * 화면에 넣으면 열리고, 빼면 닫힌다. 열려 있는 동안 뒤 화면은 누를 수 없다.
 *
 * 브라우저의 <dialog>를 쓴다. 포커스를 창 안에 가두는 것, Esc로 닫는 것,
 * 닫은 뒤 포커스를 원래 자리로 돌려놓는 것을 브라우저가 해 준다.
 * 열고 닫는 것은 브라우저의 함수(showModal, close)를 불러야 해서 클라이언트 컴포넌트다.
 */
export function ConfirmDialog({
  title,
  children,
  details,
  cancelLabel,
  other,
  confirmLabel,
  confirmTone = "secondary",
  onCancel,
  onConfirm,
}: {
  /** 짧은 제목. 예: "이 글을 삭제할까요?" */
  title: string;
  /** 본문. 일어날 일을 한두 문장으로 쓴다. */
  children: React.ReactNode;
  /** 본문 아래에 더 보여 줄 것. 목록이나 표처럼 문단 안에 넣을 수 없는 것을 넣는다. */
  details?: React.ReactNode;
  /** 그만두는 버튼의 문구. 왼쪽에 놓인다. */
  cancelLabel: string;
  /** 고를 것이 셋일 때 가운데에 놓는 버튼. 보조 버튼이다. */
  other?: { label: string; onSelect: () => void };
  /** 실행하는 버튼의 문구. "확인" 대신 실제로 일어나는 일을 쓴다. 예: "삭제" */
  confirmLabel: string;
  /** 실행하는 버튼의 모양. 어느 쪽을 골라도 잃는 내용이 있으면 보조 버튼 그대로 둔다. */
  confirmTone?: keyof typeof BUTTON_TONES;
  /** 그만둘 때. 그만두는 버튼, Esc, 창 바깥을 누를 때 불린다. */
  onCancel: () => void;
  onConfirm: () => void;
}) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleId = useId();

  // 화면에서 빠지기 전에 닫아야 포커스가 원래 자리로 돌아간다. 그래서 useEffect가 아니라 useLayoutEffect다.
  useLayoutEffect(() => {
    const dialog = dialogRef.current;
    if (dialog === null) {
      return;
    }
    // 처음 포커스는 창 안의 첫 버튼(그만두는 쪽)에 간다.
    dialog.showModal();
    return () => dialog.close();
  }, []);

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      /*
       * Esc를 누르면 브라우저가 창을 닫고 이 이벤트를 보낸다.
       * 이벤트는 닫힌 뒤에 늦게 온다. 그 사이 창이 다시 열려 있으면 지난 이벤트이므로 넘긴다.
       * (개발 모드는 화면에 넣는 일을 두 번 해 보는데, 그때 닫았다 다시 열면서 이런 이벤트가 생긴다.)
       */
      onClose={() => {
        if (dialogRef.current?.open === false) {
          onCancel();
        }
      }}
      // 창 바깥(뒤를 덮은 면)을 누르면 그만둔다. 창 안쪽을 누른 것은 안쪽 상자가 받는다.
      onClick={(event) => {
        if (event.target === event.currentTarget) {
          onCancel();
        }
      }}
      className="m-auto w-[calc(100%-2rem)] max-w-dialog rounded-md bg-surface text-ink backdrop:bg-scrim"
    >
      <div className="flex flex-col gap-4 p-6">
        <h2 id={titleId} className="text-h3">
          {title}
        </h2>
        <p>{children}</p>
        {details}
        <div className="flex flex-wrap justify-end gap-2">
          <button
            type="button"
            onClick={onCancel}
            className={BUTTON_TONES.secondary}
          >
            {cancelLabel}
          </button>
          {other !== undefined && (
            <button
              type="button"
              onClick={other.onSelect}
              className={BUTTON_TONES.secondary}
            >
              {other.label}
            </button>
          )}
          <button
            type="button"
            onClick={onConfirm}
            className={BUTTON_TONES[confirmTone]}
          >
            {confirmLabel}
          </button>
        </div>
      </div>
    </dialog>
  );
}
