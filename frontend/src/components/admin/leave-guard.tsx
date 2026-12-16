"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  createContext,
  use,
  useEffect,
  useState,
  type ComponentProps,
} from "react";

/*
 * 저장하지 않은 내용이 있을 때 다른 화면으로 나가기 전에 묻는 장치.
 *
 * 에디터는 물어볼 것이 있는 동안 useAskBeforeLeave로 묻는 함수를 걸어 둔다.
 * 나가는 쪽(관리자 상단 메뉴의 링크, 로그아웃, "목록으로")은 GuardedLink나 useLeave를 써서 먼저 묻는다.
 * 관리자 화면에 다른 화면으로 가는 것을 새로 만들면 이 둘 중 하나를 쓴다.
 *
 * 탭 닫기, 새로 고침, 주소 직접 입력은 브라우저의 기본 경고가 맡는다(useAskBeforeLeave 안의 beforeunload).
 * 브라우저의 뒤로 가기와 앞으로 가기는 막지 못한다. Next.js에 막는 방법이 없다.
 * 대신 Next.js가 최근에 본 화면 세 개의 입력을 기억해서, 바로 돌아오면 쓰던 내용이 남아 있다.
 */

/** 나가려 할 때 불리는 함수. 나가도 되면 proceed를 부른다. 부르지 않으면 지금 화면에 남는다. */
export type AskBeforeLeave = (proceed: () => void) => void;

type LeaveGuard = {
  /** 물어볼 것을 건다. 돌려준 함수를 부르면 푼다. */
  hold: (ask: AskBeforeLeave) => () => void;
  /** 물어볼 것이 걸려 있는지. */
  isHeld: () => boolean;
  /** 나간다. 물어볼 것이 걸려 있으면 먼저 묻는다. */
  leave: (proceed: () => void) => void;
};

function createLeaveGuard(): LeaveGuard {
  let held: AskBeforeLeave | null = null;
  return {
    hold(ask) {
      held = ask;
      return () => {
        // 그 사이 다른 함수로 바뀌었으면 건드리지 않는다.
        if (held === ask) {
          held = null;
        }
      };
    },
    isHeld: () => held !== null,
    leave(proceed) {
      if (held === null) {
        proceed();
      } else {
        held(proceed);
      }
    },
  };
}

const LeaveGuardContext = createContext<LeaveGuard | null>(null);

export function LeaveGuardProvider({
  children,
}: {
  children: React.ReactNode;
}) {
  const [guard] = useState(createLeaveGuard);
  return <LeaveGuardContext value={guard}>{children}</LeaveGuardContext>;
}

function useLeaveGuard(): LeaveGuard {
  const guard = use(LeaveGuardContext);
  if (guard === null) {
    throw new Error("LeaveGuardProvider 안쪽에서만 쓸 수 있어요");
  }
  return guard;
}

/** 나가기 전에 먼저 묻는 함수를 돌려준다. 링크가 아닌 것(로그아웃 버튼)이 쓴다. */
export function useLeave(): LeaveGuard["leave"] {
  return useLeaveGuard().leave;
}

/** held가 true인 동안, 나가려 하면 ask를 부른다. 탭을 닫거나 새로 고치면 브라우저가 묻는다. */
export function useAskBeforeLeave(held: boolean, ask: AskBeforeLeave) {
  const guard = useLeaveGuard();

  useEffect(() => (held ? guard.hold(ask) : undefined), [guard, held, ask]);

  useEffect(() => {
    if (!held) {
      return;
    }
    function onBeforeUnload(event: BeforeUnloadEvent) {
      // 문구는 브라우저가 정한다. 바꿀 수 없다.
      event.preventDefault();
    }
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => window.removeEventListener("beforeunload", onBeforeUnload);
  }, [held]);
}

/** 나가기 전에 먼저 묻는 링크. 새 탭으로 여는 것은 지금 화면이 남으므로 묻지 않는다. */
export function GuardedLink({
  href,
  ...props
}: Omit<ComponentProps<typeof Link>, "href" | "onNavigate"> & {
  href: string;
}) {
  const guard = useLeaveGuard();
  const router = useRouter();

  return (
    <Link
      {...props}
      href={href}
      // 화면 안에서 옮겨 갈 때만 불린다. 새 탭으로 열 때는 불리지 않는다.
      onNavigate={(event) => {
        if (guard.isHeld()) {
          event.preventDefault();
          guard.leave(() => router.push(href));
        }
      }}
    />
  );
}
