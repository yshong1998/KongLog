/* 에디터에서 고치고 있는 글의 내용과, 저장된 글과 견주는 계산. */

import type { AdminPost, PostInput } from "@/lib/api";

/** 화면에 적혀 있는 내용. 슬러그를 정하지 않았으면 빈 글자다. */
export type Draft = {
  title: string;
  slug: string;
  summary: string;
  content: string;
  tags: string[];
};

export const EMPTY_DRAFT: Draft = {
  title: "",
  slug: "",
  summary: "",
  content: "",
  tags: [],
};

/** 저장된 글을 화면에 적는 모양으로 바꾼다. 새 글이면 빈 내용이다. */
export function draftOf(post: AdminPost | null): Draft {
  if (post === null) {
    return EMPTY_DRAFT;
  }
  const { title, slug, summary, content, tags } = post;
  return { title, slug: slug ?? "", summary, content, tags };
}

function sameTags(a: string[], b: string[]): boolean {
  // 백엔드는 태그를 이름순으로 준다. 붙인 순서만 다른 것은 바뀐 것이 아니다.
  return a.length === b.length && a.every((tag) => b.includes(tag));
}

export function sameDraft(a: Draft, b: Draft): boolean {
  return (
    a.title === b.title &&
    a.slug === b.slug &&
    a.summary === b.summary &&
    a.content === b.content &&
    sameTags(a.tags, b.tags)
  );
}

/** 저장할 때 보내는 모양으로 바꾼다. */
export function toInput(draft: Draft): PostInput {
  return { ...draft, slug: draft.slug.trim() || null };
}

/**
 * 저장이 끝났을 때 화면에 남길 내용을 정한다.
 * 백엔드가 값을 다듬을 수 있어서(앞뒤 공백, 태그 표기) 저장된 값으로 바꾸되, 저장하는 동안 더 고친 칸은 그대로 둔다.
 * - current: 지금 화면의 내용
 * - sent: 저장하려고 보낸 내용
 */
export function mergeSaved(current: Draft, sent: Draft, post: AdminPost): Draft {
  const saved = draftOf(post);
  return {
    title: current.title === sent.title ? saved.title : current.title,
    slug: current.slug === sent.slug ? saved.slug : current.slug,
    summary: current.summary === sent.summary ? saved.summary : current.summary,
    content: current.content === sent.content ? saved.content : current.content,
    tags: sameTags(current.tags, sent.tags) ? saved.tags : current.tags,
  };
}
