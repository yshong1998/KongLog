import {
  useCallback,
  useLayoutEffect,
  useRef,
  useState,
  type RefObject,
} from "react";
import { flushSync } from "react-dom";
import {
  imageMarkdown,
  shiftPosition,
} from "@/components/admin/editor/image-insert";
import { useToast } from "@/components/toast";
import {
  IMAGE_MAX_BYTES,
  IMAGE_TYPES,
  uploadImage,
  type ImageUploadFailure,
} from "@/lib/api";

const FAILURE_MESSAGE: Record<ImageUploadFailure, string> = {
  typeNotAllowed: "PNG, JPEG, WebP, GIF 이미지만 올릴 수 있어요.",
  tooLarge: "10MB 이하의 이미지만 올릴 수 있어요.",
  notConfigured:
    "지금은 이미지를 올릴 수 없어요. 서버 설정을 확인해 주세요.",
  loggedOut: "로그인이 풀렸어요. 새 탭에서 로그인한 뒤 다시 시도해 주세요.",
  failed: "이미지를 올리지 못했어요. 다시 시도해 주세요.",
};

/** 보내기 전에 알 수 있는 거절 이유. 큰 파일을 다 보낸 뒤에 거절당하지 않게 한다. */
function rejectionOf(file: File): ImageUploadFailure | undefined {
  // 브라우저가 종류를 모르면 빈 글자다. 그때는 백엔드가 내용을 보고 정한다.
  if (file.size === 0 || (file.type !== "" && !IMAGE_TYPES.includes(file.type))) {
    return "typeNotAllowed";
  }
  return file.size > IMAGE_MAX_BYTES ? "tooLarge" : undefined;
}

/** 올리는 중인 것. 파일을 한꺼번에 여러 개 골랐으면 그 묶음이 하나다. */
type Pending = {
  /** 이미지가 들어갈 본문의 위치. 올리는 동안 본문이 바뀌면 함께 옮긴다. */
  position: number;
  controller: AbortController;
};

export type ImageUpload = {
  /** 올리는 중인지. 화면에 보일 때 쓴다. */
  uploading: boolean;
  /** 지금 올리는 중인지. 화면이 다시 그려지기 전에도 맞는 값이다. 이벤트를 처리할 때 쓴다. */
  isUploading: () => boolean;
  /** 이미지를 올려 커서 위치에 넣는다. 올리는 중에 또 불러도 된다. */
  upload: (files: File[]) => Promise<void>;
  textareaRef: RefObject<HTMLTextAreaElement | null>;
  buttonRef: RefObject<HTMLButtonElement | null>;
  /** 본문 입력란에 달 이벤트. */
  onFocus: () => void;
  onCompositionStart: () => void;
  onCompositionEnd: () => void;
};

/**
 * 이미지를 올려 본문에 넣는다.
 *
 * 본문은 다 올라간 뒤에만 바뀐다. 이미지는 올리기 시작할 때의 커서 위치에 들어가고, 그 사이 쓴 글은 그대로 남는다.
 * 여러 개를 한꺼번에 주면 하나씩 차례로 올린다. 올릴 수 없는 것이 섞여 있으면 하나도 올리지 않는다.
 * 도중에 실패하면 거기서 멈추고, 그때까지 올린 것만 넣는다.
 */
