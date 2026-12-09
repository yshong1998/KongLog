---
title: "공유용 이미지 파일 하나를 못 읽자 모든 화면이 500이었다: 파일을 불러오는 순간에 읽지 말고 쓸 때 읽기"
date: 2026-12-09
stage: 3
type: 문제 해결
tags: [Next.js, 공유용 이미지, opengraph-image, top-level await, Turbopack, standalone]
status: 메모
related: 이슈 #69, 풀 리퀘스트 #78(a547afb), 인프라의 #80과 #82, 이슈 #83, frontend/src/lib/og-image.tsx, docs/2026-12-09-frontend-image-runtime-files.md
---

## 한 줄 요약

`og-image.tsx`가 불러와지는 순간에(`await`를 함수 밖에 두고) `globals.css`와 글꼴을 읽고 있었는데, 화면들도 메타 태그를 만들려고 이 파일을 함께 불러와서 파일 하나가 없으면 화면 전체가 500이었다. 읽기를 이미지를 그리는 함수 안으로 옮기니 실패해도 공유용 이미지 주소만 500이 됐다.

## 상황

3단계의 검색 노출 작업(#69). 글 제목을 넣은 공유용 이미지(메신저나 SNS에 링크를 붙였을 때 보이는 그림)를 서버가 그리게 했다. 색과 글자 크기를 한 번 더 적지 않으려고 `src/app/globals.css`를 실행 중에 읽고, 글꼴은 `node_modules/@fontsource`의 파일을 읽는다.

프론트엔드는 로컬의 `next start`까지만 확인하고, 배포용 이미지 안에서 이 파일들이 읽히는지는 인프라에 확인을 요청했다(`cowork/issue_69/front_req_001.md`). 그 요청에 이렇게 적었다.

> 파일이 이미지 안에 없으면: 화면은 그대로 열리고, 공유용 이미지 주소 두 가지만 500으로 응답합니다.

이 예상이 틀렸다. 인프라 쪽에서 본 것과 Dockerfile을 고친 기록은 `docs/2026-12-09-frontend-image-runtime-files.md`에 있다. 이 노트는 프론트엔드 쪽에서 원인을 찾고 고친 기록이다.

## 겪은 것

인프라가 알려 준 것(#82): 배포용 이미지에는 `src/`가 없었다. #78의 코드(`47c7133`)로 만든 이미지에서 `/`, `/posts`, `/about`, 글 상세가 모두 500이었다. `/opengraph-image`만 200이었다.

```
⨯ Error: ENOENT: no such file or directory, open '/app/src/app/globals.css'
    at async (.next/server/chunks/ssr/_1vqhen4s6dhkr._.js:1:34270)
```

내 컴퓨터에서 다시 해 봤다. `npm run build` 뒤에 `src/app/globals.css`를 다른 곳으로 옮기고 `next start`로 띄웠다.

| 주소 | 파일이 있을 때 | 파일이 없을 때 |
| --- | --- | --- |
| `/` | 200 | 500 |
| `/posts` | 200 | 500 |
| `/about` | 200 | 500 |
| `/robots.txt` | 200 | 200 |
| `/opengraph-image` | 200 PNG | 200 PNG |

기록에 남은 것(내 컴퓨터의 폴더 경로는 `<프로젝트 폴더>`로 바꿔 적었다):

```
⨯ Error: ENOENT: no such file or directory, open '<프로젝트 폴더>\src\app\globals.css'
    at async (<프로젝트 폴더>\.next\server\chunks\ssr\_1vqhen4s6dhkr._.js:1:34270) {
  errno: -4058,
  code: 'ENOENT',
  syscall: 'open',
  path: '<프로젝트 폴더>\\src\\app\\globals.css',
  digest: '1405287956'
}
```

`/opengraph-image`가 200인 것은 빌드할 때 미리 만들어 둔 그림을 내보내기 때문이다. 실행 중에 그리는 것은 글마다 만드는 `/posts/{슬러그}/opengraph-image`뿐이다.

## 원인

`src/lib/og-image.tsx`가 파일을 함수 밖에서 읽고 있었다. 이렇게 쓰면 이 파일을 불러오는(import) 순간에 읽고, 실패하면 불러오기 자체가 실패한다.

이 파일을 불러오는 것은 공유용 이미지 주소만이 아니었다. Next.js는 `opengraph-image.tsx`가 내보내는 `alt`, `size`, `contentType`을 읽어 화면의 메타 태그에 넣는다. 그래서 화면도 `opengraph-image.tsx`를 불러오고, 그 파일이 `og-image.tsx`를 불러온다. 확인한 근거 두 가지:

- 빌드가 실패했을 때(아래 "프론트엔드만으로 풀려던 방법") 나온 불러오기 경로에 화면 쪽(Server Component) 경로가 따로 있었다.
  ```
  Import traces:
    App Route:
      ./src/lib/og-image.tsx
      ./src/app/posts/[slug]/opengraph-image.tsx
      ./src/app/posts/[slug]/opengraph-image--route-entry.js
    Server Component:
      ./src/lib/og-image.tsx
      ./src/app/posts/[slug]/opengraph-image.tsx
      ./src/app/posts/[slug]/opengraph-image--metadata.js
  ```
- Next.js가 빌드할 때 만드는 "이 화면이 실행 중에 읽는 파일" 목록(`.next/server/app/**/page.js.nft.json`)에 `globals.css`와 글꼴 세 개가 들어 있었다. 홈, 소개, 글 상세, 없는 페이지 화면 모두 그랬다.

루트의 `src/app/opengraph-image.tsx`는 모든 화면에 적용되므로, 결국 모든 화면이 `og-image.tsx`를 불러온다.

## 해결

읽기를 이미지를 그릴 때로 옮겼다. 처음 그릴 때 한 번 읽고 다음부터는 같은 것을 쓴다.

고치기 전 (`47c7133`):

```tsx
const [css, juaLatin, plexLatin, plexKorean] = await Promise.all([
  readFile(path.join(process.cwd(), "src/app/globals.css"), "utf8"),
  readFile(path.join(process.cwd(), "node_modules/@fontsource/jua/files/jua-latin-400-normal.woff")),
  // 글꼴 두 개 더
]);

function cssValue(name: string): string { /* css에서 값 찾기 */ }

const color = { bg: cssValue("bg"), ink: cssValue("ink"), /* ... */ };

export function renderOgImage(text: string): ImageResponse {
  return new ImageResponse(/* color, juaLatin 등을 쓴다 */);
}
```

고친 뒤 (`a547afb`):

```tsx
async function readOgAssets(): Promise<OgAssets> {
  const [css, juaLatin, plexLatin, plexKorean] = await Promise.all([
    readFile(path.join(process.cwd(), "src/app/globals.css"), "utf8"),
    // 글꼴 세 개
  ]);
  // cssValue로 값을 찾아 color, wordmark, title, fonts를 돌려준다
}

let ogAssets: Promise<OgAssets> | undefined;

function loadOgAssets(): Promise<OgAssets> {
  ogAssets ??= readOgAssets().catch((error: unknown) => {
    ogAssets = undefined;
    throw error;
  });
  return ogAssets;
}

export async function renderOgImage(text: string): Promise<ImageResponse> {
  const { color, wordmark, title, fonts } = await loadOgAssets();
  return new ImageResponse(/* ... */);
}
```

- 실패한 결과는 남기지 않는다(`catch`에서 `ogAssets`를 비운다). 남겨 두면 서버를 다시 띄울 때까지 계속 실패한다.
- 경로는 전처럼 풀어서 적었다. Next.js가 빌드할 때 이 경로를 보고 실행 중에 읽는 파일을 찾아낸다. 고친 뒤에도 nft 목록에 네 파일이 그대로 있었다.

### 고친 뒤의 결과

내 컴퓨터, 로컬 DB와 `main`의 백엔드, 테스트용 글 26개(게시 24, 초안 2).

| 무엇을 | 결과 |
| --- | --- |
| 빌드한 뒤 `globals.css`를 빼고 `next start` | `/`, `/posts`, `/about`, 글 상세, `/robots.txt`, `/sitemap.xml`이 200. `/posts/{슬러그}/opengraph-image`만 500 |
| 파일을 되돌리고 서버는 그대로 둔 채 같은 주소를 다시 요청 | 200과 PNG |
| 파일이 있을 때 | 게시된 글 24편의 공유용 이미지가 모두 200과 PNG. 없는 글은 404 |
| `main`의 `frontend.Dockerfile`로 만든 이미지(`--build-arg NEXT_PUBLIC_SITE_URL=https://konglog.my`) | 화면 200, 글 24편의 공유용 이미지 200과 PNG, 사이트맵 주소 27개가 모두 `https://konglog.my/`로 시작, 기록에 오류 없음 |
| 같은 이미지 안에서 `globals.css`를 지우고 띄우기 | 화면 200. 글의 공유용 이미지 주소만 500 |

## 시도한 것

화면이 죽는 문제를 고친 뒤에도 남는 것이 있었다. 실행 중에 소스 파일을 읽는 한, 배포용 이미지의 Dockerfile이 그 파일들을 하나씩 알고 복사해야 한다(#82에서 `src/app/globals.css`와 `src/content/`를 복사하게 됐다). 이 목록을 없앨 방법을 찾아봤다.

### 프론트엔드만으로 풀려던 방법 (실패)

파일 내용을 빌드할 때 코드에 묶어 넣으면 실행 중에 파일을 읽지 않아도 된다. Next.js 문서(`node_modules/next/dist/docs/01-app/03-api-reference/05-config/01-next-config-js/turbopack.md`)에 파일을 글자(`text`)나 바이트(`bytes`)로 불러오는 종류가 있어서 두 가지로 해 봤다. 둘 다 `globals.css`에서 빌드가 실패했다.

1. import에 종류를 직접 적기.

   ```tsx
   import css from "@/app/globals.css" with { turbopackModuleType: "text" };
   import juaLatin from "@fontsource/jua/files/jua-latin-400-normal.woff" with { turbopackModuleType: "bytes" };
   ```

   ```
   Error: Turbopack build failed with 5 errors:
   ./node_modules/@fontsource/jua/files/jua-latin-400-normal.woff
   Error: Unknown module type
   This module doesn't have an associated type. Use a known file extension, or register a loader for it.
   Import trace:
     Client Component Browser:
       ./node_modules/@fontsource/jua/files/jua-latin-400-normal.woff
       ./node_modules/@fontsource/jua/400.css.css [Client Component Browser]
       ./src/app/layout.tsx [Server Component]

   ./src/content/about.md
   Error: Unknown module type

   ./src/app/globals.css.css
   Error: non-ecmascript placeable asset
   [project]/src/app/globals.css.css [app-client] (css, css client reference) has no ECMAScript exports, so the export "default" can't be read from it. It can only be imported for its side effects.
   ```

   글꼴 오류의 경로를 보면, 화면의 CSS가 쓰는 글꼴 파일까지 영향을 받았다.

2. `next.config.ts`의 `turbopack.rules`에 규칙을 넣고, 주소 끝에 `?text`, `?bytes`를 붙여 불러오기.

   ```ts
   "*.css": [
     { condition: { query: "?text" }, type: "text" },
     { condition: { not: { query: "?text" } }, loaders: ["@tailwindcss/turbopack"], as: "*.css" },
   ],
   "*.md": { type: "text" },
   "*.woff": { condition: { query: "?bytes" }, type: "bytes" },
   ```

   `about.md`와 글꼴은 오류에서 빠졌다. `globals.css`만 남았다. 빌드가 끝나지 않아 띄워 보지는 못했다.

   ```
   ./src/lib/og-image.tsx:1:1
   Error: Module not found: Can't resolve '@/app/globals.css'
   css client asset is not css chunk placeable
   Debug info:
   - Execution of <ModuleAssetContext as AssetContext>::process_resolve_result failed
   - Execution of <NextCssClientReferenceTransition as Transition>::process failed
   - css client asset is not css chunk placeable
   Import map: aliased to relative './src/app/globals.css' inside of [project]/
   ```

`globals.css`는 Tailwind가 처리하는 파일이고 화면의 스타일로도 불러온다. 다르게 읽게 하려면 사이트 전체 스타일이 걸린 규칙을 건드려야 해서 여기서 그만뒀다.

### `output: "standalone"` (됐다, 별도 이슈로)

Next.js에는 실행에 필요한 파일만 골라 `.next/standalone` 폴더에 모아 주는 설정이 있다. 위에서 본 nft 목록을 그대로 쓴다. `next.config.ts`에 한 줄을 임시로 넣고 빌드해 봤다.

| 무엇을 | 결과 |
| --- | --- |
| `.next/standalone`에 들어간 소스 파일 | `src/app/globals.css`, `src/content/about.md`. 글꼴은 쓰는 세 개만 |
| 그 폴더에 `.next/static`을 복사한 뒤 `node server.js` | 화면과 CSS 파일이 200, 글 24편의 공유용 이미지 200과 PNG, 기록에 오류 없음 |
| 폴더 크기 | 60MB (로컬의 `node_modules`는 개발용 포함 538MB) |
| 설정을 넣은 채 `next start` | 화면은 뜨지만 경고가 나온다: `⚠ "next start" does not work with "output: standalone" configuration. Use "node .next/standalone/server.js" instead.` |
| 공유용 이미지의 파일 크기 | 같은 글이 40,851바이트에서 30,378바이트가 됐다. 눈으로 본 그림은 같았다. 이유는 확인하지 못했다 |

실행 방식이 바뀌고 Dockerfile도 함께 바꿔야 해서 #78에는 넣지 않았다. 이슈 #83으로 따로 한다.

### 확인하지 못한 것

- standalone이 Docker 이미지(리눅스) 안에서 도는지. 위 결과는 윈도우의 것이다. #83에서 인프라가 확인한다.
- 실제 서버(`https://konglog.my`)의 응답. #78이 합쳐져 배포된 뒤에 볼 수 있다.

## 배운 점

- 함수 밖에 둔 `await`(top-level await)로 파일을 읽으면, 그 파일을 불러오는 모든 곳이 그 읽기에 묶인다. 꼭 필요하지 않은 기능의 재료는 쓸 때 읽는다.
- "이 파일은 이 주소에서만 쓴다"는 생각은 확인해 봐야 한다. `opengraph-image.tsx`는 그림을 내보내는 주소이면서, 화면이 메타 태그를 만들 때 읽는 파일이기도 했다.
- 요청 문서에 "화면은 그대로 열린다"고 적었지만 해 보지 않은 예상이었다. 파일을 빼고 띄워 보는 데 1분이면 됐다. 해 보지 않은 것은 예상이라고 적어야 한다.
- 로컬의 `next start`는 프로젝트 폴더에서 돌아서 소스 파일이 항상 있다. 실행 중에 소스 파일을 읽는 코드는 로컬에서 실패할 수 없다. 배포용 이미지에서만 드러난다.
- 실패한 결과를 기억해 두는 코드는 한 번의 실패를 서버를 다시 띄울 때까지 끌고 간다. 기억하는 것은 성공한 결과만으로 한다.

## 글로 쓸 때 강조할 것

- 배포는 성공했고 검사도 모두 통과했는데 모든 화면이 500이었다는 점. 빌드할 때는 파일이 있고, 실행할 때만 없다.
- 고치기 전과 후의 표(파일이 없을 때 화면 500 → 화면 200, 공유용 이미지만 500).
- 화면이 `opengraph-image.tsx`를 불러온다는 것을 보여 준 불러오기 경로 원문.
- 틀린 예상을 요청 문서에 사실처럼 적었던 것과, 다른 세션이 실제로 돌려 봐서 찾아낸 것.
- 프론트엔드만으로 풀려다 실패한 두 시도와, 결국 고른 standalone.
