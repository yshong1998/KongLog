"use client";

import { useState, type KeyboardEvent } from "react";
import { FieldError, FieldHint, LABEL_CLASS } from "@/components/form-field";
import { CheckIcon, CloseIcon, PlusIcon } from "@/components/icons";
import type { Tag } from "@/lib/api";

/** 한 번에 추천하는 쓰던 태그의 수. 목록이 아래 입력란을 멀리 밀어내지 않게 한다. */
const MAX_SUGGESTIONS = 5;

/** 추천 목록의 항목. 쓰던 태그이거나, 입력한 이름으로 새로 만드는 것이다. */
type Option =
  | { name: string; postCount: number }
  | { name: string; isNew: true };

/** 백엔드와 같은 방법으로 이름을 다듬는다. 앞뒤 공백은 지우고 사이의 연속 공백은 하나로 줄인다. */
function cleanName(value: string): string {
  return value.trim().replace(/\s+/g, " ");
}

/** 같은 태그인지는 대소문자를 구분하지 않고 본다. */
function sameName(a: string, b: string): boolean {
  return a.toLowerCase() === b.toLowerCase();
}

/**
 * 입력한 글자로 추천 목록을 만든다.
 * 이름이 똑같은 태그, 입력한 글자로 시작하는 태그, 글이 많은 태그 순서다.
 * 똑같은 태그가 없으면 맨 아래에 새로 만들기를 둔다.
 */
function optionsFor(name: string, known: Tag[], attached: string[]): Option[] {
  if (name === "" || attached.some((tag) => sameName(tag, name))) {
    return [];
  }
  const query = name.toLowerCase();
  function rank(tag: Tag): number {
    if (sameName(tag.name, name)) {
      return 0;
    }
    return tag.name.toLowerCase().startsWith(query) ? 1 : 2;
  }
  const matches = known
    .filter(
      (tag) =>
        tag.name.toLowerCase().includes(query) && !attached.includes(tag.name),
    )
    .sort((a, b) => rank(a) - rank(b) || b.postCount - a.postCount)
    .slice(0, MAX_SUGGESTIONS);
  return matches.some((tag) => sameName(tag.name, name))
    ? matches
    : [...matches, { name, isNew: true }];
}

/*
 * 태그 입력. 붙인 태그를 보여 주고, 입력하면 쓰던 태그를 글 수와 함께 추천한다.
 *
 * - 위아래 화살표로 고르고 엔터로 붙인다. 눌러서 붙일 수도 있다. Esc를 누르면 목록이 닫힌다.
 * - 포커스는 항상 입력란에 있다. 고른 항목은 aria-activedescendant로 알린다.
 * - 이름 규칙(길이, 쉼표)은 저장할 때 백엔드가 확인한다.
 */
