/* 입력란이 있는 화면(로그인, 에디터)이 함께 쓰는 모양과 조각. */

import { AlertIcon } from "@/components/icons";

/** 입력 위에 두는 이름표. */
export const LABEL_CLASS = "text-small font-semibold";

/** 글자를 입력받는 칸. 글자 크기와 안쪽 여백은 쓰는 쪽에서 정한다. 오류는 aria-invalid로 알린다. */
export const INPUT_BOX_CLASS =
  "min-h-11 w-full rounded-md border border-line-strong bg-surface text-ink disabled:border-line disabled:bg-surface-sunken disabled:text-ink-muted aria-invalid:border-2 aria-invalid:border-danger";

/** 한 줄 입력. */
export const INPUT_CLASS = `${INPUT_BOX_CLASS} px-4 text-body`;

/** 입력란 아래의 오류 문구. 색만 바꾸지 않고 아이콘과 문구를 함께 둔다. */
export function FieldError({ id, message }: { id: string; message: string }) {
  return (
    <p id={id} className="flex items-center gap-1 text-small text-danger">
      <AlertIcon />
      {message}
    </p>
  );
}

/** 입력란 아래의 도움말 한 줄. */
export function FieldHint({
  id,
  children,
}: {
  id: string;
  children: React.ReactNode;
}) {
  return (
    <p id={id} className="text-small text-ink-muted">
      {children}
    </p>
  );
}
