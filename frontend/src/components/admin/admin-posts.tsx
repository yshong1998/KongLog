"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useRef, useState, useTransition } from "react";
import { PostActionsMenu } from "@/components/admin/post-actions-menu";
import {
  PostsEmpty,
  PostsPageTitle,
} from "@/components/admin/posts-page-parts";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { CheckIcon } from "@/components/icons";
import { StatusBadge } from "@/components/status-badge";
import { useToast } from "@/components/toast";
import {
  deletePost,
  publishPost,
  unpublishPost,
  type AdminPostSummary,
  type PostActionResult,
  type PostStatus,
  type PublishField,
} from "@/lib/api";
import { formatDate, formatDateTime } from "@/lib/date";
import { clearPostCache } from "@/lib/post-cache";
import { editPostPath } from "@/lib/routes";

/** 상태 필터에서 고른 것. ALL은 전체다. */
type Filter = "ALL" | PostStatus;

const FILTERS: { value: Filter; label: string }[] = [
  { value: "ALL", label: "전체" },
  { value: "DRAFT", label: "초안" },
  { value: "PUBLISHED", label: "게시" },
];

/** 그 상태의 글이 하나도 없을 때의 문구. */
const FILTER_EMPTY_MESSAGE: Record<PostStatus, string> = {
  DRAFT: "초안이 없어요",
  PUBLISHED: "게시한 글이 없어요",
};

/** 글에 하는 동작. 수정은 에디터로 가는 링크라 여기에 없다. */
type Action = "publish" | "unpublish" | "delete";

const ACTIONS: Record<
  Action,
  {
    send: (id: number) => Promise<PostActionResult>;
    /** 성공했을 때의 알림. */
    done: string;
    /** 실패했을 때의 알림. */
    failed: string;
  }
> = {
  publish: {
    send: publishPost,
    done: "게시했어요",
    failed: "게시하지 못했어요. 다시 시도해 주세요.",
  },
  unpublish: {
    send: unpublishPost,
    done: "게시를 취소했어요",
    failed: "게시를 취소하지 못했어요. 다시 시도해 주세요.",
  },
  delete: {
    send: deletePost,
    done: "삭제했어요",
    failed: "삭제하지 못했어요. 다시 시도해 주세요.",
  },
};

/** 동작은 끝났는데 독자 화면의 캐시를 비우지 못했을 때, 끝났다는 알림 뒤에 붙이는 문구. */
const CACHE_LEFT_MESSAGE = "독자 화면에는 예전 내용이 한동안 보일 수 있어요.";

/** 게시에 필요한 칸의 화면 이름. 이 순서대로 알린다. */
const PUBLISH_FIELD_LABELS: [PublishField, string][] = [
  ["title", "제목"],
  ["slug", "슬러그"],
  ["summary", "요약"],
  ["content", "본문"],
];

/** 게시하지 못한 까닭이 빈 칸일 때의 알림. 예: "게시하지 못했어요. 슬러그, 요약을 채워 주세요." */
function missingFieldsMessage(missing: PublishField[]): string {
  const labels = PUBLISH_FIELD_LABELS.filter(([field]) =>
    missing.includes(field),
  ).map(([, label]) => label);
  // 마지막 이름에 받침이 있으면 "을", 없으면 "를"이다. 받침이 없는 이름은 슬러그뿐이다.
  const particle = labels.at(-1) === "슬러그" ? "를" : "을";
  return `게시하지 못했어요. ${labels.join(", ")}${particle} 채워 주세요.`;
}

const TH = "px-4 py-2 text-left text-small font-bold whitespace-nowrap";
const TD = "px-4 py-2 align-middle text-small";
/** 행의 동작. 글자 버튼이다. 처리 중에는 누를 수 없다는 것을 색과 밑줄로 함께 알린다. */
const ROW_ACTION =
  "flex min-h-11 items-center text-small underline aria-disabled:cursor-default aria-disabled:text-ink-muted aria-disabled:no-underline";
