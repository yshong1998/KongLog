---
title: "코드 블록을 쓰면 에디터가 통째로 사라진다: 서버 함수가 돌려준 화면 조각과 React Client Manifest"
date: 2026-12-16
stage: 3
type: 문제 해결
tags: [Next.js, 서버 함수, React Server Components, 오류 경계]
status: 메모
related: 이슈 #96, 풀 리퀘스트 #114, 커밋 ae87663, frontend/src/lib/render-preview.ts, frontend/src/components/admin/editor/body-editor.tsx, frontend/src/app/admin/posts/new/page.tsx
---

## 한 줄 요약

서버 함수가 브라우저 컴포넌트가 든 화면 조각을 돌려준다면, 그 함수를 화면의 서버 코드(`page.tsx`)에서 import해 넘긴다. 그리고 받은 조각을 그리는 자리에는 오류를 막는 칸을 씌운다.

## 상황

관리자 에디터의 미리보기를 만들고 있었다. 글 상세와 결과가 어긋나지 않도록, 본문을 서버 함수(브라우저에서 함수처럼 부르면 서버에서 실행되는 함수)로 보내고 글 상세와 같은 코드로 바꾼 화면 조각(ReactNode)을 돌려받게 했다.

```ts
// src/lib/render-preview.ts ("use server")
const { body } = await renderMarkdown(source);
return { ok: true, body };
```

코드 블록에는 "복사" 버튼(`CopyCodeButton`)이 있다. 누를 수 있어야 해서 브라우저 컴포넌트(`'use client'`)다.

## 겪은 것

새 글 화면에서 본문에 코드 블록을 쓰면, 잠시 뒤 에디터가 통째로 사라지고 오류 화면만 남았다. 쓰던 제목과 본문도 사라졌다.

```
잠시 문제가 생겼어요
내용을 불러오지 못했어요. 잠시 뒤에 다시 시도해 주세요.
```

서버 로그 원문:

```
⨯ Error: Could not find the module "[project]/src/components/markdown/copy-code-button.tsx#CopyCodeButton" in the React Client Manifest. This is probably a bug in the React Server Components bundler.
    at ignore-listed frames {
  digest: '4192005820'
}
```

- `npm run lint`, `npm run typecheck`, `npm run build`는 모두 통과했다. 배포용 빌드를 띄워 브라우저로 글을 써 보고서야 알았다.
- 코드 블록이 없는 본문은 잘 됐다. 처음에 짧은 본문(`## 제목`과 문단)으로 다시 해 봤을 때는 아무 문제가 없었다.

## 시도한 것

고친 뒤에 원인을 확실히 하려고, 고치기 전 모양으로 되돌려 배포용 빌드로 비교했다.

| 서버 함수를 import한 곳 | 오류를 막는 칸 | 화면 | 코드 블록이 든 본문 |
| --- | --- | --- | --- |
| 에디터(브라우저 코드) | 없음 | 새 글 | 에디터 전체가 오류 화면 |
| 에디터(브라우저 코드) | 있음 | 새 글 | 미리보기만 "미리보기를 만들지 못했어요". 쓰던 내용은 남음 |
| 에디터(브라우저 코드) | 있음 | 글 수정 | 정상 |
| 화면(`page.tsx`) | 있음 | 새 글 | 정상 |

같은 에디터, 같은 함수인데 글 수정 화면은 되고 새 글 화면만 안 됐다.

## 원인

두 가지가 겹쳤다.

**1. 새 글 화면의 목록에 복사 버튼이 없었다.**

React Client Manifest는 서버가 화면 조각을 보낼 때 "이 브라우저 컴포넌트는 어느 파일에 있다"를 찾아보는 목록이다. 오류는 이 목록에서 복사 버튼을 찾지 못했다는 뜻이다.

두 화면의 차이는 `page.tsx`가 `renderMarkdown`을 import하는지였다. 글 수정 화면은 처음 보여 줄 미리보기를 서버에서 만들려고 import한다. `renderMarkdown`이 복사 버튼을 쓰므로 목록에 들어간다. 새 글 화면은 본문이 비어 있어서 import할 일이 없었다. 서버 함수는 에디터(브라우저 코드)가 import했는데, 그 길로는 복사 버튼이 목록에 들어가지 않았다.

목록이 화면마다 이렇게 만들어진다는 것은 위 비교 결과로 짐작한 것이다. Next.js 코드나 문서에서 확인하지는 않았다. 오류 문구가 말하는 대로 Next.js의 버그일 수도 있다. Next.js 16.4.6에서 본 것이다.

**2. 함수 호출은 성공하고, 그릴 때 오류가 났다.**

서버 함수를 부르는 곳에는 `try/catch`가 있었다. 그런데 잡히지 않았다. 서버는 화면 조각을 만들면서 보내기 때문에 함수의 결과는 이미 `ok: true`로 도착했고, 그 안의 깨진 부분은 React가 그릴 때에야 오류가 됐다. 그리는 중의 오류는 가장 가까운 오류 경계(그리다 난 오류를 막는 컴포넌트)로 올라가는데, 그것이 사이트 전체의 `error.tsx`였다.

## 해결

**1. 서버 함수를 화면이 import해서 넘긴다.**

```tsx
// 고치기 전: body-editor.tsx ("use client")
import { renderPreview } from "@/lib/render-preview";
```

```tsx
// 고친 뒤: new/page.tsx (서버 컴포넌트)
import { renderPreview } from "@/lib/render-preview";

<PostEditor
  post={null}
  knownTags={tags.ok ? tags.data : []}
  initialPreview={null}
  renderPreview={renderPreview}
/>
```

**2. 미리보기 자리에 오류를 막는 칸을 씌운다.**

```tsx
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
```

```tsx
// key가 바뀌면 앞의 오류를 잊고 새로 그린다.
<PreviewBoundary key={preview.version} onError={preview.onBroken}>
  <MarkdownBody>{preview.body}</MarkdownBody>
</PreviewBoundary>
```

1번만으로 이 오류는 사라진다. 2번은 다른 까닭으로 미리보기가 깨져도 쓰던 글을 지키려는 것이다. 미리보기는 없어도 글을 쓸 수 있는데, 미리보기 때문에 글이 사라지면 안 된다.

## 배운 점

- 서버 함수가 화면 조각을 돌려줄 때는 `try/catch`만으로 부족하다. 부를 때의 오류와 그릴 때의 오류는 잡는 곳이 다르다.
- 저장하지 않은 입력이 있는 화면에서는, 없어도 되는 부분의 오류가 입력까지 올라오지 않게 막아 둔다.
- 빌드와 타입 검사는 이 문제를 알려 주지 않는다. 같은 부품을 쓰는 두 화면이라도 각각 띄워 봐야 한다.
- 확인할 본문에는 코드, 표, 링크를 모두 넣는다. 제목과 문단만으로는 지나쳤을 것이다.

## 글로 쓸 때 강조할 것

- 같은 에디터인데 한 화면만 안 되는 비교표. 원인을 좁힌 근거다.
- `try/catch`가 있는데도 잡히지 않은 까닭.
- 목록이 만들어지는 방식을 Next.js 문서나 코드에서 확인하고 적는다. 지금은 짐작이다.
