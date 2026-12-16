# KongLog 프론트엔드

Next.js 16(App Router), TypeScript, Tailwind CSS로 만든 화면입니다.

## 실행

```bash
npm install
cp .env.example .env.local
npm run dev
```

http://localhost:3000 에서 확인합니다. 백엔드(8080 포트)가 떠 있으면 홈에 최근 글과 태그가 보이고, 꺼져 있으면 "글을 불러오지 못했어요"가 보입니다.

## 배포용 빌드를 띄워 보기

```bash
npm run build
npm run start
```

- `npm run build`는 실행에 필요한 파일만 `.next/standalone` 폴더에 모읍니다(`next.config.ts`의 `output: "standalone"`). 배포용 이미지도 이 폴더로 만듭니다.
- `npm run start`는 `.next/static`(브라우저가 받는 CSS와 JS)을 그 폴더로 복사한 뒤 `node .next/standalone/server.js`를 실행합니다. 이 설정에서는 `next start`를 쓰지 않습니다. Next.js가 되지 않는다고 경고합니다.
- 이 서버는 `.env.local`을 읽지 않습니다. 값을 바꾸려면 환경 변수로 직접 줍니다. 주지 않으면 포트는 3000이고 백엔드 주소는 `http://localhost:8080`입니다. 로그인까지 해 보려면 포트를 3000 그대로 둡니다(아래 "로컬에서 로그인해 보기").

  ```bash
  # bash
  PORT=3100 API_BASE_URL=http://localhost:8080 npm run start
  ```

  ```powershell
  # PowerShell
  $env:PORT = "3100"; npm run start
  ```

- 실행 중에 직접 읽는 파일(`src/app/globals.css`, `src/content/about.md`, 글꼴)은 Next.js가 빌드할 때 찾아서 `.next/standalone`에 함께 넣습니다. 코드에 경로를 풀어서 적은 파일만 찾아냅니다. 그런 파일을 새로 만들면 빌드한 뒤 `.next/standalone` 안에 들어 있는지 확인하고, 없으면 `next.config.ts`의 `outputFileTracingIncludes`에 적습니다.
- `public` 폴더는 아직 없습니다. 만들게 되면 `.next/standalone/public`으로도 복사해야 합니다. `npm run start`와 배포용 이미지를 함께 고칩니다.

## 환경 변수

| 이름 | 읽는 때 | 기본값 | 설명 |
| --- | --- | --- | --- |
| `API_BASE_URL` | 서버가 뜰 때, 빌드할 때 | `http://localhost:8080` | 백엔드 주소. Next.js 서버가 백엔드를 부를 때 쓰고(서버가 뜰 때 읽음), 브라우저가 부른 `/api/...`를 백엔드로 넘겨줄 때도 씁니다(빌드할 때 읽음) |
| `NEXT_PUBLIC_SITE_URL` | 빌드할 때 | `http://localhost:3000` | 사이트 주소. canonical 주소, 사이트맵, 공유용 이미지 주소에 들어갑니다. 끝에 슬래시를 붙이지 않습니다 |

`NEXT_PUBLIC_SITE_URL`은 빌드할 때 코드에 들어갑니다. 빌드한 뒤에 값을 바꿔도 반영되지 않습니다.

`.env.local`은 `npm run dev`와 `npm run build`가 읽습니다. `npm run start`는 읽지 않습니다.

## 브라우저가 백엔드를 부르는 길

화면 대부분은 Next.js 서버가 백엔드를 불러서 만듭니다. 로그인, 로그아웃, 관리자 화면의 저장, 게시, 게시 취소, 삭제, 이미지 올리기는 브라우저가 직접 부릅니다. 세션 쿠키를 브라우저가 받고 보내야 하기 때문입니다.