const SECONDARY_BUTTON =
  "flex min-h-11 items-center justify-center rounded-pill border border-line-strong bg-surface px-6 text-small font-semibold";

/*
 * 글 관리 화면의 내용. 상태 필터, 글 표(좁은 화면에서는 카드 목록), 확인 창이 있다.
 * 글 목록은 서버에서 받아 넘겨준다. 동작(게시, 게시 취소, 삭제)이 끝나면 화면을 서버에서 다시 받아 목록을 맞춘다.
 * 고른 필터와 열린 확인 창을 기억하고 동작을 브라우저에서 보내야 해서 클라이언트 컴포넌트다.
 */
export function AdminPosts({ posts }: { posts: AdminPostSummary[] }) {
  const router = useRouter();
  const showToast = useToast();
  const [filter, setFilter] = useState<Filter>("ALL");
  /** 열려 있는 확인 창. 삭제와 게시 취소만 확인 창을 거친다. */
  const [confirming, setConfirming] = useState<{
    action: "unpublish" | "delete";
    post: AdminPostSummary;
  } | null>(null);
  /** 동작을 보내는 중인지. */
  const [sending, setSending] = useState(false);
  /** 상태(sending)는 화면이 다시 그려진 뒤에야 바뀌어서, 바로 바뀌는 값으로 한 번 더 막는다. */
  const sendingNow = useRef(false);
  // 목록을 다시 받는 동안에는 refreshing이 true다.
  const [refreshing, startRefresh] = useTransition();

  /** 동작을 보내거나 목록을 다시 받는 동안에는 다른 동작을 받지 않는다. */
  const locked = sending || refreshing;

  /** 목록을 서버에서 다시 받는다. 순서(마지막 수정 최신순)도 백엔드가 주는 대로 맞춰진다. */
  function refresh() {
    startRefresh(() => router.refresh());
  }

  async function run(action: Action, post: AdminPostSummary) {
    if (sendingNow.current || refreshing) {
      return;
    }
    sendingNow.current = true;
    setSending(true);

    const { send, done, failed } = ACTIONS[action];
    const result = await send(post.id);
    // 독자 화면에 남은 예전 글을 비운다. 다 비운 뒤에 끝났다고 알린다.
    const cleared = result.ok && (await clearPostCache());

    sendingNow.current = false;
    setSending(false);

    if (result.ok) {
      if (cleared) {
        showToast("success", done);
      } else {
        showToast("failure", `${done}. ${CACHE_LEFT_MESSAGE}`);
      }
      refresh();
      return;
    }
    if (result.reason === "notFound" || result.reason === "failed") {
      // 다른 곳에서 지웠거나, 응답만 받지 못했고 글은 바뀌었을 수 있다. 그때도 독자 화면에 예전 글이 남지 않게 비운다.
      void clearPostCache();
    }
    switch (result.reason) {
      case "missingForPublish":
        showToast("failure", missingFieldsMessage(result.missing));
        break;
      case "loggedOut":
        showToast("failure", "로그인이 풀렸어요. 다시 로그인해 주세요.");
        break;
      case "notFound":
        showToast("failure", "글을 찾지 못했어요. 이미 삭제된 글일 수 있어요.");
        // 다른 곳에서 지운 글이 표에 남아 있다. 목록을 다시 받아 맞춘다.
        refresh();
        break;
      default:
        showToast("failure", failed);
    }
  }

  /** 게시는 바로 한다. 게시 취소와 삭제는 확인 창을 먼저 띄운다. */
  function request(action: Action, post: AdminPostSummary) {
    if (locked) {
      return;
    }
    if (action === "publish") {
      void run(action, post);
    } else {
      setConfirming({ action, post });
    }
  }

  // 글이 하나도 없으면 필터와 표 대신 빈 상태만 보여 준다.
  if (posts.length === 0) {
    return (
      <>
        <PostsPageTitle newPost={false} />
        <PostsEmpty />
      </>
    );
  }

  // 글 수는 받은 목록에서 센다. 목록은 나누지 않고 한 번에 온다.
  const counts: Record<Filter, number> = {
    ALL: posts.length,
    DRAFT: posts.filter((post) => post.status === "DRAFT").length,
    PUBLISHED: posts.filter((post) => post.status === "PUBLISHED").length,
  };
  // 순서는 받은 그대로 둔다.
  const shown =
    filter === "ALL" ? posts : posts.filter((post) => post.status === filter);

  return (
    <>
      <PostsPageTitle />

      <div role="group" aria-label="상태로 거르기" className="flex flex-wrap gap-2">
        {FILTERS.map(({ value, label }) => {
          const selected = filter === value;
          return (
            <button
              key={value}
              type="button"
              aria-pressed={selected}
              onClick={() => setFilter(value)}
              // 고른 필터는 색만이 아니라 체크 표시와 굵은 글자로도 구분한다.
              className={`flex min-h-11 items-center gap-1 rounded-pill px-4 text-small ${
                selected
                  ? "bg-bean-deep font-bold text-on-bean-deep"
                  : "bg-bean-soft"
              }`}
            >
              {selected && <CheckIcon />}
              {label} {counts[value]}
            </button>
          );
        })}
      </div>

      {shown.length === 0 && filter !== "ALL" ? (
        <div className="rounded-md border border-line bg-surface p-6">
          <div className="flex flex-col items-center gap-2 py-10 text-center">
            <p className="text-h3">{FILTER_EMPTY_MESSAGE[filter]}</p>
            <div className="mt-2">
              <button
                type="button"
                onClick={() => setFilter("ALL")}
                className={SECONDARY_BUTTON}
              >
                전체 보기
              </button>
            </div>
          </div>
        </div>
      ) : (
        <>
          {/* 넓은 화면: 표. 화면보다 넓으면 카드 안에서 가로로 넘긴다. */}
          <div className="hidden overflow-x-auto rounded-md border border-line bg-surface md:block">
            <table className="w-full border-collapse">
              <caption className="sr-only">글 목록</caption>
              <thead className="bg-surface-sunken">
                <tr>
                  <th scope="col" className={TH}>
                    제목
                  </th>
                  <th scope="col" className={TH}>
                    상태
                  </th>
                  <th scope="col" className={TH}>
                    태그
                  </th>
                  <th scope="col" className={TH}>
                    마지막 수정
                  </th>
                  <th scope="col" className={TH}>
                    발행일
                  </th>
                  <th scope="col" className={TH}>
                    동작
                  </th>
                </tr>
              </thead>
              <tbody>
                {shown.map((post) => (
                  <tr key={post.id} className="border-t border-line">
                    <th
                      scope="row"
                      className="min-w-70 px-4 py-2 text-left text-body font-semibold"
                    >
                      {/* 글마다 에디터를 미리 받아 두지 않는다(prefetch). 글 수만큼 서버를 부르게 된다. */}
                      <Link
                        href={editPostPath(post.id)}
                        prefetch={false}
                        className="flex min-h-11 items-center hover:underline"
                      >
                        {post.title}
                      </Link>
                    </th>
                    <td className={TD}>
                      <StatusBadge status={post.status} />
                    </td>
                    <td className={TD}>
                      <ul className="flex flex-wrap gap-1">
                        {post.tags.map((tag) => (
                          <li
                            key={tag}
                            className="rounded-pill bg-bean-soft px-2 py-1 whitespace-nowrap"
                          >
                            {tag}
                          </li>
                        ))}
                      </ul>
                    </td>
                    <td className={`${TD} whitespace-nowrap`}>
                      <time dateTime={post.updatedAt}>
                        {formatDateTime(post.updatedAt)}
                      </time>
                    </td>
                    <td className={`${TD} whitespace-nowrap`}>
                      {/* 게시를 취소한 글에도 처음 게시한 날이 남아 있다. 받은 값을 그대로 보여 준다. */}
                      {post.publishedAt === null ? (
                        <span className="text-ink-muted">아직 없어요</span>
                      ) : (
                        <time dateTime={post.publishedAt}>
                          {formatDate(post.publishedAt)}
                        </time>
                      )}
                    </td>
                    <td className={TD}>
                      <div className="flex gap-4 whitespace-nowrap">
                        <Link
                          href={editPostPath(post.id)}
                          prefetch={false}
                          className={`${ROW_ACTION} text-link`}
                        >
                          수정
                        </Link>
                        {/* 처리 중에도 포커스를 잃지 않도록 disabled 대신 aria-disabled를 쓴다. */}
                        <button
                          type="button"
                          aria-disabled={locked}
                          onClick={() =>
                            request(
                              post.status === "PUBLISHED"
                                ? "unpublish"
                                : "publish",
                              post,
                            )
                          }
                          className={`${ROW_ACTION} text-link`}
                        >
                          {post.status === "PUBLISHED" ? "게시 취소" : "게시"}
                        </button>
                        <button
                          type="button"
                          aria-disabled={locked}
                          onClick={() => request("delete", post)}
                          className={`${ROW_ACTION} text-danger`}
                        >
                          삭제
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/*
           * 좁은 화면: 표 대신 제목, 상태, 수정 시각만 보이는 카드 목록.
           * 동작(수정, 게시 또는 게시 취소, 삭제)은 글마다 있는 "동작 더 보기" 메뉴에 모은다.
           */}
          <ul className="flex flex-col gap-2 md:hidden">
            {shown.map((post) => (
              <li
                key={post.id}
                className="flex items-start gap-2 rounded-md border border-line bg-surface py-4 pr-2 pl-4"
              >
                <div className="flex min-w-0 grow flex-col gap-2">
                  <Link
                    href={editPostPath(post.id)}
                    prefetch={false}
                    className="flex min-h-11 items-center font-semibold hover:underline"
                  >
                    {post.title}
                  </Link>
                  <div className="flex flex-wrap items-center gap-2 text-small text-ink-muted">
                    <StatusBadge status={post.status} />
                    <span>
                      수정{" "}
                      <time dateTime={post.updatedAt}>
                        {formatDateTime(post.updatedAt)}
                      </time>
                    </span>
                  </div>
                </div>
                <PostActionsMenu
                  title={post.title}
                  editHref={editPostPath(post.id)}
                  published={post.status === "PUBLISHED"}
                  locked={locked}
                  onTogglePublish={() =>
                    request(
                      post.status === "PUBLISHED" ? "unpublish" : "publish",
                      post,
                    )
                  }
                  onDelete={() => request("delete", post)}
                />
              </li>
            ))}
          </ul>
        </>
      )}

      {confirming?.action === "delete" && (
        <ConfirmDialog
          title="이 글을 삭제할까요?"
          cancelLabel="취소"
          confirmLabel="삭제"
          danger
          onCancel={() => setConfirming(null)}
          onConfirm={() => {
            setConfirming(null);
            void run("delete", confirming.post);
          }}
        >
          「{confirming.post.title}」 글을 삭제해요. 삭제한 글은 되돌릴 수
          없어요.
        </ConfirmDialog>
      )}
      {confirming?.action === "unpublish" && (
        <ConfirmDialog
          title="게시를 취소할까요?"
          cancelLabel="그대로 두기"
          confirmLabel="게시 취소"
          onCancel={() => setConfirming(null)}
          onConfirm={() => {
            setConfirming(null);
            void run("unpublish", confirming.post);
          }}
        >
          글이 초안으로 돌아가고 독자에게 보이지 않아요. 글 주소로 들어온
          사람은 글을 찾지 못해요.
        </ConfirmDialog>
      )}
    </>
  );
}
