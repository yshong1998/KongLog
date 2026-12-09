/*
 * 화면 시안에 그려진 아이콘. 아이콘 세트는 아직 정해져 있지 않아서 시안의 그림을 그대로 옮겼다.
 * 색은 놓인 자리의 글자색을 따른다. 뜻은 옆의 문구가 전하므로 화면 낭독기에는 읽히지 않게 한다.
 */

const ICON_PROPS = {
  "aria-hidden": true,
  width: 16,
  height: 16,
  viewBox: "0 0 24 24",
  fill: "none",
  stroke: "currentColor",
  strokeWidth: 2,
  strokeLinecap: "round",
  strokeLinejoin: "round",
} as const;

/** 오류 표시. 동그라미 안의 느낌표다. */
export function AlertIcon() {
  return (
    <svg {...ICON_PROPS} className="shrink-0">
      <circle cx="12" cy="12" r="9" />
      <path d="M12 8v5" />
      <path d="M12 16.5v.5" />
    </svg>
  );
}

/** 처리 중 표시. 한쪽이 트인 동그라미가 돈다. 움직임을 줄이도록 설정한 사람에게는 멈춰 보인다. */
export function SpinnerIcon() {
  return (
    <svg
      {...ICON_PROPS}
      className="shrink-0 animate-spin motion-reduce:animate-none"
    >
      <path d="M12 3a9 9 0 1 0 9 9" />
    </svg>
  );
}
