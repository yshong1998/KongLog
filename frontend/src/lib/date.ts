/*
 * 백엔드는 시각을 UTC로 준다. 시간대를 정하지 않고 날짜로 바꾸면
 * 한국 시간 자정부터 오전 9시 사이에 게시한 글이 하루 전 날짜로 보인다.
 */
const DATE_FORMAT = new Intl.DateTimeFormat("ko-KR", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "numeric",
  day: "numeric",
});

/** 시각을 한국 시간 기준 날짜로 바꾼다. 예: "2026-11-18T00:00:00Z" → "2026. 11. 18." */
export function formatDate(iso: string): string {
  return DATE_FORMAT.format(new Date(iso));
}

const DATE_TIME_FORMAT = new Intl.DateTimeFormat("ko-KR", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "numeric",
  day: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  // 오전, 오후 없이 0시부터 23시로 적는다.
  hourCycle: "h23",
});

/** 시각을 한국 시간 기준 날짜와 시각으로 바꾼다. 예: "2026-11-26T06:20:00Z" → "2026. 11. 26. 15:20" */
export function formatDateTime(iso: string): string {
  return DATE_TIME_FORMAT.format(new Date(iso));
}
