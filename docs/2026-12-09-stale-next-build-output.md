---
title: "코드는 맞는데 검사가 틀리고, 빌드는 통과했는데 스타일이 빠졌다: .next에 남은 예전 결과"
date: 2026-12-09
stage: 3
type: 문제 해결
tags: [Next.js, Turbopack, Tailwind CSS, 빌드 캐시, 타입 검사]
status: 메모
related: 이슈 #95, 커밋 7745bf4(폴더 옮기기), c4b765b(메뉴 폭 값), 37cbe4f(동작 메뉴), frontend/src/app/globals.css, frontend/src/components/admin/post-actions-menu.tsx, frontend/tsconfig.json, frontend/next.config.ts
---

## 한 줄 요약

`.next` 폴더에 남아 있던 예전 결과 때문에 같은 날 두 번 헷갈렸다. 한 번은 옮긴 파일을 못 찾는다는 타입 오류였고, 한 번은 빌드가 통과했는데 새로 쓴 스타일 하나가 결과에 없었다. 둘 다 남은 것을 지우고 다시 돌리니 풀렸다. 두 번째는 오류가 나지 않아서, 만들어진 CSS를 직접 찾아보지 않았으면 모르고 지나갔을 것이다.

## 상황

#95(관리자 글 관리 화면)를 만들던 중이었다.

- 공개 화면 파일을 `src/app/(site)/` 묶음 폴더로 옮겼다(`docs/2026-12-09-route-group-split-layouts.md`).
- 좁은 화면의 "동작 더 보기" 메뉴를 만들면서 `globals.css`에 메뉴의 최소 폭 값을 새로 넣었다.

## 겪은 것

### 1. 파일을 옮긴 뒤 타입 검사가 실패했다

`git mv`로 화면 파일을 옮기고 `npm run typecheck`(`next typegen && tsc --noEmit`)를 돌렸더니, 내가 고치지 않은 파일에서 오류가 났다.

```
.next/dev/types/validator.ts(58,39): error TS2307: Cannot find module '../../../src/app/about/page.js' or its corresponding type declarations.
.next/dev/types/validator.ts(66,69): error TS2344: Type '__InvalidParamMatchingKeys' does not satisfy the constraint 'never'.
  Type 'string' is not assignable to type 'never'.
.next/dev/types/validator.ts(75,39): error TS2307: Cannot find module '../../../src/app/login/page.js' or its corresponding type declarations.
.next/dev/types/validator.ts(83,69): error TS2344: Type '__InvalidParamMatchingKeys' does not satisfy the constraint 'never'.
  Type 'string' is not assignable to type 'never'.
.next/dev/types/validator.ts(92,39): error TS2307: Cannot find module '../../../src/app/page.js' or its corresponding type declarations.
.next/dev/types/validator.ts(100,69): error TS2344: Type '__InvalidParamMatchingKeys' does not satisfy the constraint 'never'.
  Type 'string' is not assignable to type 'never'.
.next/dev/types/validator.ts(109,39): error TS2307: Cannot find module '../../../src/app/posts/[slug]/page.js' or its corresponding type declarations.
.next/dev/types/validator.ts(117,69): error TS2344: Type '__InvalidParamMatchingKeys' does not satisfy the constraint 'never'.
  Type 'string' is not assignable to type 'never'.
.next/dev/types/validator.ts(126,39): error TS2307: Cannot find module '../../../src/app/posts/page.js' or its corresponding type declarations.
.next/dev/types/validator.ts(134,69): error TS2344: Type '__InvalidParamMatchingKeys' does not satisfy the constraint 'never'.
  Type 'string' is not assignable to type 'never'.
```

찾지 못한다는 경로가 모두 **옮기기 전** 자리다.

### 2. 빌드는 통과했는데 `min-w-menu` 스타일이 없었다

`globals.css`의 `@theme inline` 안에 값을 넣고, 새 부품에서 그 이름을 썼다.

```css
/* src/app/globals.css */
--container-menu: 160px;
```

```tsx
// src/components/admin/post-actions-menu.tsx
className="absolute top-full right-0 z-1 mt-1 flex min-w-menu flex-col rounded-md border border-line bg-surface py-1"
```

`npm run lint`, `npm run typecheck`, `npm run build`가 모두 통과했다. 그런데 만들어진 CSS에 `min-w-menu`가 없었다.

```bash
$ grep -c "min-w-menu" .next/static/chunks/*.css
.next/static/chunks/0bgtdw8d1hig9.css:0
.next/static/chunks/0pcqpcl552qpg.css:0
.next/static/chunks/1auecukw2sd0r.css:0
```

같은 부품에서 처음 쓴 다른 이름은 들어 있었다. 그래서 "새 파일을 아예 못 읽었다"는 아니었다.

```
.z-1{z-index:1}
.focus-visible\:-outline-offset-2:focus-visible{outline-offset:calc(2px * -1)}
```

이대로 화면을 띄웠다면 메뉴가 최소 폭 없이 글자 폭만큼 좁게 나왔을 것이다. 오류는 어디에도 나지 않는다.

## 시도한 것

### 1번 (타입 오류)

1. 오류가 난 파일 위치를 봤다. `src`가 아니라 `.next/dev/types/` 아래다. 개발 서버(`npm run dev`)가 만들어 두는 파일이다.
2. `tsconfig.json`의 `include`에 `.next/types/**/*.ts`와 `.next/dev/types/**/*.ts`가 둘 다 들어 있는 것을 확인했다. `tsc`는 두 폴더를 모두 검사한다.
3. `.next/dev/types`를 지우고 다시 돌렸다. 통과했다.

