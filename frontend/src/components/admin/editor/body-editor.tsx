"use client";

import {
  Component,
  startTransition,
  useEffect,
  useId,
  useRef,
  useState,
  type ClipboardEvent,
  type DragEvent,
  type KeyboardEvent,
  type ReactNode,
} from "react";
import type { ImageUpload } from "@/components/admin/editor/use-image-upload";
import { FieldError, INPUT_BOX_CLASS } from "@/components/form-field";
import { AlertIcon, ImageIcon, SpinnerIcon } from "@/components/icons";
import { MarkdownBody } from "@/components/markdown/markdown-components";
import { IMAGE_TYPES } from "@/lib/api";
import type { PreviewResult, RenderPreview } from "@/lib/render-preview";

/** 좁은 화면에서 보고 있는 쪽. 넓은 화면에서는 둘 다 보인다. */
export type BodyTab = "input" | "preview";

const TABS: { value: BodyTab; label: string }[] = [
  { value: "input", label: "입력" },
  { value: "preview", label: "미리보기" },
];

/** 입력을 멈추고 이만큼 지나면 미리보기를 새로 만든다. */
const PREVIEW_DELAY_MS = 400;

/**
 * 본문의 미리보기. 변환은 서버에서 한다(renderPreview).
 * 한 번에 하나만 보낸다. 만드는 동안 본문이 더 바뀌었으면 끝난 뒤에 마지막 내용으로 한 번 더 만든다.
 * 실패하면 앞서 만든 미리보기를 그대로 두고 failed로 알린다. 본문을 고치거나 retry를 부르면 다시 만든다.
 */
function usePreview(
  source: string,
  initialBody: ReactNode,
  renderPreview: RenderPreview,
) {
  const [rendered, setRendered] = useState<{
    /** 이 내용까지 만들어 봤다. null이면 다시 만들어야 한다. */
    source: string | null;
    body: ReactNode;
    failed: boolean;
    /** 몇 번째로 만든 것인지. */
    version: number;
  }>({ source, body: initialBody, failed: false, version: 0 });
  const [rendering, setRendering] = useState(false);

  useEffect(() => {
    if (rendering || source === rendered.source) {
      return;
    }
    const timer = setTimeout(async () => {
      setRendering(true);
      let result: PreviewResult;
      try {
        result = await renderPreview(source);
      } catch {
        // 연결하지 못했거나, 새로 배포돼서 서버가 예전 화면의 요청을 알아보지 못한다.
        result = { ok: false };
      }
      // 받은 본문이 아직 다 도착하지 않았으면 다 올 때까지 앞서 만든 미리보기를 보여 준다.
      startTransition(() => {
        setRendered((current) =>
          result.ok
            ? {
                source,
                body: result.body,
                failed: false,
                version: current.version + 1,
              }
            : { ...current, source, failed: true },
        );
        setRendering(false);
      });
    }, PREVIEW_DELAY_MS);
    return () => clearTimeout(timer);
  }, [source, rendered.source, rendering, renderPreview]);

  return {
    body: rendered.body,
    failed: rendered.failed,
    version: rendered.version,
    /** 받은 본문을 그리다가 오류가 났을 때 부른다. */
    onBroken: () => setRendered((current) => ({ ...current, failed: true })),
    retry: () => setRendered((current) => ({ ...current, source: null })),
  };
}

/**
 * 미리보기를 그리다가 난 오류를 여기서 막는다.
 * 서버에서 본문을 만들다가 난 오류는 받은 본문을 그릴 때 나타난다. 막지 않으면 에디터 전체가 오류 화면으로 바뀌고
 * 저장하지 않은 내용이 사라진다. React에서 그리는 중의 오류를 막는 것은 클래스 컴포넌트로만 할 수 있다.
 */
class PreviewBoundary extends Component<
  { onError: () => void; children: ReactNode },
  { broken: boolean }
> {
  state = { broken: false };

  static getDerivedStateFromError() {
    return { broken: true };
  }

  componentDidCatch() {
    this.props.onError();
  }

  render() {
    return this.state.broken ? null : this.props.children;
  }
}

/*
 * 본문. 마크다운 입력과 미리보기.
 * 넓은 화면에서는 좌우로 나란히 두고, 좁은 화면에서는 탭으로 바꿔 본다.
 * 미리보기가 길면 입력란도 같은 높이로 늘어나서, 화면을 함께 내리며 견줄 수 있다.
 */
