"use client";

import { useRouter } from "next/navigation";
import {
  useCallback,
  useEffect,
  useId,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { ActionBar, type SaveState } from "@/components/admin/editor/action-bar";
import { BodyEditor, type BodyTab } from "@/components/admin/editor/body-editor";
import {
  draftOf,
  mergeSaved,
  sameDraft,
  toInput,
  type Draft,
} from "@/components/admin/editor/draft";
import {
  EditorDialog,
  type AfterSave,
  type Question,
} from "@/components/admin/editor/editor-dialog";
import { TagInput } from "@/components/admin/editor/tag-input";
import { useImageUpload } from "@/components/admin/editor/use-image-upload";
import {
  useAskBeforeLeave,
  type AskBeforeLeave,
} from "@/components/admin/leave-guard";
import {
  FieldError,
  FieldHint,
  INPUT_BOX_CLASS,
  LABEL_CLASS,
} from "@/components/form-field";
import { useToast } from "@/components/toast";
import {
  createPost,
  fetchLatestPost,
  publishPost,
  unpublishPost,
  updatePost,
  type AdminPost,
  type PostField,
  type PublishField,
  type SavePostResult,
  type Tag,
} from "@/lib/api";
import { formatDateTime, formatRecentTime } from "@/lib/date";
import { CACHE_LEFT_MESSAGE, clearPostCache } from "@/lib/post-cache";
import type { RenderPreview } from "@/lib/render-preview";
import { editPostPath, POSTS_PATH } from "@/lib/routes";
import { SITE_URL } from "@/lib/site";
import { slugProblem, suggestSlug } from "@/lib/slug";

/** 입력란 아래에 보일 오류. 고칠 것이 있는 칸만 들어 있다. */
type Errors = Partial<Record<PostField, string>>;

/** 오류가 여럿일 때 먼저 포커스를 줄 순서. 화면에 놓인 순서와 같다. */
const FIELD_ORDER: PostField[] = ["title", "slug", "tags", "summary", "content"];

/** 게시하려면 있어야 하는 칸이 비었을 때의 문구. 게시된 글을 고쳐 저장할 때도 비울 수 없다. */
const MISSING_MESSAGE: Record<PublishField, string> = {
  title: "제목을 입력해 주세요.",
  slug: "게시하는 글에는 슬러그가 있어야 해요.",
  summary: "게시하는 글에는 요약이 있어야 해요.",
  content: "게시하는 글에는 본문이 있어야 해요.",
};

/** 백엔드가 입력 규칙에 맞지 않는다고 알려 준 칸의 문구. 어느 규칙인지는 알려 주지 않아서 규칙을 모두 적는다. */
const INVALID_MESSAGE: Record<PostField, string> = {
  title: "제목은 200자까지 쓸 수 있고, 줄바꿈과 탭은 쓸 수 없어요.",
  slug: "영문 소문자, 숫자, 하이픈만 200자까지 쓸 수 있어요.",
  tags: "태그 이름은 50자까지 쓸 수 있고, 쉼표는 쓸 수 없어요.",
  summary: "요약은 500자까지 쓸 수 있어요.",
  content: "본문에 쓸 수 없는 글자가 들어 있어요.",
};

const NOT_FOUND_MESSAGE = "글을 찾지 못했어요. 이미 삭제된 글일 수 있어요.";
const LOGGED_OUT_MESSAGE =
  "로그인이 풀렸어요. 새 탭에서 로그인한 뒤 다시 시도해 주세요.";

const UPLOADING_MESSAGE =
  "이미지를 올리고 있어요. 다 올라간 뒤에 다시 시도해 주세요.";

/** 처리 중인 일. 한 번에 하나만 한다. */
type Task = "saving" | "publishing" | "unpublishing" | "reloading";

type PostEditorProps = {
  /** 고칠 글. 새 글이면 null이다. */
  post: AdminPost | null;
  /** 추천할 태그. 지금까지 쓴 태그 전체다. */
  knownTags: Tag[];
  /** 고칠 글의 본문을 서버에서 미리 바꿔 둔 것. */
  initialPreview: ReactNode;
  /** 미리보기를 만드는 서버 함수. 화면(page.tsx)에서 가져와 넘긴다. 까닭은 RenderPreview에 적혀 있다. */
  renderPreview: RenderPreview;
};

/**
 * 글을 쓰고 고치는 화면.
 *
 * Next.js는 화면을 떠나도 최근 세 화면의 입력을 기억해 둔다. 링크를 눌러 새로 들어왔을 때 예전 입력이 남아 있으면
 * 새 글이 비어 있지 않거나 예전 버전의 글이 보인다. bfcacheId는 새로 들어올 때마다 달라지고 뒤로 가기로 돌아올 때는
 * 같아서, key로 쓰면 새로 들어올 때만 처음부터 시작한다.
 */
export function PostEditor(props: PostEditorProps) {
  const { bfcacheId } = useRouter();
  return <EditorForm key={bfcacheId} {...props} />;
}

function EditorForm({
  post,
  knownTags,
  initialPreview,
  renderPreview,
}: PostEditorProps) {
  const router = useRouter();
  const showToast = useToast();
  const formId = useId();
  const fieldId = (field: PostField) => `${formId}-${field}`;
  /** 입력란 아래의 도움말이나 오류 문구의 id. */
  const helpId = (field: PostField) => `${formId}-${field}-help`;

  /** 마지막으로 저장된 글. 아직 저장한 적이 없으면 null이다. */
  const [saved, setSaved] = useState(post);
  const [draft, setDraft] = useState(() => draftOf(post));
  /** 저장한 시각. 화면을 연 뒤에 저장하면 짧은 모양으로 바뀐다. */
  const [savedAt, setSavedAt] = useState(() =>
    post === null ? "" : formatDateTime(post.updatedAt),
  );
  /** 슬러그를 직접 고쳤는지. 고쳤으면 제목이 바뀌어도 슬러그를 건드리지 않는다. */
  const [slugEdited, setSlugEdited] = useState(false);
  const [errors, setErrors] = useState<Errors>({});
  const [saveFailed, setSaveFailed] = useState(false);
  /** 열려 있는 확인 창. */
  const [question, setQuestion] = useState<Question | null>(null);
  const [bodyTab, setBodyTab] = useState<BodyTab>("input");
  const [task, setTask] = useState<Task | null>(null);
  /** 처리 중인지. 상태(task)는 화면이 다시 그려진 뒤에야 바뀌어서, 바로 바뀌는 값으로 한 번 더 막는다. */
  const working = useRef(false);
  /** 포커스를 옮길 칸. 같은 칸으로 또 옮길 수 있게 매번 새로 만든다. */
  const [focusRequest, setFocusRequest] = useState<{ id: string } | null>(null);

  const dirty = !sameDraft(draft, draftOf(saved));
  const status = saved?.status ?? "DRAFT";
  /** 저장된 슬러그가 없고 직접 고치지 않았을 때만 제목에서 제안한다. */
  const suggesting = !slugEdited && (saved?.slug ?? null) === null;
  /** 새 글을 처음 저장하면 다른 화면으로 옮겨 가고, 다시 불러오면 내용이 바뀐다. 그 사이 적은 것은 사라지므로 입력을 잠근다. */
  const readOnly = task === "reloading" || (saved === null && task !== null);

  // 오류가 난 칸으로 포커스를 옮긴다. 화면 낭독기는 그 칸의 오류 문구를 함께 읽는다.
  useEffect(() => {
    if (focusRequest !== null) {
      document.getElementById(focusRequest.id)?.focus();
    }
  }, [focusRequest]);

  const images = useImageUpload({
    value: draft.content,
    locked: readOnly,
    onChange: (content) => change({ content }),
  });

  const askBeforeLeave = useCallback<AskBeforeLeave>((proceed) => {
    // 저장하는 중이면 곧 끝난다. 끝나기 전에는 나가지 않는다.
    if (!working.current) {
      setQuestion({ kind: "leave", proceed });
    }
  }, []);
  // 올리는 중인 이미지도 아직 저장하지 않은 내용이다.
  useAskBeforeLeave(dirty || images.uploading, askBeforeLeave);

  /** 입력을 바꾼다. 바꾼 칸의 오류와 "저장하지 못했어요"는 지운다. */
  function change(patch: Partial<Draft>) {
    setDraft((current) => ({ ...current, ...patch }));
    setSaveFailed(false);
    setErrors((current) => {
      const rest = { ...current };
      for (const field of Object.keys(patch) as PostField[]) {
        delete rest[field];
      }
      return rest;
    });
  }

  /** 입력란 아래에 오류를 보여 주고, 고칠 첫 칸으로 포커스를 옮긴다. */
  function showErrors(found: Errors) {
    setErrors(found);
    const first = FIELD_ORDER.find((field) => found[field] !== undefined);
    if (first === undefined) {
      return;
    }
    if (first === "content") {
      // 좁은 화면에서 미리보기를 보고 있으면 입력란이 가려져 있다.
      setBodyTab("input");
    }
    setFocusRequest({ id: fieldId(first) });
  }

  function start(next: Task) {
    working.current = true;
    setTask(next);
  }

  function finish() {
    working.current = false;
    setTask(null);
  }

  /** 화면을 저장된 글로 되돌린다. 저장하지 않은 내용은 사라진다. */
  function resetTo(target: AdminPost | null) {
    setSaved(target);
    setDraft(draftOf(target));
    setSlugEdited(false);
    setErrors({});
    setSaveFailed(false);
  }

  /** 글이 지워졌거나 로그인이 끝나서 실패했으면 그 까닭을, 그 밖에는 message를 알린다. */
  function showFailure(reason: string, message: string) {
    if (reason === "notFound") {
      showToast("failure", NOT_FOUND_MESSAGE);
    } else if (reason === "loggedOut") {
      showToast("failure", LOGGED_OUT_MESSAGE);
    } else {
      showToast("failure", message);
    }
  }

  /** 끝났다고 알린다. 독자 화면의 캐시를 비우지 못했으면 그것도 함께 알린다. */
  function showDone(message: string, cleared: boolean) {
    if (cleared) {
      showToast("success", message);
    } else {
      showToast("failure", `${message}. ${CACHE_LEFT_MESSAGE}`);
    }
  }

  /**
   * 저장하기 전에 입력을 확인하고, 게시된 글의 주소가 바뀌면 묻는다. 물을 것이 없으면 바로 저장한다.
   * - base: 지금 저장돼 있다고 아는 글. 다른 곳에서 바뀐 것을 알았으면 그 글이다.
   * - overwrite: 다른 곳에서 바뀌었어도 덮어쓸지.
   */
  function requestSave(after: AfterSave, base = saved, overwrite = false) {
    if (working.current) {
      return;
    }
    if (images.isUploading()) {
      // 저장 버튼은 잠겨 있다. 나가기 전에 묻는 창에서 저장을 골랐을 때 여기로 온다.
      showToast("failure", UPLOADING_MESSAGE);
      return;
    }
    const published = base?.status === "PUBLISHED";
    const found = findProblems(draft, published || after.kind === "publish");
    if (Object.keys(found).length > 0) {
      showErrors(found);
      return;
    }
    const slug = draft.slug.trim();
    if (published && base.slug !== null && slug !== base.slug) {
      setQuestion({ kind: "slug", from: base.slug, to: slug, after, overwrite });
      return;
    }
    void save(after, published, overwrite);
  }

  async function save(
    after: AfterSave,
    wasPublished: boolean,
    overwrite: boolean,
  ) {
    start("saving");
    setErrors({});
    setSaveFailed(false);

    const result =
      saved === null
        ? await createPost(toInput(draft))
        : await updatePost(
            saved.id,
            toInput(draft),
            overwrite ? "overwrite" : saved.version,
          );
    if (!result.ok) {
      setSaveFailed(true);
      await handleSaveFailure(result, after, wasPublished);
      finish();
      return;
    }

    let current = result.post;
    setSaved(current);
    setDraft((latest) => mergeSaved(latest, draft, result.post));
    setSavedAt(formatRecentTime(current.updatedAt));

    let publishFailed = false;
    if (after.kind === "publish") {
      setTask("publishing");
      const published = await publishPost(current.id);
      if (published.ok) {
        current = afterStatusChange(current, published.post);
        setSaved(current);
      } else {
        publishFailed = true;
      }
    }

    // 독자에게 보이던 글이거나 이제 보이는 글이면 독자 화면에 남은 예전 내용을 비운다. 다 비운 뒤에 끝났다고 알린다.
    // 게시에 실패했어도 응답만 받지 못했고 게시는 됐을 수 있어서 비운다.
    const readersSee =
      wasPublished || current.status === "PUBLISHED" || publishFailed;
    const cleared = !readersSee || (await clearPostCache());
    if (publishFailed) {
      showToast("failure", "저장했지만 게시하지 못했어요. 다시 시도해 주세요.");
    } else {
      showDone(after.kind === "publish" ? "게시했어요" : "저장했어요", cleared);
    }

    if (saved === null && after.kind !== "leave") {
      // 새 글이었으면 그 글의 주소로 옮긴다. 화면이 바뀔 때까지 처리 중 그대로 둔다.
      router.replace(editPostPath(current.id));
      return;
    }
    finish();
    if (after.kind === "leave") {
      after.proceed();
    }
  }

  async function handleSaveFailure(
    failure: Extract<SavePostResult, { ok: false }>,
    after: AfterSave,
    wasPublished: boolean,
  ) {
    switch (failure.reason) {
      case "conflict":
        await askAboutConflict(after);
        return;
      case "invalid":
        showErrors({ [failure.field]: INVALID_MESSAGE[failure.field] });
        return;
      case "slugDuplicated":
        showErrors({
          slug: "다른 글이 쓰고 있는 슬러그예요. 다르게 적어 주세요.",
        });
        return;
      case "missingForPublish":
        showErrors(missingErrors(failure.missing));
        return;
      default:
        if (wasPublished) {
          // 응답만 받지 못했고 글은 바뀌었거나, 다른 곳에서 지웠을 수 있다. 그때도 독자 화면에 예전 글이 남지 않게 비운다.
          void clearPostCache();
        }
        showFailure(
          failure.reason,
          "저장하지 못했어요. 다시 시도해 주세요.",
        );
    }
  }

  /** 다른 곳에서 글이 바뀌었을 때. 언제 바뀌었는지 알려고 지금 저장된 글을 읽은 뒤에 묻는다. */
  async function askAboutConflict(after: AfterSave) {
    if (saved === null) {
      return;
    }
    const latest = await fetchLatestPost(saved.id);
    if (!latest.ok && latest.reason === "notFound") {
      showToast("failure", NOT_FOUND_MESSAGE);
      return;
    }
    setQuestion({
      kind: "conflict",
      latest: latest.ok ? latest.post : null,
      changedAt: latest.ok ? formatRecentTime(latest.post.updatedAt) : null,
      after,
    });
  }

  /** 지금 저장된 글을 다시 읽어 화면을 맞춘다. 묻는 동안 또 바뀌었을 수 있어서, 물을 때 읽은 것을 쓰지 않는다. */
  async function reload() {
    if (working.current || saved === null) {
      return;
    }
    start("reloading");
    const latest = await fetchLatestPost(saved.id);
    finish();
    if (latest.ok) {
      resetTo(latest.post);
      setSavedAt(formatRecentTime(latest.post.updatedAt));
      showToast("success", "다시 불러왔어요");
    } else {
      showFailure(
        latest.reason,
        "다시 불러오지 못했어요. 다시 시도해 주세요.",
      );
    }
  }

  /** 게시를 취소한다. 저장하지 않은 내용은 화면에 그대로 남는다. */
  async function unpublish() {
    if (working.current || saved === null) {
      return;
    }
    start("unpublishing");
    const result = await unpublishPost(saved.id);
    // 실패했어도 응답만 받지 못했고 게시는 취소됐을 수 있어서 비운다.
    const cleared = await clearPostCache();
    finish();
    if (result.ok) {
      setSaved(afterStatusChange(saved, result.post));
      showDone("게시를 취소했어요", cleared);
    } else {
      showFailure(
        result.reason,
        "게시를 취소하지 못했어요. 다시 시도해 주세요.",
      );
    }
  }

  function togglePublish() {
    if (working.current || images.isUploading()) {
      return;
    }
    if (status === "PUBLISHED") {
      setQuestion({ kind: "unpublish" });
      return;
    }
    /*
     * 바뀐 것이 없어도 저장부터 한다. 게시는 화면의 내용이 아니라 저장된 내용을 공개하고, 버전을 확인하지 않는다.
     * 저장을 거치면 다른 곳에서 바뀐 글을 보지 못한 채 공개하는 일을 막을 수 있다.
     */
    requestSave({ kind: "publish" });
  }

  let saveState: SaveState;
  if (task === "saving") {
    saveState = "saving";
  } else if (saveFailed) {
    saveState = "failed";
  } else if (dirty) {
    saveState = "dirty";
  } else {
    saveState = saved === null ? "none" : "saved";
  }

  return (
    <>
      <ActionBar
        saveState={saveState}
        savedAt={savedAt}
        status={status}
        // 이미지를 올리는 동안 저장하면 그 이미지가 빠진 글이 저장된다.
        locked={task !== null || images.uploading}
        statusTask={
          task === "publishing"
            ? "게시하고 있어요"
            : task === "unpublishing"
              ? "게시를 취소하고 있어요"
              : undefined
        }
        onTogglePublish={togglePublish}
        onSave={() => {
          if (!images.isUploading()) {
            requestSave({ kind: "stay" });
          }
        }}
      />

      <main className="mx-auto flex w-full max-w-admin flex-1 flex-col gap-6 px-4 pt-6 pb-16">
        {/* 시안에는 화면 제목이 없다. 화면 낭독기로 어떤 화면인지 알 수 있게 글자만 둔다. */}
        <h1 className="sr-only">{post === null ? "새 글" : "글 수정"}</h1>

        <div className="flex flex-col gap-1">
          <label htmlFor={fieldId("title")} className={LABEL_CLASS}>
            제목
          </label>
          <input
            id={fieldId("title")}
            type="text"
            autoComplete="off"
            readOnly={readOnly}
            value={draft.title}
            aria-invalid={errors.title !== undefined}
            aria-describedby={
              errors.title === undefined ? undefined : helpId("title")
            }
            onChange={(event) => {
              const title = event.target.value;
              change(
                suggesting ? { title, slug: suggestSlug(title) } : { title },
              );
            }}
            className={`${INPUT_BOX_CLASS} px-4 text-h3`}
          />
          {errors.title !== undefined && (
            <FieldError id={helpId("title")} message={errors.title} />
          )}
        </div>

        <div className="grid items-start gap-6 lg:grid-cols-2">
          <div className="flex min-w-0 flex-col gap-1">
            <label htmlFor={fieldId("slug")} className={LABEL_CLASS}>
              슬러그 (글 주소)
            </label>
            {/* 앞에 붙는 주소와 입력란을 한 상자로 보이게 한다. 그래서 포커스 표시도 입력란이 아니라 상자에 그린다.
                입력란의 것은 !로 지운다. globals.css의 포커스 규칙이 Tailwind 클래스보다 우선해서 !가 없으면 남는다. */}
            <div
              className={`flex min-h-11 items-stretch overflow-hidden rounded-md bg-surface outline-offset-2 outline-link has-focus-visible:outline-2 ${
                errors.slug === undefined
                  ? "border border-line-strong"
                  : "border-2 border-danger"
              }`}
            >
              <span className="flex items-center bg-surface-sunken pr-2 pl-4 text-small whitespace-nowrap text-ink-muted">
                {SITE_URL.replace(/^https?:\/\//, "")}
                {POSTS_PATH}/
              </span>
              <input
                id={fieldId("slug")}
                type="text"
                autoComplete="off"
                autoCapitalize="none"
                spellCheck={false}
                readOnly={readOnly}
                value={draft.slug}
                aria-invalid={errors.slug !== undefined}
                aria-describedby={helpId("slug")}
                onChange={(event) => {
                  const slug = event.target.value;
                  change({ slug });
                  // 다 지우면 다시 제목에서 제안한다.
                  setSlugEdited(slug !== "");
                }}
                className="min-w-0 flex-1 pr-4 pl-2 font-mono text-code focus-visible:outline-none!"
              />
            </div>
            {errors.slug !== undefined ? (
              <FieldError id={helpId("slug")} message={errors.slug} />
            ) : (
              <FieldHint id={helpId("slug")}>
                {slugHint(draft, suggesting)}
              </FieldHint>
            )}
          </div>

          <TagInput
            id={fieldId("tags")}
            tags={draft.tags}
            knownTags={knownTags}
            disabled={readOnly}
            error={errors.tags}
            onChange={(tags) => change({ tags })}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor={fieldId("summary")} className={LABEL_CLASS}>
            요약
          </label>
          <textarea
            id={fieldId("summary")}
            rows={2}
            readOnly={readOnly}
            value={draft.summary}
            aria-invalid={errors.summary !== undefined}
            aria-describedby={helpId("summary")}
            onChange={(event) => change({ summary: event.target.value })}
            className={`${INPUT_BOX_CLASS} resize-y px-4 py-2 text-body`}
          />
          {errors.summary !== undefined ? (
            <FieldError id={helpId("summary")} message={errors.summary} />
          ) : (
            <FieldHint id={helpId("summary")}>글 목록의 카드에 보여요.</FieldHint>
          )}
        </div>

        <BodyEditor
          id={fieldId("content")}
          value={draft.content}
          initialPreview={initialPreview}
          renderPreview={renderPreview}
          tab={bodyTab}
          readOnly={readOnly}
          error={errors.content}
          images={images}
          onChange={(content) => change({ content })}
          onTabChange={setBodyTab}
        />
      </main>

      {question !== null && (
        <EditorDialog
          question={question}
          onClose={() => setQuestion(null)}
          onLeave={(proceed) => {
            // 뒤로 가기로 돌아왔을 때 버린 내용이 남아 있지 않게 한다.
            resetTo(saved);
            proceed();
          }}
          onSaveAndLeave={(proceed) => requestSave({ kind: "leave", proceed })}
          onUnpublish={() => void unpublish()}
          // 주소만 되돌리고 저장은 하지 않는다. 다른 칸에 고친 것은 그대로 남는다.
          onKeepSlug={(slug) => change({ slug })}
          onChangeSlug={(after, overwrite) => void save(after, true, overwrite)}
          onReload={() => void reload()}
          onOverwrite={(after, latest) =>
            requestSave(after, latest ?? saved, true)
          }
        />
      )}
    </>
  );
}

/** 저장하기 전에 고칠 것을 찾는다. 길이 같은 나머지 규칙은 백엔드가 확인한다. */
function findProblems(draft: Draft, needsAllFields: boolean): Errors {
  const required: PublishField[] = needsAllFields
    ? ["title", "slug", "summary", "content"]
    : ["title"];
  const found = missingErrors(
    required.filter((field) => draft[field].trim() === ""),
  );
  const problem = slugProblem(draft.slug.trim());
  return problem === undefined ? found : { ...found, slug: problem };
}

function missingErrors(missing: PublishField[]): Errors {
  return Object.fromEntries(
    missing.map((field) => [field, MISSING_MESSAGE[field]]),
  );
}

/** 슬러그 아래의 도움말. */
function slugHint(draft: Draft, suggesting: boolean): string {
  if (suggesting && draft.slug !== "") {
    return "제목에서 자동으로 제안했어요. 직접 고칠 수 있어요.";
  }
  if (suggesting && draft.title.trim() !== "" && suggestSlug(draft.title) === "") {
    return "제목에 영문이 없어서 제안하지 못했어요. 직접 적어 주세요.";
  }
  return "영문 소문자, 숫자, 하이픈만 쓸 수 있어요.";
}

/**
 * 게시하거나 게시를 취소한 뒤에 기억할 글.
 * 이 두 요청은 버전을 확인하지 않는다. 받은 글의 내용이 알던 것과 다르면 그 사이 다른 곳에서 고친 것이다.
 * 그때는 예전 버전을 그대로 들고 있어서, 다음에 저장할 때 다른 곳에서 바뀌었다고 알리게 한다.
 */
function afterStatusChange(known: AdminPost, received: AdminPost): AdminPost {
  return sameDraft(draftOf(known), draftOf(received))
    ? received
    : {
        ...known,
        status: received.status,
        publishedAt: received.publishedAt,
      };
}