### 2번 (빠진 스타일)

1. Tailwind가 이 이름을 만들 줄 아는지부터 봤다. 설치된 Tailwind(4.3.3) 코드에서 `min-w`가 `--container-*` 값을 쓰는 것을 확인했다.

   ```
   ["min-w",["--min-width","--spacing","--container"],"min-width"]
   ```

2. Tailwind만 따로 불러 작은 스타일을 직접 만들어 봤다. 정상으로 나왔다. Tailwind의 문제는 아니다.

   ```css
   .min-w-menu {
     min-width: 160px;
   }
   ```

3. 만들어진 CSS 파일의 시각이 방금인지 봤다. 방금 빌드한 파일이 맞았다. 그런데도 없었다.
4. `.next` 폴더를 통째로 지우고 다시 빌드했다. 들어갔다.

   ```bash
   $ rm -rf .next && npm run build
   $ grep -o "min-w-menu{[^}]*}" .next/static/chunks/*.css
   .next/static/chunks/1tsrfnj8epz4b.css:min-w-menu{min-width:160px}
   ```

## 원인

### 1번: 지우면 풀리는 것까지 확인했다

`npm run typecheck`를 돌리고 나면 `.next/types`에 `validator.ts`가 있다. `.next/dev/types`의 것은 그대로 남아 있었다. 전에 개발 서버를 띄웠을 때 만들어진 `validator.ts`가 옮기기 전 경로를 가리킨 채 남았고, `tsc`가 그것까지 검사한 것으로 본다. `.next/dev/types`를 지운 뒤로는 같은 오류가 나지 않았다. `next typegen`이 어느 폴더를 쓰는지 문서에서 찾아 확인하지는 않았다.

### 2번: 확인하지 못했다

`.next`를 지우면 풀린다는 것까지만 확인했다. 왜 빠졌는지는 모른다. 의심 가는 것만 적는다.

- Next.js 16은 빌드에서도 Turbopack의 작업 결과를 `.next/cache/turbopack`에 저장해 다음 빌드에 다시 쓴다(`turbopackFileSystemCacheForBuild`, 기본값이 켜짐. `node_modules/next/dist/docs/`의 `turbopackFileSystemCache.md`에서 읽었다).
- 이 프로젝트의 CSS는 Turbopack 규칙으로 `@tailwindcss/turbopack` 로더를 거친다(`next.config.ts`).
- 그 직전에 흉내 백엔드와 실제 백엔드를 번갈아 붙여 보느라 `API_BASE_URL`을 바꿔 가며 여러 번 빌드했다.

같은 날 앞서 `globals.css`에 값을 넣었을 때(`--container-dialog`, `--container-admin`)는 지우지 않고도 바로 들어갔다. 그래서 "값을 넣으면 항상 빠진다"는 아니다. 다시 일어나게 만들어 보지 못했다. `.next`를 지우지 않고 한 번 더 빌드하면 들어갔을지도 해 보지 않았다.

## 해결

코드는 고치지 않았다. 남은 것을 지우고 다시 돌렸다.

| 증상 | 지운 것 | 다시 돌린 것 |
| --- | --- | --- |
| `.next/dev/types/validator.ts`에서 옮기기 전 경로를 못 찾는다 | `.next/dev/types` | `npm run typecheck` |
| 빌드는 통과했는데 새 스타일이 CSS에 없다 | `.next` 전체 | `npm run build` |

`.next`를 지워도 잃는 것은 없다. 전부 다시 만들어지는 파일이고 저장소에 올리지 않는다. 다음 빌드가 조금 느려질 뿐이다(이번에는 1초 남짓이던 컴파일이 4초쯤 걸렸다).

배포용 이미지는 매번 빈 상태에서 빌드하므로 2번 같은 일은 로컬에서만 생길 것으로 본다. 확인하지는 못했다.

## 배운 점

- 오류가 난 파일이 `.next/` 아래면 내 코드보다 남은 결과물을 먼저 의심한다. 특히 파일을 옮기거나 지운 직후.
- `tsc`는 `tsconfig.json`의 `include`에 있는 것을 다 검사한다. 이 프로젝트는 `.next/dev/types`도 들어 있어서, 개발 서버를 띄운 적이 있으면 그때의 파일이 검사 결과에 섞인다.
- 빌드가 통과했다고 스타일이 들어간 것은 아니다. Tailwind는 모르는 이름을 만나도 오류를 내지 않고 그냥 만들지 않는다. 이번 증상은 "오타를 낸 것"과 겉으로 똑같다.
- `globals.css`에 값을 새로 넣었을 때는 만들어진 CSS에서 그 이름을 직접 찾아보거나, 화면에서 크기를 재 본다. 이번에는 메뉴 폭이 160px인지 화면에서 재서 한 번 더 확인했다.
- 원인을 모르는 채로 "지우면 된다"만 남겼다. 다시 겪으면 지우기 전에 한 번 더 빌드해서 캐시 문제인지부터 가른다.

## 글로 쓸 때 강조할 것

- 두 증상의 공통점: 고친 코드가 아니라 남아 있던 결과물이 범인이었다. 오류 메시지의 경로(`.next/...`)가 단서다.
- 두 번째는 "조용히 틀린" 경우라 더 위험했다는 점. 검사 세 가지가 다 통과해도 놓친다.
- 2번의 원인을 끝까지 찾지 못했다는 것을 숨기지 않는다. 확인한 것(지우면 풀린다, Tailwind는 정상)과 의심(빌드 캐시)을 나눠 적는다.
