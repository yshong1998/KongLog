import { notFound } from "next/navigation";
import { OG_IMAGE_CONTENT_TYPE, OG_IMAGE_SIZE } from "@/lib/metadata";
import { renderOgImage } from "@/lib/og-image";
import { SITE_NAME } from "@/lib/site";
import { loadPostTitle } from "./load-post";

/* 글 상세의 공유용 이미지. 글 제목을 넣어 요청 때 만든다. */

export const alt = `글 제목이 적힌 ${SITE_NAME} 공유용 이미지`;
export const size = OG_IMAGE_SIZE;
export const contentType = OG_IMAGE_CONTENT_TYPE;

export default async function Image({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = await params;
  // 불러오지 못하면 던지고, 이미지 대신 오류로 응답한다.
  const title = await loadPostTitle(slug);
  // 없는 글과 초안은 이미지도 만들지 않는다.
  if (title === null) {
    notFound();
  }
  return renderOgImage(title);
}
