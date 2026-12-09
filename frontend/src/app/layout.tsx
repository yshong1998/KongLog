import type { Metadata } from "next";
import "@fontsource/jua/400.css";
import "@fontsource/ibm-plex-sans-kr/400.css";
import "@fontsource/ibm-plex-sans-kr/600.css";
import "@fontsource/ibm-plex-sans-kr/700.css";
import "@fontsource/jetbrains-mono/400.css";
import "./globals.css";
import { SITE_NAME, SITE_TAGLINE, SITE_URL } from "@/lib/site";

/*
 * 모든 화면이 물려받는 값. canonical 주소와 공유용 정보는 화면마다 달라서
 * 각 화면이 pageMetadata()로 넣는다. 여기에 두면 넣지 않은 화면까지 같은 주소를 물려받는다.
 */
export const metadata: Metadata = {
  // 메타 태그의 주소를 경로("/posts")로만 적어도 사이트 주소가 붙게 한다.
  metadataBase: new URL(SITE_URL),
  title: {
    default: SITE_NAME,
    template: `%s | ${SITE_NAME}`,
  },
  description: SITE_TAGLINE,
};

/**
 * 모든 화면의 바깥 틀. 글꼴, 바탕색, 글자색만 정한다.
 * 헤더와 푸터는 화면 종류마다 달라서 여기에 두지 않는다.
 * 공개 화면은 app/(site)/layout.tsx가, 관리자 화면은 app/admin/layout.tsx가 두른다.
 */
export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ko" className="h-full antialiased">
      {/* wrap-break-word: 좁은 화면에서 긴 영어 단어나 주소가 페이지 밖으로 넘치지 않게 그 안에서 줄을 바꾼다. */}
      <body className="flex min-h-full flex-col bg-bg font-sans text-body text-ink wrap-break-word">
        {children}
      </body>
    </html>
  );
}
