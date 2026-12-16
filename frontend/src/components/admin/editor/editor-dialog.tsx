import { UnpublishDialog } from "@/components/admin/unpublish-dialog";
import { ConfirmDialog } from "@/components/confirm-dialog";
import type { AdminPost } from "@/lib/api";
import { postPath } from "@/lib/routes";

/** 저장이 끝난 뒤에 할 일. 확인 창을 거치는 동안에도 기억해 둔다. */
export type AfterSave =
  | { kind: "stay" }
  | { kind: "publish" }
  | { kind: "leave"; proceed: () => void };

/** 에디터가 묻는 것. 한 번에 하나만 묻는다. */
export type Question =
  /** 저장하지 않고 나가려 한다. */
  | { kind: "leave"; proceed: () => void }
  | { kind: "unpublish" }
  /** 게시된 글의 주소가 바뀐다. */
  | {
      kind: "slug";
      from: string;
      to: string;
      after: AfterSave;
      overwrite: boolean;
    }
  /** 에디터를 연 뒤에 다른 곳에서 글이 바뀌었다. 지금 저장된 글을 읽지 못했으면 latest와 changedAt이 null이다. */
  | {
      kind: "conflict";
      latest: AdminPost | null;
      changedAt: string | null;
      after: AfterSave;
    };

/** 에디터의 확인 창. 무엇을 묻는지에 따라 문구와 버튼을 정한다. 버튼을 누르면 창을 닫고 나서 그 일을 한다. */
export function EditorDialog({
  question,
  onClose,
  onLeave,
  onSaveAndLeave,
  onUnpublish,
  onKeepSlug,
  onChangeSlug,
  onReload,
  onOverwrite,
}: {
  question: Question;
  onClose: () => void;
  onLeave: (proceed: () => void) => void;
  onSaveAndLeave: (proceed: () => void) => void;
  onUnpublish: () => void;
  onKeepSlug: (slug: string) => void;
  onChangeSlug: (after: AfterSave, overwrite: boolean) => void;
  onReload: () => void;
  onOverwrite: (after: AfterSave, latest: AdminPost | null) => void;
}) {
  function closeThen(action: () => void) {
    return () => {
      onClose();
      action();
    };
  }

  // key가 다르면 다른 창이다. 한 창에서 이어서 다른 것을 물을 때 앞의 창을 닫고 새로 연다.
  switch (question.kind) {
    case "leave":
      return (
        <ConfirmDialog
          key="leave"
          title="저장하지 않은 변경이 있어요"
          cancelLabel="계속 쓰기"
          other={{
            label: "저장하지 않고 나가기",
            onSelect: closeThen(() => onLeave(question.proceed)),
          }}
          confirmLabel="저장하고 나가기"
          confirmTone="primary"
          onCancel={onClose}
          onConfirm={closeThen(() => onSaveAndLeave(question.proceed))}
        >
          지금 나가면 고친 내용이 사라져요.
        </ConfirmDialog>
      );
    case "unpublish":
      return (
        <UnpublishDialog
          key="unpublish"
          onCancel={onClose}
          onConfirm={closeThen(onUnpublish)}
        />
      );
    case "slug":
      return (
        <ConfirmDialog
          key="slug"
          title="글 주소를 바꿀까요?"
          details={
            <dl className="flex flex-col gap-1 rounded-md bg-surface-sunken px-4 py-2 text-small">
              <div className="flex flex-wrap gap-x-2">
                <dt className="text-ink-muted">지금 주소</dt>
                <dd className="min-w-0 font-mono">{postPath(question.from)}</dd>
              </div>
              <div className="flex flex-wrap gap-x-2">
                <dt className="text-ink-muted">바꿀 주소</dt>
                <dd className="min-w-0 font-mono">{postPath(question.to)}</dd>
              </div>
            </dl>
          }
          cancelLabel="그대로 두기"
          confirmLabel="주소 바꾸기"
          confirmTone="primary"
          onCancel={closeThen(() => onKeepSlug(question.from))}
          onConfirm={closeThen(() =>
            onChangeSlug(question.after, question.overwrite),
          )}
        >
          이미 게시된 글이에요. 주소를 바꾸면 예전 주소로 들어온 사람은 글을
          찾지 못해요.
        </ConfirmDialog>
      );
    case "conflict":
      return (
        <ConfirmDialog
          key="conflict"
          title="다른 곳에서 이 글이 수정됐어요"
          details={
            <ul className="flex list-disc flex-col gap-1 pl-6 text-small text-ink-muted">
              <li>다시 불러오면 내가 고친 내용이 사라져요.</li>
              <li>덮어쓰면 다른 곳에서 고친 내용이 사라져요.</li>
            </ul>
          }
          cancelLabel="돌아가기"
          other={{ label: "다시 불러오기", onSelect: closeThen(onReload) }}
          confirmLabel="내 내용으로 덮어쓰기"
          onCancel={onClose}
          onConfirm={closeThen(() =>
            onOverwrite(question.after, question.latest),
          )}
        >
          {question.changedAt === null
            ? "에디터를 연 뒤에 다른 곳에서 내용이 바뀌었어요."
            : `에디터를 연 뒤인 ${question.changedAt}에 다른 곳에서 내용이 바뀌었어요.`}{" "}
          어느 쪽을 남길지 골라 주세요.
        </ConfirmDialog>
      );
  }
}
