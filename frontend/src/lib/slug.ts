/*
 * 슬러그. 글 주소(/posts/{슬러그})에 쓰는 영문 이름이다.
 * 영문 소문자, 숫자, 하이픈만 쓰고, 하이픈은 낱말 사이에 하나씩만 쓴다. 200자 이하다.
 * 마지막 확인은 백엔드가 한다. 백엔드는 규칙에 맞지 않는 슬러그를 고쳐서 저장하지 않고 거절한다.
 */

const SLUG_MAX_LENGTH = 200;

/**
 * 제목에서 슬러그를 제안한다. 영문과 숫자만 뽑아 하이픈으로 잇는다. 뽑을 것이 없으면 빈 글자다.
 * 예: "Next.js 캐시 컴포넌트에서 Suspense가 필요한 이유" → "nextjs-suspense"
 */
export function suggestSlug(title: string): string {
  return (
    title
      // é를 e와 부호로 나눈다. 부호는 아래에서 지운다.
      .normalize("NFKD")
      .toLowerCase()
      // 낱말 안의 부호와 작은따옴표, 이름에 붙는 .js의 점은 하이픈으로 바꾸지 않고 지운다. Next.js → nextjs
      .replace(/[̀-ͯ'’]|\.(?=js\b)/g, "")
      .replace(/[^a-z0-9]+/g, "-")
      .slice(0, SLUG_MAX_LENGTH)
      .replace(/^-+|-+$/g, "")
  );
}

/** 슬러그에 고칠 것이 있으면 알릴 문구를, 없으면 undefined를 돌려준다. 빈 슬러그는 "정하지 않음"이라 그대로 둔다. */
export function slugProblem(slug: string): string | undefined {
  if (slug === "") {
    return undefined;
  }
  if (!/^[a-z0-9-]+$/.test(slug)) {
    return "영문 소문자, 숫자, 하이픈만 쓸 수 있어요.";
  }
  if (/^-|-$|--/.test(slug)) {
    return "하이픈은 낱말 사이에 하나씩만 쓸 수 있어요.";
  }
  if (slug.length > SLUG_MAX_LENGTH) {
    return `${SLUG_MAX_LENGTH}자까지 쓸 수 있어요.`;
  }
  return undefined;
}