export function TagInput({
  id,
  tags,
  knownTags,
  disabled,
  error,
  onChange,
}: {
  /** 입력란의 id. 오류가 났을 때 부모가 이 id로 포커스를 옮긴다. */
  id: string;
  tags: string[];
  knownTags: Tag[];
  disabled: boolean;
  error: string | undefined;
  onChange: (tags: string[]) => void;
}) {
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);

  const options = optionsFor(cleanName(query), knownTags, tags);
  const listOpen = open && options.length > 0;
  const listId = `${id}-list`;
  const helpId = `${id}-help`;
  const optionId = (index: number) => `${id}-option-${index}`;

  function reset() {
    setQuery("");
    setOpen(false);
    setActive(0);
  }

  function add(name: string) {
    onChange([...tags, name]);
    reset();
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    // 한글을 조합하는 중의 엔터와 화살표는 글자를 확정하는 데 쓰인다. 여기서 받으면 조합 중인 글자가 잘못 들어간다.
    if (event.nativeEvent.isComposing) {
      return;
    }
    switch (event.key) {
      case "ArrowDown":
      case "ArrowUp": {
        if (options.length === 0) {
          return;
        }
        event.preventDefault();
        if (!listOpen) {
          setOpen(true);
          return;
        }
        const step = event.key === "ArrowDown" ? 1 : -1;
        setActive((active + step + options.length) % options.length);
        return;
      }
      case "Enter": {
        event.preventDefault();
        if (options.length === 0) {
          // 이미 붙인 태그의 이름이거나 빈칸뿐이다.
          reset();
        } else if (listOpen) {
          add(options[active].name);
        } else {
          // 무엇이 붙는지 보고 고르게 목록을 먼저 연다.
          setOpen(true);
        }
        return;
      }
      case "Escape":
        if (listOpen) {
          event.preventDefault();
          setOpen(false);
        }
    }
  }

  return (
    <div className="flex min-w-0 flex-col gap-1">
      <label htmlFor={id} className={LABEL_CLASS}>
        태그
      </label>
      {/* 붙인 태그와 입력란을 한 상자로 보이게 한다. 그래서 입력란의 포커스 표시를 상자에 그린다.
          입력란의 것은 !로 지운다. globals.css의 포커스 규칙이 Tailwind 클래스보다 우선해서 !가 없으면 남는다. */}
      <div
        className={`flex min-h-11 flex-wrap items-center gap-2 rounded-md bg-surface px-2 outline-offset-2 outline-link has-[input:focus-visible]:outline-2 ${
          error === undefined
            ? "border border-line-strong"
            : "border-2 border-danger"
        }`}
      >
        {tags.map((tag) => (
          <span
            key={tag}
            className="flex max-w-full items-center gap-1 rounded-pill bg-bean-soft pl-4 text-small"
          >
            <span className="min-w-0">{tag}</span>
            <button
              type="button"
              aria-label={`${tag} 태그 빼기`}
              disabled={disabled}
              onClick={() => {
                onChange(tags.filter((other) => other !== tag));
                // 누른 버튼이 사라진다. 포커스를 잃지 않게 입력란으로 옮긴다.
                document.getElementById(id)?.focus();
              }}
              className="flex size-11 shrink-0 items-center justify-center rounded-pill"
            >
              <CloseIcon />
            </button>
          </span>
        ))}
        <input
          id={id}
          type="text"
          role="combobox"
          autoComplete="off"
          aria-autocomplete="list"
          aria-expanded={listOpen}
          aria-controls={listOpen ? listId : undefined}
          aria-activedescendant={listOpen ? optionId(active) : undefined}
          aria-invalid={error !== undefined}
          aria-describedby={helpId}
          disabled={disabled}
          value={query}
          onChange={(event) => {
            setQuery(event.target.value);
            setOpen(true);
            setActive(0);
          }}
          onFocus={() => setOpen(true)}
          onBlur={() => setOpen(false)}
          onKeyDown={onKeyDown}
          className="min-h-11 min-w-20 flex-1 px-2 text-body focus-visible:outline-none!"
        />
      </div>
      {listOpen && (
        <ul
          id={listId}
          role="listbox"
          aria-label="태그 추천"
          // 항목을 누를 때 입력란이 포커스를 잃으면 목록이 먼저 닫혀서 눌리지 않는다.
          onMouseDown={(event) => event.preventDefault()}
          className="rounded-md border border-line bg-surface py-1"
        >
          {options.map((option, index) => {
            const selected = index === active;
            return (
              <li
                key={"isNew" in option ? "new" : `tag-${option.name}`}
                id={optionId(index)}
                role="option"
                aria-selected={selected}
                onClick={() => add(option.name)}
                // 고른 항목은 바탕색만이 아니라 굵은 글자로도 구분한다.
                className={`flex min-h-11 cursor-pointer items-center gap-2 px-4 text-small ${
                  selected ? "bg-surface-sunken font-semibold" : ""
                }`}
              >
                {"isNew" in option ? (
                  <>
                    <PlusIcon />
                    <span className="min-w-0">
                      새 태그 &quot;{option.name}&quot; 만들기
                    </span>
                  </>
                ) : (
                  <>
                    {selected && <CheckIcon />}
                    <span className="min-w-0">{option.name}</span>
                    <span className="shrink-0 font-normal text-ink-muted">
                      글 {option.postCount}개
                    </span>
                  </>
                )}
              </li>
            );
          })}
        </ul>
      )}
      {error !== undefined ? (
        <FieldError id={helpId} message={error} />
      ) : (
        <FieldHint id={helpId}>
          {/* 적어 두고 붙이지 않으면 저장할 때 빠진다. 다른 칸으로 옮겨 가도 남아 있으면 알린다. */}
          {!open && options.length > 0
            ? "아직 붙지 않았어요. 엔터를 누르거나 목록에서 골라 주세요."
            : "쓰던 태그가 있으면 먼저 보여 줘요."}
        </FieldHint>
      )}
    </div>
  );
}
