/**
 * 관리자 화면의 본문 자리. 폭과 여백을 정한다.
 * 레이아웃이 아니라 각 화면이 두른다. 에디터는 본문 위에 화면 폭을 다 쓰는 동작 줄이 있어서, 레이아웃에서 폭을 막으면 넣을 수 없다.
 */
export function AdminMain({ children }: { children: React.ReactNode }) {
  return (
    <main className="mx-auto flex w-full max-w-admin flex-1 flex-col gap-4 px-4 pt-6 pb-16 md:gap-6 md:pt-10">
      {children}
    </main>
  );
}
