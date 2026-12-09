"use client";

import Link from "next/link";
import {
  useEffect,
  useId,
  useRef,
  useState,
  type FocusEvent,
  type KeyboardEvent,
  type RefObject,
} from "react";
import { MoreIcon } from "@/components/icons";

/** 메뉴의 항목. 줄 전체가 누르는 자리라서 표의 동작과 달리 밑줄을 긋지 않는다. */
const ITEM =
  "flex min-h-11 items-center px-4 text-left text-small font-semibold focus-visible:-outline-offset-2";

function itemsOf(menu: RefObject<HTMLDivElement | null>): HTMLElement[] {
  return Array.from(
    menu.current?.querySelectorAll<HTMLElement>('[role="menuitem"]') ?? [],
  );
}

/*
 * 좁은 화면의 글 카드에 있는 "동작 더 보기" 버튼과, 누르면 버튼 아래에 뜨는 메뉴.
 * 수정, 게시(게시된 글이면 게시 취소), 삭제가 표와 같은 순서로 들어 있다.
 *
 * - 바깥을 누르거나 Esc를 누르면 닫힌다. 다른 글의 버튼을 누르는 것도 바깥을 누르는 것이라 한 번에 하나만 열린다.
 * - 열리면 첫 항목으로 포커스가 간다. 위아래 화살표, Home, End로 항목을 옮긴다.
 * - 열려 있는지 기억하고 키보드와 바깥 누르기를 받아야 해서 클라이언트 컴포넌트다.
 */
export function PostActionsMenu({
  title,
  editHref,
  published,
  locked,
  onTogglePublish,
  onDelete,
}: {
  /** 글 제목. 버튼과 메뉴의 이름에 넣어, 어느 글의 동작인지 화면 낭독기가 읽게 한다. */
  title: string;
  editHref: string;
  published: boolean;
  /** 다른 동작을 처리하는 중인지. 그동안 누른 것은 부모가 받지 않는다. */
  locked: boolean;
  onTogglePublish: () => void;
  onDelete: () => void;
}) {
  const [open, setOpen] = useState(false);
  const wrapperRef = useRef<HTMLDivElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);
  const menuRef = useRef<HTMLDivElement>(null);
  const menuId = useId();

  // 열리면 첫 항목으로 포커스를 옮긴다.
  useEffect(() => {
    if (open) {
      itemsOf(menuRef)[0]?.focus();
    }
  }, [open]);

  // 열려 있는 동안 바깥을 누르면 닫는다.
  useEffect(() => {
    if (!open) {
      return;
    }
    function onPointerDown(event: PointerEvent) {
      if (!wrapperRef.current?.contains(event.target as Node)) {
        setOpen(false);
      }
    }
    document.addEventListener("pointerdown", onPointerDown);
    return () => document.removeEventListener("pointerdown", onPointerDown);
  }, [open]);

  /** 닫고 포커스를 버튼으로 돌려놓는다. */
  function closeToButton() {
    setOpen(false);
    buttonRef.current?.focus();
  }

  /**
   * 항목을 골랐을 때. 메뉴를 닫고 포커스를 버튼에 둔 다음에 동작을 넘긴다.
   * 이어서 확인 창이 뜨면, 창이 닫힐 때 포커스가 이 버튼으로 돌아온다. 항목은 메뉴와 함께 사라져서 돌아올 자리가 못 된다.
   */
  function choose(action: () => void) {
    closeToButton();
    action();
  }

  function onKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (!open) {
      return;
    }
    if (event.key === "Escape") {
      event.preventDefault();
      closeToButton();
      return;
    }
    const items = itemsOf(menuRef);
    const current = items.indexOf(document.activeElement as HTMLElement);
    let next: number;
    switch (event.key) {
      case "ArrowDown":
        next = (current + 1) % items.length;
        break;
      case "ArrowUp":
        next = (current - 1 + items.length) % items.length;
        break;
      case "Home":
        next = 0;
        break;
      case "End":
        next = items.length - 1;
        break;
      default:
        return;
    }
    // 화살표로 화면이 함께 움직이지 않게 한다.
    event.preventDefault();
    items[next]?.focus();
  }

  /**
   * Tab으로 포커스가 메뉴 밖으로 나가면 닫는다.
   * 옮겨 간 곳을 알 수 없을 때(relatedTarget이 없을 때)는 닫지 않는다. 버튼을 눌러도 버튼에 포커스가 가지 않는 브라우저가 있어서,
   * 여기서 닫으면 열린 메뉴의 버튼을 다시 눌렀을 때 닫혔다가 바로 다시 열린다. 바깥을 누른 경우는 위의 pointerdown이 닫는다.
   */
  function onBlur(event: FocusEvent<HTMLDivElement>) {
    const to = event.relatedTarget;
    if (to instanceof Node && !event.currentTarget.contains(to)) {
      setOpen(false);
    }
  }

  return (
    <div
      ref={wrapperRef}
      onKeyDown={onKeyDown}
      onBlur={onBlur}
      className="relative shrink-0"
    >
      <button
        ref={buttonRef}
        type="button"
        aria-label={`${title} 동작 더 보기`}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        onClick={() => setOpen((value) => !value)}
        // 열려 있다는 것을 바탕색만이 아니라 테두리로도 알린다.
        className={`flex size-11 items-center justify-center rounded-pill ${
          open ? "border border-line-strong bg-surface-sunken" : ""
        }`}
      >
        <MoreIcon />
      </button>

      {open && (
        <div
          ref={menuRef}
          id={menuId}
          role="menu"
          aria-label={`${title} 동작`}
          className="absolute top-full right-0 z-1 mt-1 flex min-w-menu flex-col rounded-md border border-line bg-surface py-1"
        >
          {/* 글마다 에디터를 미리 받아 두지 않는다(prefetch). */}
          <Link
            role="menuitem"
            tabIndex={-1}
            href={editHref}
            prefetch={false}
            onClick={() => setOpen(false)}
            className={ITEM}
          >
            수정
          </Link>
          <button
            type="button"
            role="menuitem"
            tabIndex={-1}
            aria-disabled={locked}
            onClick={() => choose(onTogglePublish)}
            className={ITEM}
          >
            {published ? "게시 취소" : "게시"}
          </button>
          <button
            type="button"
            role="menuitem"
            tabIndex={-1}
            aria-disabled={locked}
            onClick={() => choose(onDelete)}
            className={`${ITEM} text-danger`}
          >
            삭제
          </button>
        </div>
      )}
    </div>
  );
}
