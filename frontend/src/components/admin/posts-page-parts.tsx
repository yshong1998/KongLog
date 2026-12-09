/*
 * 글 관리 화면의 여러 상태가 함께 쓰는 조각들.
 * 서버에서 그리는 상태(불러오는 중, 오류)와 브라우저에서 그리는 상태(글 표, 글이 없을 때)가 같이 쓴다.
 */

import Link from "next/link";
import { RetryButton } from "@/components/admin/retry-button";
import { AlertIcon, PlusIcon, SpinnerIcon } from "@/components/icons";
import { NEW_POST_PATH } from "@/lib/routes";

/** 내용을 담는 카드. 표 자리에 나오는 상태들이 이 안에 들어간다. */
const STATE_CARD = "rounded-md border border-line bg-surface p-6";

/** 새 글을 쓰는 에디터로 가는 버튼. 이 화면의 기본 버튼이라 한 번에 하나만 그린다. */
export function NewPostLink() {
  return (
    <Link
      href={NEW_POST_PATH}
      className="flex min-h-11 items-center justify-center gap-2 rounded-pill border border-bean-deep bg-bean px-6 text-small font-bold text-on-bean"
    >
      <PlusIcon />새 글
    </Link>
  );
}

/**
 * 화면 제목과 "새 글" 버튼.
 * 글이 하나도 없을 때는 빈 상태 안에 "새 글" 버튼이 있어서, 여기서는 버튼을 뺀다(기본 버튼은 한 화면에 하나).
 */
export function PostsPageTitle({ newPost = true }: { newPost?: boolean }) {
  return (
    <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
      <h1 className="grow text-h1">글 관리</h1>
      {newPost && <NewPostLink />}
    </div>
  );
}

/** 글이 하나도 없을 때. 무엇이 없는지와 다음에 할 일을 알린다. */
export function PostsEmpty() {
  return (
    <div className={STATE_CARD}>
      <div className="flex flex-col items-center gap-2 py-10 text-center">
        <p className="text-h3">아직 글이 없어요</p>
        <p className="text-ink-muted">첫 글을 써 보세요.</p>
        <div className="mt-2">
          <NewPostLink />
        </div>
      </div>
    </div>
  );
}

/** 글을 불러오는 중. 글이 들어올 자리를 막대로 표시한다. 화면 전체를 가리지 않고 표 자리만 바꾼다. */
export function PostsLoading() {
  return (
    <div className={STATE_CARD}>
      <div aria-busy="true" className="flex flex-col gap-6 py-2">
        <p role="status" className="flex items-center gap-2 text-ink-muted">
          <SpinnerIcon />
          글을 불러오고 있어요
        </p>
        {[
          ["w-2/3", "w-2/5"],
          ["w-5/6", "w-1/3"],
          ["w-3/5", "w-1/2"],
        ].map(([first, second]) => (
          <div key={first} aria-hidden="true" className="flex flex-col gap-2">
            <span className={`block h-4 rounded-sm bg-surface-sunken ${first}`} />
            <span
              className={`block h-4 rounded-sm bg-surface-sunken ${second}`}
            />
          </div>
        ))}
      </div>
    </div>
  );
}

/** 글을 불러오지 못했을 때. 오류 코드는 보여 주지 않고, 다시 시도할 수 있게 한다. */
export function PostsError() {
  return (
    <div className={STATE_CARD}>
      <div
        role="alert"
        className="flex flex-col items-center gap-2 py-10 text-center"
      >
        <p className="flex items-center gap-2 text-h3">
          <AlertIcon />
          글을 불러오지 못했어요
        </p>
        <p className="text-ink-muted">
          잠깐 문제가 생겼어요. 다시 시도해 주세요.
        </p>
        <div className="mt-2">
          <RetryButton />
        </div>
      </div>
    </div>
  );
}
