---
title: "관리자 화면에 블로그 헤더가 따라붙지 않게: 묶음 폴더로 틀을 둘로 나눈 이유"
date: 2026-12-09
stage: 3
type: 결정
tags: [Next.js, App Router, 레이아웃, 묶음 폴더, not-found, error]
status: 메모
related: 이슈 #95, 커밋 7745bf4(폴더 옮기기), 30ea742(관리자 틀), frontend/src/app/layout.tsx, frontend/src/app/(site)/layout.tsx, frontend/src/app/admin/layout.tsx, frontend/src/app/not-found.tsx, frontend/src/app/error.tsx, frontend/src/components/site-shell.tsx
---

## 한 줄 요약

블로그 헤더와 푸터를 루트 레이아웃에서 빼서 `(site)` 묶음 폴더의 레이아웃으로 옮기고, 관리자 화면은 `admin` 폴더의 레이아웃이 따로 두르게 했다. 주소는 그대로다. 대신 루트의 "찾을 수 없음" 화면과 오류 화면은 어느 묶음에도 속하지 않아서 헤더와 푸터를 직접 둘러야 했다.

## 상황

#95에서 관리자 글 관리 화면(`/admin/posts`)을 만들었다. 시안의 관리자 화면은 블로그 헤더(글, 소개 메뉴)와 푸터가 없고, "KongLog 관리자" 상단 메뉴(글 관리, 블로그 보기, 로그아웃)만 있다. 폭도 다르다(블로그 1080px, 관리자 1240px).

그때까지는 헤더와 푸터가 루트 레이아웃(`src/app/layout.tsx`)에 있었다. 루트 레이아웃은 모든 화면을 감싸므로, 그대로 두면 `/admin` 아래에도 블로그 헤더와 푸터가 나온다.

```tsx
// 고치기 전: src/app/layout.tsx
<body className="flex min-h-full flex-col bg-bg font-sans text-body text-ink wrap-break-word">
  <SiteHeader />
  <main className="mx-auto w-full max-w-wide flex-1 px-4">
    {children}
  </main>
  <SiteFooter />
</body>
```

## 선택지

**1. 파일은 그대로 두고, 블로그 헤더 아래에 관리자 메뉴 줄을 하나 더 둔다**

- 장점: 파일을 옮기지 않는다. 바꾸는 곳이 적다.
- 단점: 관리자 화면에 블로그 헤더와 푸터가 함께 보여서 시안과 다르다. 본문 폭도 루트의 `<main>`(1080px)에 묶인다.

**2. 루트 레이아웃에서 주소를 보고 헤더를 고른다**

- 장점: 폴더 구조는 그대로다.
- 단점: 레이아웃은 서버 컴포넌트라 지금 주소를 바로 알 수 없다. 주소를 알려면 헤더를 클라이언트 컴포넌트로 바꾸거나 요청 정보를 읽어야 한다. 요청 정보를 읽으면 모든 화면이 "요청마다 새로 만드는 화면"이 된다. 캐시 컴포넌트를 켜 둔 이 프로젝트에서는 손해가 크다. 해 보지는 않았다.

**3. 묶음 폴더(route group)로 틀을 나눈다**

- 폴더 이름을 괄호로 감싸면(`(site)`) 주소에는 나오지 않고, 그 안의 화면끼리만 레이아웃을 함께 쓴다.
- 장점: 주소가 바뀌지 않는다. 틀이 폴더로 나뉘어서 "이 화면은 어떤 틀을 쓰나"가 파일 위치로 보인다.
- 단점: 공개 화면 파일을 모두 옮겨야 한다. 루트의 "찾을 수 없음"과 오류 화면을 따로 챙겨야 한다(아래 "감수한 것").

## 고른 것과 이유

3번. 사용자에게 폴더 구조를 바꿔도 되는지 먼저 물었다(큰 구조 변경은 먼저 묻는 규칙).

- 시안과 같은 모양을 만들 수 있는 것이 1번에는 없었다.
- 관리자가 아닌 사람에게 관리자 메뉴가 조금도 내려가면 안 된다. 틀이 따로 있으면 관리자 틀 전체를 "관리자인지 확인한 뒤에만 그린다"로 묶을 수 있다.
- 주소가 그대로라 사이트맵, 링크, 검색 노출 설정을 건드리지 않는다.

옮긴 뒤의 모양.

```
src/app/
  layout.tsx            글꼴, 바탕색, 글자색만 (헤더와 푸터 없음)
  not-found.tsx         어느 묶음에도 속하지 않음
  error.tsx             어느 묶음에도 속하지 않음
  (site)/
    layout.tsx          블로그 헤더 + 본문 자리 + 푸터
    error.tsx
    page.tsx            /
    about/page.tsx      /about
    login/page.tsx      /login
    posts/...           /posts, /posts/{slug}
  admin/
    layout.tsx          관리자인지 확인 + 관리자 상단 메뉴
    posts/page.tsx      /admin/posts
```

```tsx
// 고친 뒤: src/app/layout.tsx
<body className="flex min-h-full flex-col bg-bg font-sans text-body text-ink wrap-break-word">
  {children}
</body>
```

```tsx
// src/components/site-shell.tsx
export function SiteShell({ children }: { children: React.ReactNode }) {
  return (
    <>
      <SiteHeader />
      <main className="mx-auto w-full max-w-wide flex-1 px-4">{children}</main>
      <SiteFooter />
    </>
  );
}

// src/app/(site)/layout.tsx
export default function SiteLayout({ children }: { children: React.ReactNode }) {
  return <SiteShell>{children}</SiteShell>;
}
```

