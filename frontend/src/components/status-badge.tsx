import { CheckIcon, PencilIcon } from "@/components/icons";
import type { PostStatus } from "@/lib/api";

const BADGE =
  "inline-flex items-center gap-1 rounded-pill border px-2 py-1 text-small font-semibold whitespace-nowrap";

/**
 * 글이 초안인지 게시됐는지 보여 주는 표시. 누르는 요소가 아니다.
 * 색만으로 구분하지 않는다. 테두리 모양(점선과 실선), 아이콘, 글자가 함께 달라진다.
 */
export function StatusBadge({ status }: { status: PostStatus }) {
  if (status === "PUBLISHED") {
    return (
      <span className={`${BADGE} border-bean-soft bg-bean-soft`}>
        <CheckIcon />
        게시
      </span>
    );
  }
  return (
    <span className={`${BADGE} border-dashed border-line-strong bg-surface`}>
      <PencilIcon />
      초안
    </span>
  );
}
