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

/** 선택됨, 게시됨, 성공 표시. 체크다. 작게 그려도 보이도록 선이 조금 굵다. */
export function CheckIcon() {
  return (
    <svg {...ICON_PROPS} strokeWidth={2.5} className="shrink-0">
      <path d="M5 12l5 5 9-10" />
    </svg>
  );
}

/** 초안 표시와 글 수정 링크. 연필이다. */
export function PencilIcon() {
  return (
    <svg {...ICON_PROPS} className="shrink-0">
      <path d="M4 20h4L19 9l-4-4L4 16v4z" />
    </svg>
  );
}

/** 새로 만들기 표시. 더하기다. */
export function PlusIcon() {
  return (
    <svg {...ICON_PROPS} strokeWidth={2.5} className="shrink-0">
      <path d="M12 5v14" />
      <path d="M5 12h14" />
    </svg>
  );
}

/** 앞 화면으로 돌아가기 표시. 왼쪽 화살표다. */
export function BackIcon() {
  return (
    <svg {...ICON_PROPS} className="shrink-0">
      <path d="M19 12H5" />
      <path d="M11 6l-6 6 6 6" />
    </svg>
  );
}

/** 저장하지 않은 변경 표시. 속이 찬 동그라미다. */
export function DotIcon() {
  return (
    <svg {...ICON_PROPS} className="shrink-0">
      <circle cx="12" cy="12" r="5" fill="currentColor" stroke="none" />
    </svg>
  );
}

/** 닫기 표시. 엑스다. */
export function CloseIcon() {
  return (
    <svg {...ICON_PROPS} className="shrink-0">
      <path d="M6 6l12 12" />
      <path d="M18 6L6 18" />
    </svg>
  );
}

/** 더 보기 표시. 세로로 놓인 점 세 개다. 누르는 자리(44px) 안에서 잘 보이도록 다른 아이콘보다 크다. */
export function MoreIcon() {
  return (
    <svg
      aria-hidden
      width={20}
      height={20}
      viewBox="0 0 24 24"
      fill="currentColor"
      className="shrink-0"
    >
      <circle cx="12" cy="5" r="1.75" />
      <circle cx="12" cy="12" r="1.75" />
      <circle cx="12" cy="19" r="1.75" />
    </svg>
  );
}

/** 이미지. 산이 그려진 사진이다. */
export function ImageIcon() {
  return (
    <svg {...ICON_PROPS} className="shrink-0">
      <rect x="3" y="4" width="18" height="16" rx="2" />
      <circle cx="9" cy="9" r="1.5" />
      <path d="M4 17l5-5 4 4 3-3 4 4" />
    </svg>
  );
}
