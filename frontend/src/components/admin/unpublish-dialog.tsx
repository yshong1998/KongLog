import { ConfirmDialog } from "@/components/confirm-dialog";

/** 게시를 취소하기 전에 묻는 창. 글 관리 화면과 에디터가 함께 쓴다. */
export function UnpublishDialog({
  onCancel,
  onConfirm,
}: {
  onCancel: () => void;
  onConfirm: () => void;
}) {
  return (
    <ConfirmDialog
      title="게시를 취소할까요?"
      cancelLabel="그대로 두기"
      confirmLabel="게시 취소"
      onCancel={onCancel}
      onConfirm={onConfirm}
    >
      글이 초안으로 돌아가고 독자에게 보이지 않아요. 글 주소로 들어온 사람은
      글을 찾지 못해요.
    </ConfirmDialog>
  );
}