export function useImageUpload({
  value,
  locked,
  onChange,
}: {
  /** 지금 본문. */
  value: string;
  /** 본문을 바꿀 수 없는 때인지. 그때는 올리지 않는다. */
  locked: boolean;
  onChange: (value: string) => void;
}): ImageUpload {
  const showToast = useToast();
  const [uploading, setUploading] = useState(false);
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);
  const pendings = useRef(new Set<Pending>());
  const latestValue = useRef(value);
  /** 본문에 커서를 둔 적이 있는지. 없으면 커서 위치가 뜻이 없어서 본문 끝에 넣는다. */
  const hasCursor = useRef(false);
  /** 한글처럼 글자를 조합하는 중인지. 이때 본문을 바꾸면 조합하던 글자가 깨진다. */
  const composing = useRef(false);
  const composedWaiters = useRef<(() => void)[]>([]);

  // 본문이 바뀔 때마다, 올리는 중인 이미지가 들어갈 위치를 함께 옮긴다.
  useLayoutEffect(() => {
    const before = latestValue.current;
    latestValue.current = value;
    if (before === value) {
      return;
    }
    const caret = textareaRef.current?.selectionStart ?? value.length;
    for (const pending of pendings.current) {
      pending.position = shiftPosition(pending.position, before, value, caret);
    }
  }, [value]);

  const releaseWaiters = useCallback(() => {
    for (const release of composedWaiters.current.splice(0)) {
      release();
    }
  }, []);

  // 화면을 떠나면 올리던 것을 멈춘다.
  useLayoutEffect(() => {
    const running = pendings.current;
    return () => {
      for (const pending of running) {
        pending.controller.abort();
      }
      composing.current = false;
      releaseWaiters();
    };
  }, [releaseWaiters]);

  async function untilComposed() {
    while (composing.current) {
      await new Promise<void>((resolve) => {
        composedWaiters.current.push(resolve);
      });
    }
  }

  function insert(pending: Pending, text: string) {
    const textarea = textareaRef.current;
    if (textarea === null) {
      return;
    }
    const at = pending.position;
    // 같은 자리에서 기다리는 다른 이미지는 이 이미지 뒤에 들어가게 한다.
    const following = [...pendings.current].filter(
      (other) => other !== pending && other.position === at,
    );
    const moved = (offset: number) =>
      offset >= at ? offset + text.length : offset;
    const selection: [number, number] = [
      moved(textarea.selectionStart),
      moved(textarea.selectionEnd),
    ];
    const { scrollTop } = textarea;

    // 다른 칸에 글을 쓰고 있으면 포커스를 빼앗지 않는다.
    const active = document.activeElement;
    if (active === document.body || active === buttonRef.current) {
      textarea.focus({ preventScroll: true });
    }
    flushSync(() => {
      /*
       * 값을 바로 바꾸면 브라우저가 실행 취소(Ctrl+Z) 기록을 지운다. 그래서 사람이 친 것처럼 넣는다.
       * execCommand는 더 발전하지 않는 기능이지만, 기록을 남기며 넣는 다른 방법이 없다.
       * 본문에 포커스가 없으면 쓸 수 없어서 값을 바꾼다.
       */
      if (document.activeElement === textarea) {
        textarea.setSelectionRange(at, at);
        if (document.execCommand("insertText", false, text)) {
          return;
        }
      }
      const current = latestValue.current;
      onChange(current.slice(0, at) + text + current.slice(at));
    });
    textarea.setSelectionRange(...selection);
    textarea.scrollTop = scrollTop;
    for (const other of following) {
      other.position = at + text.length;
    }
  }

  async function upload(files: File[]) {
    if (locked || files.length === 0) {
      return;
    }
    const rejection = files.map(rejectionOf).find((found) => found !== undefined);
    if (rejection !== undefined) {
      showToast("failure", FAILURE_MESSAGE[rejection]);
      return;
    }

    const pending: Pending = {
      position:
        hasCursor.current && textareaRef.current !== null
          ? textareaRef.current.selectionEnd
          : latestValue.current.length,
      controller: new AbortController(),
    };
    const { signal } = pending.controller;
    pendings.current.add(pending);
    setUploading(true);

    const images: string[] = [];
    let failure: ImageUploadFailure | undefined;
    for (const file of files) {
      const result = await uploadImage(file, signal);
      if (!result.ok) {
        failure = result.reason;
        break;
      }
      images.push(imageMarkdown(file.name, result.url));
    }
    if (images.length > 0) {
      await untilComposed();
      if (!signal.aborted) {
        insert(pending, images.join("\n\n"));
      }
    }

    pendings.current.delete(pending);
    setUploading(pendings.current.size > 0);
    if (failure !== undefined && !signal.aborted) {
      showToast("failure", FAILURE_MESSAGE[failure]);
    }
  }

  return {
    uploading,
    isUploading: () => pendings.current.size > 0,
    upload,
    textareaRef,
    buttonRef,
    onFocus: () => {
      hasCursor.current = true;
    },
    onCompositionStart: () => {
      composing.current = true;
    },
    onCompositionEnd: () => {
      composing.current = false;
      // 이어서 다음 글자를 조합하기 시작하면 계속 기다린다. 그것을 알 수 있게 한 박자 늦게 깨운다.
      setTimeout(releaseWaiters);
    },
  };
}
