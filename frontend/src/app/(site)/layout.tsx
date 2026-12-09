import { SiteShell } from "@/components/site-shell";

/**
 * 공개 화면(홈, 글, 소개, 로그인)의 레이아웃. 블로그 헤더와 푸터를 두른다.
 * (site)는 주소에 나오지 않는 폴더다. 관리자 화면(app/admin)과 틀을 나누려고 묶었다.
 */
export default function SiteLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return <SiteShell>{children}</SiteShell>;
}
