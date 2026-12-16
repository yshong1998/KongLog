import { GuardedLink } from "@/components/admin/leave-guard";
import {
  AlertIcon,
  BackIcon,
  CheckIcon,
  DotIcon,
  SpinnerIcon,
} from "@/components/icons";
import { StatusBadge } from "@/components/status-badge";
import type { PostStatus } from "@/lib/api";
import { ADMIN_POSTS_PATH } from "@/lib/routes";

/** 저장 상태. none은 아직 아무것도 적지 않은 새 글이다. */
export type SaveState = "none" | "saved" | "saving" | "dirty" | "failed";

const BUTTON =
  "flex min-h-11 items-center justify-center gap-2 rounded-pill border px-6 text-small aria-disabled:border-line aria-disabled:bg-surface-sunken aria-disabled:font-semibold aria-disabled:text-ink-muted";

/**
 * 에디터 맨 위의 동작 줄: 목록으로, 저장 상태, 상태 표시, 게시 또는 게시 취소, 저장.
 * 기본 버튼은 저장이다. 글을 공개하는 일은 실수로 누르기 쉬운 자리에 두지 않는다.
 * 글이 길면 아래에서 쓰다가도 저장할 수 있게, 넓은 화면에서는 줄이 위에 붙어 따라온다.
 * 좁은 화면에서는 줄이 두세 줄로 접혀 화면을 많이 가려서 붙이지 않는다.
 */
export function ActionBar({
  saveState,
  savedAt,
  status,
  locked,
  statusTask,
  onTogglePublish,
  onSave,
}: {
  saveState: SaveState;
  /** 저장한 시각. 화면에 보일 모양 그대로다. */
  savedAt: string;
  status: PostStatus;
  /** 저장이나 게시를 처리하는 중인지. 그동안 누른 것은 부모가 받지 않는다. */
  locked: boolean;
  /** 게시나 게시 취소를 처리하는 중이면 버튼에 보일 문구. */
  statusTask: string | undefined;
  onTogglePublish: () => void;
  onSave: () => void;
}) {
  return (
    <div className="border-b border-line bg-surface lg:sticky lg:top-0 lg:z-1">
      <div className="mx-auto flex max-w-admin flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2">
        <GuardedLink
          href={ADMIN_POSTS_PATH}
          className="flex min-h-11 items-center gap-1 text-small text-link underline"
        >
          <BackIcon />
          목록으로
        </GuardedLink>
        {/* 화면 낭독기가 바뀐 상태를 읽도록, 보여 줄 것이 없을 때도 자리는 남겨 둔다. */}
        <div role="status" className="flex grow text-small">
          <SaveStatus state={saveState} savedAt={savedAt} />
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <StatusBadge status={status} />
          {/* 처리 중에도 포커스를 잃지 않도록 disabled 대신 aria-disabled를 쓴다. */}
          <button
            type="button"
            aria-disabled={locked}
            onClick={onTogglePublish}
            className={`${BUTTON} border-line-strong bg-surface font-semibold`}
          >
            {statusTask !== undefined ? (
              <>
                <SpinnerIcon />
                {statusTask}
              </>
            ) : status === "PUBLISHED" ? (
              "게시 취소"
            ) : (
              "게시"
            )}
          </button>
          <button
            type="button"
            aria-disabled={locked}
            onClick={onSave}
            className={`${BUTTON} border-bean-deep bg-bean font-bold text-on-bean`}
          >
            저장
          </button>
        </div>
      </div>
    </div>
  );
}

/** 저장 상태를 하나만 보여 준다. 색이 아니라 아이콘과 문구로 구분한다. */
function SaveStatus({ state, savedAt }: { state: SaveState; savedAt: string }) {
  switch (state) {
    case "none":
      return null;
    case "saved":
      return (
        <span className="flex items-center gap-1 text-ink-muted">
          <CheckIcon />
          저장했어요 · {savedAt}
        </span>
      );
    case "saving":
      return (
        <span className="flex items-center gap-1 text-ink-muted">
          <SpinnerIcon />
          저장하고 있어요
        </span>
      );
    case "dirty":
      return (
        <span className="flex items-center gap-1 font-semibold">
          <DotIcon />
          저장하지 않은 변경이 있어요
        </span>
      );
    case "failed":
      return (
        <span className="flex items-center gap-1 font-semibold text-danger">
          <AlertIcon />
          저장하지 못했어요
        </span>
      );
  }
}
