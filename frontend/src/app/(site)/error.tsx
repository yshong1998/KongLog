"use client";

import { ErrorMessage } from "@/components/error-message";

/**
 * 공개 화면을 그리다 오류가 났을 때 보이는 화면. 백엔드에 연결하지 못했을 때가 대표적이다.
 * 오류 경계는 클라이언트 컴포넌트여야 한다. 헤더와 푸터((site) 레이아웃)는 그대로 남는다.
 *
 * retry()는 이 화면 안쪽을 서버에서 다시 받아 그린다. 성공하면 원래 화면으로 바뀐다.
 */
export default function ErrorPage({ retry }: { retry: () => void }) {
  return <ErrorMessage retry={retry} />;
}