- 브라우저는 항상 지금 사이트의 `/api/...`를 부릅니다. 백엔드 주소를 모릅니다.
- 배포 환경에서는 `/api`로 시작하는 주소를 Caddy(사이트 맨 앞에서 요청을 나눠 주는 서버)가 백엔드로 보냅니다.
- 로컬에는 Caddy가 없어서 Next.js 서버가 대신 넘겨줍니다. `next.config.ts`의 `rewrites`에 있습니다.
- 넘겨줄 주소(`API_BASE_URL`)는 빌드할 때 고정됩니다. `npm run start`에 `API_BASE_URL`을 다르게 줘도 이 길은 바뀌지 않습니다. 바꾸려면 다시 빌드합니다. 개발 서버는 뜰 때 읽습니다.
- 프론트의 화면만 쓰는 데이터 주소는 `/api`가 아니라 `/internal` 아래에 둡니다. 배포 환경에서 `/api`는 프론트까지 오지 않습니다.

## 글 캐시 비우기

글 상세(본문, 메타 태그, 공유용 이미지의 제목, "없는 글"이라는 결과)와 사이트맵은 백엔드에서 받은 글을 Next.js 서버에 캐시합니다. 캐시는 한 번 받은 결과를 저장해 두고 다시 쓰는 것입니다. 홈과 글 목록은 캐시하지 않습니다.

- 글을 바꾸는 요청은 브라우저가 백엔드에 바로 보내서 Next.js 서버는 글이 바뀐 것을 모릅니다. 그래서 관리자 화면이 글을 바꾼 뒤 `DELETE /internal/posts/cache`를 불러 캐시를 비웁니다.
- 독자에게 보이는 글을 바꾸는 화면을 새로 만들면, 바꾼 뒤에 `src/lib/post-cache.ts`의 `clearPostCache()`를 부릅니다.
- 글을 캐시하는 함수를 새로 만들면 `cacheTag(POST_CACHE_TAG)`를 붙입니다. 붙이지 않으면 비워지지 않습니다.
- 관리자만 비울 수 있습니다. 관리자가 아니면 403이고, 백엔드에 닿지 못해 확인할 수 없으면 502입니다.
- DB에서 글을 직접 고치면 캐시가 비워지지 않습니다. 프론트 서버를 다시 띄우면 비워집니다.

## 로컬에서 로그인해 보기

1. 로컬 DB와 백엔드를 띄웁니다. 방법은 `backend/README.md`의 "실행"에 있습니다.
2. 관리자 계정을 만듭니다. 방법은 `backend/README.md`의 "관리자 계정 만들기"에 있습니다.
3. 프론트를 띄우고 http://localhost:3000/login 에 들어가 로그인합니다. 헤더에는 로그인 버튼이 없습니다. 주소로 직접 들어갑니다.
4. 로그인하면 관리자 화면의 글 관리(`/admin/posts`)로 갑니다.

- **주소는 `http://localhost:3000`으로 엽니다.** 포트를 바꾸거나(`PORT=3100`) `127.0.0.1:3000`으로 열면 로그인 요청이 403이 되고 화면에는 "잠깐 문제가 생겼어요"가 보입니다. 로컬 백엔드가 `http://localhost:3000`에서 온 요청만 받기 때문입니다. 다른 주소로 열어야 하면 백엔드를 띄울 때 `CORS_ALLOWED_ORIGINS`에 그 주소를 넣습니다(`backend/README.md`의 "설정값").
- 로그인한 사람이 `/login`에 다시 들어가면 글 관리로 바로 갑니다.
- 로그아웃은 관리자 화면 위쪽의 "로그아웃" 버튼으로 합니다. 로그아웃하면 홈으로 갑니다.
- 로그인 정보는 브라우저 저장소(`localStorage`, `sessionStorage`)에 넣지 않습니다. 세션 쿠키는 자바스크립트에서 읽을 수 없는 쿠키(HttpOnly)이고, CSRF 토큰(다른 사이트가 몰래 보내는 요청을 막는 값)은 메모리에만 둡니다.
- 로그인 API의 모양은 `src/lib/api.ts`의 "로그인" 아래에 적혀 있습니다.

## 로컬에서 관리자 화면 열기