export function BodyEditor({
  id,
  value,
  initialPreview,
  renderPreview,
  tab,
  readOnly,
  error,
  images,
  onChange,
  onTabChange,
}: {
  /** 입력란의 id. 오류가 났을 때 부모가 이 id로 포커스를 옮긴다. */
  id: string;
  value: string;
  /** 화면을 열 때의 본문을 서버에서 미리 바꿔 둔 것. */
  initialPreview: ReactNode;
  renderPreview: RenderPreview;
  tab: BodyTab;
  readOnly: boolean;
  error: string | undefined;
  images: ImageUpload;
  onChange: (value: string) => void;
  onTabChange: (tab: BodyTab) => void;
}) {
  const {
    uploading,
    upload,
    textareaRef,
    buttonRef,
    onFocus,
    onCompositionStart,
    onCompositionEnd,
  } = images;
  const titleId = useId();
  const fileInputRef = useRef<HTMLInputElement>(null);
  const preview = usePreview(value, initialPreview, renderPreview);
  const errorId = `${id}-error`;
  const tabId = (name: BodyTab) => `${id}-tab-${name}`;
  const panelId = (name: BodyTab) => `${id}-panel-${name}`;
  /** 좁은 화면에서는 고른 쪽만, 넓은 화면에서는 둘 다 보인다. */
  const panelClass = (name: BodyTab) =>
    `min-w-0 flex-col gap-2 lg:flex ${tab === name ? "flex" : "hidden"}`;

  /** 탭이 둘뿐이라 어느 쪽 화살표든 다른 탭으로 간다. */
  function onTabKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") {
      return;
    }
    event.preventDefault();
    const next = tab === "input" ? "preview" : "input";
    onTabChange(next);
    document.getElementById(tabId(next))?.focus();
  }

  function onPaste(event: ClipboardEvent<HTMLTextAreaElement>) {
    const { files, types } = event.clipboardData;
    // 워드나 엑셀에서 복사한 글에는 그 글을 찍은 이미지가 딸려 온다. 그때는 글을 붙여 넣는다.
    const copiedText = types.includes("text/plain") && types.includes("text/html");
    if (files.length === 0 || copiedText) {
      return;
    }
    event.preventDefault();
    void upload([...files]);
  }

  /** 파일을 끌어 왔을 때만 받는다. 글을 끌어다 놓는 것은 브라우저에 맡긴다. */
  function onDragOver(event: DragEvent<HTMLElement>) {
    if (event.dataTransfer.types.includes("Files")) {
      event.preventDefault();
      event.dataTransfer.dropEffect = readOnly ? "none" : "copy";
    }
  }

  function onDrop(event: DragEvent<HTMLElement>) {
    if (event.dataTransfer.types.includes("Files")) {
      // 막지 않으면 브라우저가 에디터를 떠나 그 파일을 연다.
      event.preventDefault();
      void upload([...event.dataTransfer.files]);
    }
  }

  return (
    <section
      aria-labelledby={titleId}
      onDragOver={onDragOver}
      onDrop={onDrop}
      className="flex flex-wrap items-center gap-x-6 gap-y-4"
    >
      <h2 id={titleId} className="w-full text-h3 lg:w-auto lg:grow">
        본문
      </h2>

      <div
        role="tablist"
        aria-label="본문 보기 방식"
        onKeyDown={onTabKeyDown}
        className="flex w-full lg:hidden"
      >
        {TABS.map(({ value: name, label }) => {
          const selected = tab === name;
          return (
            <button
              key={name}
              id={tabId(name)}
              type="button"
              role="tab"
              aria-selected={selected}
              aria-controls={panelId(name)}
              tabIndex={selected ? 0 : -1}
              onClick={() => onTabChange(name)}
              // 고른 탭은 색만이 아니라 굵은 글자로도 구분한다.
              className={`flex min-h-11 flex-1 items-center justify-center border-b-2 px-4 text-small ${
                selected
                  ? "border-bean-deep font-bold text-link"
                  : "border-line"
              }`}
            >
              {label}
            </button>
          );
        })}
      </div>

      {/* 좁은 화면에서 미리보기를 보고 있으면 넣을 자리가 보이지 않아서 숨긴다. */}
      <div
        className={`flex-wrap items-center gap-x-4 gap-y-2 lg:flex ${
          tab === "input" ? "flex" : "hidden"
        }`}
      >
        {/* 올리는 중에도 포커스를 잃지 않도록 disabled 대신 aria-disabled를 쓴다. */}
        <button
          ref={buttonRef}
          type="button"
          aria-disabled={readOnly || uploading}
          onClick={() => {
            if (!readOnly && !uploading) {
              fileInputRef.current?.click();
            }
          }}
          className="flex min-h-11 items-center justify-center gap-2 rounded-pill border border-line-strong bg-surface px-6 text-small font-semibold aria-disabled:border-line aria-disabled:bg-surface-sunken aria-disabled:text-ink-muted"
        >
          {uploading ? (
            <>
              <SpinnerIcon />
              이미지를 올리고 있어요
            </>
          ) : (
            <>
              <ImageIcon />
              이미지 올리기
            </>
          )}
        </button>
        <span className="text-small text-ink-muted">
          끌어다 놓거나 붙여 넣어도 돼요.
        </span>
        <input
          ref={fileInputRef}
          type="file"
          accept={IMAGE_TYPES.join(",")}
          multiple
          hidden
          onChange={(event) => {
            const files = [...(event.target.files ?? [])];
            // 비워 두지 않으면 같은 파일을 다시 골랐을 때 아무 일도 일어나지 않는다.
            event.target.value = "";
            void upload(files);
          }}
        />
      </div>
      {/* 버튼의 문구가 바뀐 것은 화면 낭독기가 읽지 않아서 따로 알린다. */}
      <span role="status" className="sr-only">
        {uploading ? "이미지를 올리고 있어요" : ""}
      </span>

      <div className="grid w-full gap-6 lg:grid-cols-2">
        <div
          id={panelId("input")}
          role="tabpanel"
          aria-labelledby={tabId("input")}
          className={panelClass("input")}
        >
          <span
            aria-hidden="true"
            className="hidden text-small font-semibold text-ink-muted lg:block"
          >
            입력 (마크다운)
          </span>
          <textarea
            ref={textareaRef}
            id={id}
            aria-label="본문 입력 (마크다운)"
            aria-invalid={error !== undefined}
            aria-describedby={error === undefined ? undefined : errorId}
            readOnly={readOnly}
            // 코드와 영어 낱말이 많아서 맞춤법 밑줄을 끈다.
            spellCheck={false}
            value={value}
            onChange={(event) => onChange(event.target.value)}
            onPaste={onPaste}
            onFocus={onFocus}
            onCompositionStart={onCompositionStart}
            onCompositionEnd={onCompositionEnd}
            className={`${INPUT_BOX_CLASS} min-h-105 grow resize-y p-4 font-mono text-code lg:min-h-130`}
          />
          {error !== undefined && <FieldError id={errorId} message={error} />}
        </div>

        <div
          id={panelId("preview")}
          role="tabpanel"
          aria-labelledby={tabId("preview")}
          className={panelClass("preview")}
        >
          <span
            aria-hidden="true"
            className="hidden text-small font-semibold text-ink-muted lg:block"
          >
            미리보기
          </span>
          {preview.failed && (
            <div
              role="alert"
              className="flex flex-wrap items-center gap-x-4 text-small"
            >
              <span className="flex items-center gap-1 font-semibold">
                <AlertIcon />
                미리보기를 만들지 못했어요
              </span>
              <button
                type="button"
                onClick={preview.retry}
                className="min-h-11 text-link underline"
              >
                다시 시도
              </button>
            </div>
          )}
          {/* 첫 제목 위의 넓은 간격은 글 상세에서 위의 내용과 떼어 놓으려는 것이다. 상자 맨 위에서는 없앤다. */}
          <div className="grow rounded-md border border-line bg-bg p-6 [&>div>:first-child]:mt-0">
            {value.trim() === "" ? (
              <p className="text-ink-muted">본문을 쓰면 여기에 보여요.</p>
            ) : (
              // key가 바뀌면 앞의 오류를 잊고 새로 그린다.
              <PreviewBoundary key={preview.version} onError={preview.onBroken}>
                <MarkdownBody>{preview.body}</MarkdownBody>
              </PreviewBoundary>
            )}
          </div>
        </div>
      </div>
    </section>
  );
}
