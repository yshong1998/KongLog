import {
  OG_IMAGE_CONTENT_TYPE,
  OG_IMAGE_SIZE,
  SITE_OG_IMAGE_ALT,
} from "@/lib/metadata";
import { renderOgImage } from "@/lib/og-image";
import { SITE_TAGLINE } from "@/lib/site";

/*
 * 글이 아닌 화면(홈, 글 목록, 소개)이 함께 쓰는 공유용 이미지. /opengraph-image 주소에서 열린다.
 * 화면의 메타 태그에는 pageMetadata()가 이 주소를 넣는다.
 * 메타 태그를 따로 정하지 않은 화면(없는 페이지 등)에는 Next.js가 이 파일을 보고 넣어 준다.
 * 글 상세는 posts/[slug]/opengraph-image.tsx가 대신한다.
 */

export const alt = SITE_OG_IMAGE_ALT;
export const size = OG_IMAGE_SIZE;
export const contentType = OG_IMAGE_CONTENT_TYPE;

export default function Image() {
  return renderOgImage(SITE_TAGLINE);
}
