"use client";

import { ErrorMessage } from "@/components/error-message";
import { SiteShell } from "@/components/site-shell";

/**
 * 공개 화면 밖에서 오류가 났을 때 보이는 화면. 관리자 화면에서 관리자인지 확인하지 못했을 때가 대표적이다.
 * 공개 화면에서 난 오류는 app/(site)/error.tsx가 먼저 받는다.
 *
 * 이 화면은 그 아래의 레이아웃을 통째로 대신한다. 그래서 블로그 헤더와 푸터를 여기서 직접 두른다.
 * 관리자인지 확인되지 않은 사람에게도 보이므로 관리자 메뉴는 두지 않는다.
 */
export default function RootErrorPage({ retry }: { retry: () => void }) {
  return (
    <SiteShell>
      <ErrorMessage retry={retry} />
    </SiteShell>
  );
}
