"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { AlertIcon, SpinnerIcon } from "@/components/icons";
import { login } from "@/lib/api";
import { AFTER_LOGIN_PATH } from "@/lib/routes";

/**
 * 폼의 상태.
 * - rejected: 이메일 또는 비밀번호가 맞지 않았다.
 * - failed: 연결 실패나 서버 오류로 로그인하지 못했다.
 */
type Status = "idle" | "submitting" | "rejected" | "failed";

type FieldErrors = { email?: string; password?: string };

const FORM_MESSAGE: Record<"rejected" | "failed", string> = {
  // 이메일과 비밀번호 중 어느 쪽이 틀렸는지 구분하지 않는다.
  rejected: "이메일 또는 비밀번호가 맞지 않아요.",
  failed: "잠깐 문제가 생겼어요. 다시 시도해 주세요.",
};

/** 골뱅이 앞뒤에 글자가 있고, 뒤쪽에 점이 있는지만 본다. 실제로 있는 주소인지는 백엔드가 안다. */
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** 보내기 전에 입력을 확인한다. 고칠 것이 없으면 빈 객체를 돌려준다. */
function validate(email: string, password: string): FieldErrors {
  const errors: FieldErrors = {};
  if (email === "") {
    errors.email = "이메일을 입력해 주세요.";
  } else if (!EMAIL_PATTERN.test(email)) {
    errors.email = "이메일 형식이 아니에요.";
  }
  if (password === "") {
    errors.password = "비밀번호를 입력해 주세요.";
  }
  return errors;
}

const LABEL_CLASS = "text-small font-semibold";
const INPUT_CLASS =
  "min-h-11 w-full rounded-md border border-line-strong bg-surface px-4 text-body text-ink disabled:border-line disabled:bg-surface-sunken disabled:text-ink-muted aria-invalid:border-2 aria-invalid:border-danger";

/** 입력란 아래의 오류 문구. 색만 바꾸지 않고 아이콘과 문구를 함께 둔다. */
function FieldError({ id, message }: { id: string; message: string }) {
  return (
    <p id={id} className="flex items-center gap-1 text-small text-danger">
      <AlertIcon />
      {message}
    </p>
  );
}

/*
 * 로그인 폼. 이메일, 비밀번호, 로그인 버튼만 있다.
 * 입력을 확인하고 브라우저에서 백엔드로 보내야 해서 클라이언트 컴포넌트다.
 */
export function LoginForm() {
  const router = useRouter();
  const [status, setStatus] = useState<Status>("idle");
  const [errors, setErrors] = useState<FieldErrors>({});
  const emailRef = useRef<HTMLInputElement>(null);
  const passwordRef = useRef<HTMLInputElement>(null);
  /*
   * 보내는 중인지. 상태(status)는 화면이 다시 그려진 뒤에야 바뀌어서,
   * 그 사이에 엔터와 클릭이 겹치면 요청이 두 번 나갈 수 있다. 바로 바뀌는 값으로 한 번 더 막는다.
   */
  const sending = useRef(false);
  /** 보내기 직전에 포커스가 있던 곳. 보내는 동안 입력과 버튼을 쓸 수 없게 하면 포커스가 사라진다. */
  const focusBeforeSend = useRef<HTMLElement | null>(null);

  const submitting = status === "submitting";

  // 실패해서 입력과 버튼을 다시 쓸 수 있게 되면 포커스를 원래 자리로 돌려놓는다.
  useEffect(() => {
    if (status === "rejected" || status === "failed") {
      focusBeforeSend.current?.focus();
      focusBeforeSend.current = null;
    }
  }, [status]);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (sending.current) {
      return;
    }

    const form = new FormData(event.currentTarget);
    // 이메일의 앞뒤 공백은 백엔드도 지운다. 비밀번호는 공백도 글자로 보므로 그대로 둔다.
    const email = String(form.get("email") ?? "").trim();
    const password = String(form.get("password") ?? "");

    const found = validate(email, password);
    setErrors(found);
    if (found.email !== undefined || found.password !== undefined) {
      setStatus("idle");
      // 고칠 첫 입력란으로 간다. 화면 낭독기는 그 입력란의 오류 문구를 함께 읽는다.
      (found.email !== undefined ? emailRef : passwordRef).current?.focus();
      return;
    }

    sending.current = true;
    focusBeforeSend.current =
      document.activeElement instanceof HTMLElement
        ? document.activeElement
        : null;
    setStatus("submitting");

    const result = await login(email, password);
    if (result.ok) {
      // 화면이 바뀔 때까지 "처리 중" 그대로 둔다. 다시 누를 수 있게 풀지 않는다.
      router.replace(AFTER_LOGIN_PATH);
      return;
    }
    sending.current = false;
    setStatus(result.reason);
  }

  /** 입력을 고치기 시작하면 그 입력란의 오류 표시를 지운다. */
  function clearError(field: keyof FieldErrors) {
    if (errors[field] !== undefined) {
      setErrors((current) => ({ ...current, [field]: undefined }));
    }
  }

  return (
    // noValidate: 브라우저의 기본 말풍선 대신 입력란 아래에 직접 알린다.
    <form noValidate onSubmit={handleSubmit} className="flex flex-col gap-4">
      {(status === "rejected" || status === "failed") && (
        <p
          role="alert"
          className="flex items-start gap-2 rounded-md border border-danger bg-surface px-4 py-2 text-small text-danger"
        >
          {/* 문구가 두 줄이 되어도 아이콘이 첫 줄 가운데에 오도록 한 줄 높이의 칸에 넣는다. */}
          <span className="flex h-lh items-center">
            <AlertIcon />
          </span>
          {FORM_MESSAGE[status]}
        </p>
      )}

      <div className="flex flex-col gap-1">
        <label htmlFor="login-email" className={LABEL_CLASS}>
          이메일
        </label>
        <input
          ref={emailRef}
          id="login-email"
          name="email"
          type="email"
          autoComplete="username"
          disabled={submitting}
          aria-invalid={errors.email !== undefined}
          aria-describedby={
            errors.email !== undefined ? "login-email-error" : undefined
          }
          onChange={() => clearError("email")}
          className={INPUT_CLASS}
        />
        {errors.email !== undefined && (
          <FieldError id="login-email-error" message={errors.email} />
        )}
      </div>

      <div className="flex flex-col gap-1">
        <label htmlFor="login-password" className={LABEL_CLASS}>
          비밀번호
        </label>
        <input
          ref={passwordRef}
          id="login-password"
          name="password"
          type="password"
          autoComplete="current-password"
          disabled={submitting}
          aria-invalid={errors.password !== undefined}
          aria-describedby={
            errors.password !== undefined ? "login-password-error" : undefined
          }
          onChange={() => clearError("password")}
          className={INPUT_CLASS}
        />
        {errors.password !== undefined && (
          <FieldError id="login-password-error" message={errors.password} />
        )}
      </div>

      <button
        type="submit"
        disabled={submitting}
        aria-busy={submitting}
        className="flex min-h-11 w-full items-center justify-center gap-2 rounded-pill border border-bean-deep bg-bean px-6 text-small font-bold text-on-bean disabled:border-line disabled:bg-surface-sunken disabled:font-semibold disabled:text-ink-muted"
      >
        {submitting ? (
          <>
            <SpinnerIcon />
            로그인하고 있어요
          </>
        ) : (
          "로그인"
        )}
      </button>
    </form>
  );
}
