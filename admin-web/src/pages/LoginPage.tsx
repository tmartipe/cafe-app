import { useState, type FormEvent } from "react";
import { Navigate } from "react-router";
import { ApiError } from "../api";
import logoAzul from "../assets/brand/logo-azul-sin-fondo.png";
import { useLogin, useSession } from "../session";
import { strings } from "../strings";

function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === "AUTH_INVALID_CREDENTIALS" || error.code === "VALIDATION_FAILED") return strings.loginInvalidCredentials;
    if (error.code === "RATE_LIMITED") return strings.loginRateLimited;
    if (error.code === "AUTH_ACCOUNT_DISABLED") return strings.loginDisabled;
  }
  return strings.loginNetwork;
}

/** Login del staff (SCRUM-60, AUTH-R21). Con una sesión válida va directo al panel. */
export function LoginPage() {
  const session = useSession();
  const loginMutation = useLogin();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");

  if (session.data) return <Navigate to="/" replace />;

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (loginMutation.isPending) return;
    loginMutation.mutate({ email: email.trim(), password }, { onError: () => setPassword("") });
  };

  return (
    <main className="login">
      <form className="login__card" onSubmit={submit} noValidate>
        <img className="login__logo" src={logoAzul} alt={strings.appTitle} />
        <h1>{strings.loginTitle}</h1>
        <p>{strings.loginSubtitle}</p>
        <label>
          {strings.loginEmail}
          <input
            type="email"
            autoComplete="username"
            required
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />
        </label>
        <label>
          {strings.loginPassword}
          <input
            type="password"
            autoComplete="current-password"
            required
            value={password}
            onChange={(event) => setPassword(event.target.value)}
          />
        </label>
        {loginMutation.isError && (
          <p role="alert" className="login__error">
            {errorMessage(loginMutation.error)}
          </p>
        )}
        <button type="submit" disabled={loginMutation.isPending || email.trim() === "" || password === ""}>
          {loginMutation.isPending ? strings.loginSubmitting : strings.loginSubmit}
        </button>
      </form>
    </main>
  );
}