1. 위 "로컬에서 로그인해 보기"대로 관리자 계정으로 로그인합니다. 로그인하면 글 관리(http://localhost:3000/admin/posts)가 열립니다.
2. 글 관리에서는 초안을 포함한 모든 글을 보고, 게시, 게시 취소, 삭제를 합니다. 게시 취소와 삭제는 확인 창을 거칩니다.

- 관리자가 아닌 사람(로그인하지 않은 사람 포함)이 `/admin` 아래 주소에 들어가면 "페이지를 찾을 수 없어요" 화면이 보입니다. 관리자 화면이 있다는 것을 알리지 않기 위해서입니다. 이 화면이 보이면 먼저 `/login`에서 로그인합니다.
- 이때 응답 코드는 404가 아니라 200입니다. 화면의 앞부분을 먼저 보낸 뒤에 관리자인지 확인하기 때문입니다. 대신 검색 엔진이 담지 않도록 `noindex` 표시가 붙고, `robots.txt`에서도 `/admin`을 막습니다.
- 관리자 화면은 블로그의 헤더와 푸터를 쓰지 않습니다. 독자가 보는 화면은 `src/app/(site)/`에, 관리자 화면은 `src/app/admin/`에 있고 틀(`layout.tsx`)이 서로 다릅니다. `(site)`는 주소에 나오지 않는 묶음 폴더입니다.
- "새 글"을 누르면 `/admin/posts/new`, "수정"을 누르면 `/admin/posts/{id}`에서 에디터가 열립니다(아래 "에디터").
- 관리자로 로그인한 채 글 상세(`/posts/{슬러그}`)를 열면 날짜 줄 오른쪽 끝에도 "수정" 링크가 보입니다. 관리자인지 확인하지 못하면 링크만 빠지고 글은 그대로 보입니다. 코드는 `src/components/post-edit-link.tsx`에 있습니다.
- 좁은 화면에서는 표 대신 카드 목록이 보입니다. 게시, 게시 취소, 삭제는 카드 오른쪽의 "동작 더 보기"(점 세 개) 버튼을 누르면 나오는 메뉴에 있습니다.
- 관리자 API의 모양은 `src/lib/api.ts`의 "관리자 글 API" 아래에 적혀 있습니다.

## 에디터

글을 쓰고 고치는 화면입니다. 코드는 `src/components/admin/editor/`에 있습니다. 새 글은 처음 저장할 때 만들어지고, 그때 주소가 `/admin/posts/{id}`로 바뀝니다.

- **미리보기**는 글 상세와 같은 코드(`src/lib/markdown.ts`)로 Next.js 서버가 만듭니다. 입력을 잠깐 멈추면 본문을 서버 함수(`src/lib/render-preview.ts`)로 보내고 바뀐 본문을 받습니다. 관리자만 부를 수 있고, 한 번에 1MB까지 보낼 수 있습니다.
- 서버 함수는 화면(`page.tsx`)이 import해서 에디터에 넘깁니다. 에디터에서 직접 import하면 코드 블록이 있는 본문에서 오류가 납니다. 까닭은 `src/lib/render-preview.ts`에 적혀 있습니다.
- 에디터를 열어 둔 사이에 프론트를 새로 배포하면 "미리보기를 만들지 못했어요"가 보일 수 있습니다. 저장은 백엔드로 바로 가서 그대로 됩니다. 저장한 뒤 새로 고치면 미리보기도 다시 나옵니다.
- **게시**는 먼저 저장하고 나서 합니다. 백엔드는 화면의 내용이 아니라 저장된 내용을 공개하기 때문입니다.
- **저장하지 않고 나가려 하면** 먼저 묻습니다. 관리자 화면의 링크는 `GuardedLink`, 링크가 아닌 것은 `useLeave`를 써야 물어봅니다(`src/components/admin/leave-guard.tsx`). 관리자 화면에 다른 화면으로 가는 것을 새로 만들면 이 둘 중 하나를 씁니다.
- 탭 닫기와 새로 고침은 브라우저의 기본 경고가 뜹니다. **브라우저의 뒤로 가기와 앞으로 가기는 경고하지 못합니다.** Next.js에 막는 방법이 없습니다. Next.js가 최근에 본 화면 세 개의 입력을 기억해서, 바로 돌아오면 쓰던 내용이 남아 있습니다. 화면을 더 옮겨 다니거나 새로 고치면 사라집니다.
- **이미지**는 "이미지 올리기" 버튼, 끌어다 놓기, 붙여넣기로 올립니다. 올리기 시작할 때의 커서 위치에 `![파일 이름](주소)`로 들어갑니다. PNG, JPEG, WebP, GIF를 10MB까지 받습니다. 코드는 `src/components/admin/editor/use-image-upload.ts`에 있습니다.
  - 본문은 다 올라간 뒤에만 바뀝니다. 올리는 동안 글은 계속 쓸 수 있고, 저장과 게시는 잠깁니다. 이미지가 빠진 글이 저장되지 않게 하기 위해서입니다.
  - 로컬에서는 S3 없이 올릴 수 있습니다. 백엔드가 `backend/local-images/`에 저장하고 `http://localhost:8080/local-images/...` 주소를 줍니다. 이 주소가 든 글은 로컬에서만 이미지가 보입니다.
- 자동 저장은 아직 없습니다.

## 검색 노출

| 주소 | 하는 일 | 파일 |
| --- | --- | --- |
| `/sitemap.xml` | 검색엔진에 주는 주소 목록. 홈, 글 목록, 소개, 게시된 글 전부 | `src/app/sitemap.ts` |
| `/robots.txt` | 검색엔진이 들어오면 안 되는 주소(관리자, 로그인, 계정)와 사이트맵 위치 | `src/app/robots.ts` |
| `/opengraph-image` | 글이 아닌 화면의 공유용 이미지 | `src/app/opengraph-image.tsx` |
| `/posts/{슬러그}/opengraph-image` | 글 제목을 넣은 공유용 이미지 | `src/app/(site)/posts/[slug]/opengraph-image.tsx` |

- 화면의 제목, 설명, canonical 주소, 공유용 정보는 `src/lib/metadata.ts`의 `pageMetadata()`로 넣습니다. 새 화면을 만들면 이 함수를 씁니다.
- 공유용 이미지는 `src/lib/og-image.tsx`가 그립니다. 색과 글자 크기는 `src/app/globals.css`에서 읽고, 글꼴은 `@fontsource` 패키지의 파일을 씁니다.
- 사이트맵은 요청이 왔을 때 백엔드에서 글을 읽어 만들고 1시간 캐시합니다. 관리자가 글을 바꾸면 바로 비웁니다(위 "글 캐시 비우기"). 백엔드에 닿지 못하면 글이 빠진 목록 대신 오류로 응답합니다.

## 명령

| 명령 | 하는 일 |
| --- | --- |
| `npm run dev` | 개발 서버 |
| `npm run build` | 배포용 빌드 |
| `npm run start` | 배포용으로 빌드한 것을 띄우기. 먼저 `npm run build`를 돌립니다 |
| `npm run lint` | 코드 검사 |
| `npm run typecheck` | 타입 검사 |

## 디자인 시스템

색, 글자, 모서리, 폭은 `src/app/globals.css`에 있습니다.

- 색: `bg-surface`, `text-ink-muted`처럼 디자인 시스템 이름만 씁니다. Tailwind 기본 색(`bg-green-500` 등)은 지워 두었습니다.
- 글자: `text-h1`, `text-h2`, `text-h3`, `text-body`, `text-small`, `text-code`. 블로그 이름만 `font-display text-wordmark`.
- 간격: 1, 2, 4, 6, 10, 16 여섯 단계만 씁니다. 예: `p-6`, `gap-2`.
- 모서리: 누르는 작은 것은 `rounded-pill`, 내용을 담는 것은 `rounded-md`.

글꼴은 `@fontsource` 패키지로 함께 배포합니다. 빌드할 때 외부 글꼴 서버에 접속하지 않습니다.

## Next.js 버전 주의

이 프로젝트는 캐시 컴포넌트(`cacheComponents`)를 켜고 있습니다. 요청마다 새로 가져와야 하는 데이터는 `<Suspense>` 안에서 읽습니다. 자세한 내용은 `node_modules/next/dist/docs/`의 문서를 봅니다.
