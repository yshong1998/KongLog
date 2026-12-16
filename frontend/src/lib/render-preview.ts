"use server";

import type { ReactNode } from "react";
import { checkAdmin } from "@/lib/admin";
import { renderMarkdown } from "@/lib/markdown";

/** 미리보기를 만든 결과. */
export type PreviewResult = { ok: true; body: ReactNode } | { ok: false };

/**
 * 미리보기를 만드는 함수의 모양.
 *
 * 에디터는 renderPreview를 직접 import하지 않고 화면(page.tsx)에게서 이 모양으로 받는다.
 * Next.js는 화면의 서버 코드가 import한 것만 보고, 그 화면에 보낼 수 있는 브라우저 컴포넌트를 정한다.
 * 에디터(브라우저 코드)에서만 import하면 코드 블록의 복사 버튼이 여기에 들지 않아, 코드 블록이 있는 본문에서 오류가 난다.
 */
export type RenderPreview = (source: string) => Promise<PreviewResult>;

/**
 * 에디터의 미리보기를 만든다. 글 상세와 같은 변환(renderMarkdown)을 서버에서 하고, 바뀐 본문을 브라우저에 돌려준다.
 * 브라우저에서 바꾸지 않아서 변환 코드를 내려받지 않고, 글 상세와 결과가 어긋나지 않는다.
 *
 * 서버 함수("use server")는 주소를 알면 누구나 부를 수 있다. 그래서 부를 때마다 관리자인지 확인한다.
 * 한 번에 보낼 수 있는 크기는 1MB까지다(Next.js 기본값). 넘으면 부른 쪽에 오류가 난다.
 */
export async function renderPreview(source: string): Promise<PreviewResult> {
  const check = await checkAdmin();
  if (check.state !== "admin" || typeof source !== "string") {
    return { ok: false };
  }
  const { body } = await renderMarkdown(source);
  return { ok: true, body };
}
