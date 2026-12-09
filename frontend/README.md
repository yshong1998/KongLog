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
- 이 서버는 `.env.local`을 읽지 않습니다. 값을 바꾸려면 환경 변수로 직접 줍니다. 주지 않으면 포트는 3000이고 백엔드 주소는 `http://localhost:8080`입니다.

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
| `API_BASE_URL` | 서버가 뜰 때 | `http://localhost:8080` | Next.js 서버가 백엔드를 부를 때 쓰는 주소 |
| `NEXT_PUBLIC_SITE_URL` | 빌드할 때 | `http://localhost:3000` | 사이트 주소. canonical 주소, 사이트맵, 공유용 이미지 주소에 들어갑니다. 끝에 슬래시를 붙이지 않습니다 |

`NEXT_PUBLIC_SITE_URL`은 빌드할 때 코드에 들어갑니다. 빌드한 뒤에 값을 바꿔도 반영되지 않습니다.

`.env.local`은 `npm run dev`와 `npm run build`가 읽습니다. `npm run start`는 읽지 않습니다.

## 검색 노출

| 주소 | 하는 일 | 파일 |
| --- | --- | --- |
| `/sitemap.xml` | 검색엔진에 주는 주소 목록. 홈, 글 목록, 소개, 게시된 글 전부 | `src/app/sitemap.ts` |
| `/robots.txt` | 검색엔진이 들어오면 안 되는 주소(관리자, 로그인, 계정)와 사이트맵 위치 | `src/app/robots.ts` |
| `/opengraph-image` | 글이 아닌 화면의 공유용 이미지 | `src/app/opengraph-image.tsx` |
| `/posts/{슬러그}/opengraph-image` | 글 제목을 넣은 공유용 이미지 | `src/app/posts/[slug]/opengraph-image.tsx` |

- 화면의 제목, 설명, canonical 주소, 공유용 정보는 `src/lib/metadata.ts`의 `pageMetadata()`로 넣습니다. 새 화면을 만들면 이 함수를 씁니다.
- 공유용 이미지는 `src/lib/og-image.tsx`가 그립니다. 색과 글자 크기는 `src/app/globals.css`에서 읽고, 글꼴은 `@fontsource` 패키지의 파일을 씁니다.
- 사이트맵은 요청이 왔을 때 백엔드에서 글을 읽어 만들고 1시간 캐시합니다. 백엔드에 닿지 못하면 글이 빠진 목록 대신 오류로 응답합니다.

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