옮길 때는 `git mv`를 썼다. 파일 내용이 거의 같아서 깃 기록에 "옮김"으로 남는다(커밋 7745bf4에서 `{ => (site)}/about/page.tsx`처럼 보인다).

## 감수한 것

**1. 루트의 "찾을 수 없음"과 오류 화면은 헤더와 푸터를 직접 둘러야 한다**

`src/app/not-found.tsx`와 `src/app/error.tsx`는 `(site)` 밖에 있어서 `(site)/layout.tsx`가 감싸지 않는다. 헤더와 푸터를 루트 레이아웃에서 뺐으니, 그대로 두면 이 두 화면은 헤더도 푸터도 없이 문구만 나온다. 그래서 두 화면이 `SiteShell`을 직접 쓴다.

```tsx
// src/app/not-found.tsx
export default function NotFound() {
  return (
    <SiteShell>
      <div className="mx-auto flex max-w-content flex-col gap-6 pt-16">...</div>
    </SiteShell>
  );
}
```

같은 틀을 세 곳(`(site)/layout.tsx`, `not-found.tsx`, `error.tsx`)에서 쓰게 돼서, 틀을 `SiteShell` 부품 하나로 뽑았다. 틀이 바뀌면 한 곳만 고치면 된다.

**2. 오류 화면이 둘이 됐다**

- `src/app/(site)/error.tsx`: 공개 화면에서 난 오류. `(site)` 레이아웃 안에서 그려지므로 문구만 있다.
- `src/app/error.tsx`: 그 밖에서 난 오류. 관리자 화면에서 "관리자인지 확인하지 못했을 때"가 여기로 온다. 관리자인지 모르는 사람에게 보이는 화면이라 관리자 메뉴가 아니라 블로그 틀을 두른다.

문구가 두 곳에서 어긋나지 않게 내용은 `ErrorMessage` 부품 하나로 뽑아 둘이 같이 쓴다.

**3. 관리자가 아닌 사람에게는 블로그의 "찾을 수 없음" 화면이 보인다**

`admin/layout.tsx`가 관리자가 아니면 `notFound()`를 부른다. `admin` 폴더에 `not-found.tsx`를 따로 두지 않았기 때문에 루트의 것이 쓰인다. 일부러 그렇게 했다. 관리자 화면이 있다는 것을 알리지 않으려면, 없는 주소에 들어갔을 때와 똑같은 화면이어야 한다.

**다시 검토할 조건**

- 틀이 셋 이상으로 늘어나면(예: 회원 화면이 다른 틀을 쓰면) "찾을 수 없음" 화면이 어느 틀을 둘러야 하는지 다시 정해야 한다.
- 로그인 화면은 지금 `(site)` 안에 있어서 블로그 헤더가 보인다. 로그인 화면의 틀을 바꾸게 되면 묶음을 하나 더 만들지 정한다.

## 확인한 것과 확인하지 못한 것

- 확인한 것: 옮긴 뒤 주소가 그대로인 것(빌드 결과의 주소 목록이 `/`, `/about`, `/login`, `/posts`, `/posts/[slug]`로 같다). 로그인하지 않은 사람과 관리자가 아닌 계정이 `/admin/posts`에 들어가면 블로그 헤더와 푸터가 있는 "찾을 수 없어요" 화면이 보이고, 응답에 관리자 메뉴의 글자("로그아웃", "새 글")가 없는 것. 없는 주소(`/admin/nope`)가 404로 응답하는 것(화면 모양까지는 보지 않았다).
- 확인하지 못한 것: 루트 오류 화면(`src/app/error.tsx`)은 실제로 띄워 보지 못했다. 백엔드를 끈 채 관리자 주소에 들어가는 확인을 하지 않았다. 2번 선택지가 실제로 얼마나 손해인지도 재 보지 않았다.

## 함께 겪은 것

파일을 옮긴 직후 타입 검사가 실패했다. 옮기기 전 주소로 만들어진 파일이 `.next` 안에 남아 있어서였다. `docs/2026-12-09-stale-next-build-output.md`에 적었다.

## 배운 점

- 묶음 폴더는 주소를 바꾸지 않고 레이아웃만 나누는 도구다. "화면 종류마다 헤더가 다르다"가 나오면 먼저 떠올릴 만하다.
- 루트 레이아웃에는 정말 모든 화면에 공통인 것만 둔다. 헤더와 푸터는 공통처럼 보여도 화면 종류가 하나일 때만 공통이다.
- 묶음으로 나누면 루트의 `not-found.tsx`와 `error.tsx`는 어느 묶음의 레이아웃도 받지 못한다. 틀을 직접 둘러 줘야 한다. 이것을 빠뜨리면 오류가 아니라 "헤더 없는 화면"으로만 드러나서 놓치기 쉽다.

## 글로 쓸 때 강조할 것

- 옮기기 전과 후의 폴더 그림을 나란히 보여 준다.
- "찾을 수 없음" 화면이 왜 헤더를 직접 두르는지가 이 글의 핵심이다. 묶음 폴더 설명은 문서에 많지만 이 부분은 직접 겪어야 알게 된다.
- 관리자가 아닌 사람에게 로그인 화면이 아니라 "찾을 수 없음"을 보여 주기로 한 이유를 한 단락으로 덧붙인다.
