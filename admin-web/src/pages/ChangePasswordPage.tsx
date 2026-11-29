import { useState, type FormEvent } from "react";
import { ApiError } from "../api";
import { useChangePassword } from "../session";
import { strings } from "../strings";

const MIN = 8;
const MAX = 128;

function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === "AUTH_CURRENT_PASSWORD_INVALID") return strings.currentPasswordInvalid;
    if (error.code === "AUTH_PASSWORD_REUSED") return strings.passwordReused;
    if (error.code === "VALIDATION_FAILED") return strings.passwordTooShort;
    if (error.code === "RATE_LIMITED") return strings.loginRateLimited;
  }
  return strings.loginNetwork;
}

/** Cambio de contraseña obligatorio (SCRUM-62, AUTH-R22). Al guardar, la sesión sigue y aparece el panel. */
export function ChangePasswordPage({ csrfToken }: { csrfToken: string }) {
  const mutation = useChangePassword();
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [confirm, setConfirm] = useState("");
  const [localError, setLocalError] = useState<string | null>(null);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (mutation.isPending) return;
    if (next.length < MIN || next.length > MAX) return setLocalError(strings.passwordTooShort);
    if (next !== confirm) return setLocalError(strings.passwordMismatch);
    setLocalError(null);
    mutation.mutate({ csrfToken, currentPassword: current, newPassword: next }, { onError: () => setCurrent("") });
  };

  const error = localError ?? (mutation.isError ? errorMessage(mutation.error) : null);

  return (
    <form className="login__card" onSubmit={submit} noValidate>
      <h1>{strings.mustChangePasswordTitle}</h1>
      <p>{strings.mustChangePasswordBody}</p>
      <label>
        {strings.currentPassword}
        <input type="password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} />
      </label>
      <label>
        {strings.newPassword}
        <input type="password" autoComplete="new-password" value={next} onChange={(e) => setNext(e.target.value)} />
        <small>{strings.newPasswordHint}</small>
      </label>
      <label>
        {strings.confirmPassword}
        <input type="password" autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />
      </label>
      {error && (
        <p role="alert" className="login__error">
          {error}
        </p>
      )}
      <button type="submit" disabled={mutation.isPending || current === "" || next === "" || confirm === ""}>
        {mutation.isPending ? strings.changePasswordSubmitting : strings.changePasswordSubmit}
      </button>
    </form>
  );
}
