import { useEffect, useRef, useState, type FormEvent } from "react";
import { useMutation } from "@tanstack/react-query";
import { ApiError, openScanSession, type ScanSession } from "../api";
import { useSession } from "../session";
import { strings } from "../strings";
import { CameraScanner, isCameraScanSupported } from "./CameraScanner";
import { formatScanInput, isCompleteCashierCode, parseScanInput } from "../scan";

function useSecondsLeft(expiresAt: string | undefined): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (!expiresAt) return;
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [expiresAt]);
  return expiresAt ? Math.max(0, Math.ceil((Date.parse(expiresAt) - now) / 1000)) : 0;
}

function formatCountdown(seconds: number): string {
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
}

/** Mensaje de un rechazo: el título del backend, salvo el bloqueo por códigos incorrectos (PTS-NF4). */
function scanErrorMessage(error: unknown): string {
  if (!(error instanceof ApiError) || error.status === 0) return strings.loginNetwork;
  if (error.status === 429 && error.retryAfterSeconds) {
    return strings.cajaLockedOut(Math.max(1, Math.ceil(error.retryAfterSeconds / 60)));
  }
  return error.message;
}

/**
 * Caja (SCRUM-73, SCRUM-76, PTS-R3–R5c): el campo queda enfocado para el lector USB (tipea el QR y Enter); también se
 * puede escanear con la cámara o tipear el código de caja de 8 dígitos que muestra la app, que se envía solo al
 * completar el octavo dígito. El número de socio no sirve para identificar. Muestra la ficha del socio y cuánto le
 * queda a la sesión.
 */
export function CajaPage() {
  const session = useSession();
  const csrfToken = session.data?.csrfToken ?? "";
  const [input, setInput] = useState("");
  const [invalid, setInvalid] = useState(false);
  const [camera, setCamera] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);
  const scan = useMutation({ mutationFn: (body: { code: string }) => openScanSession(csrfToken, body) });
  const scanSession = scan.data;
  const secondsLeft = useSecondsLeft(scanSession?.expiresAt);
  const expired = scanSession !== undefined && secondsLeft === 0;

  const submit = (raw: string) => {
    const parsed = parseScanInput(raw);
    setInvalid(parsed === null);
    if (parsed) scan.mutate(parsed);
    setInput("");
  };

  const onSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!scan.isPending && input.trim() !== "") submit(input);
  };

  const reset = () => {
    scan.reset();
    setInvalid(false);
    inputRef.current?.focus();
  };

  return (
    <section className="caja">
      <h1>{strings.cajaTitle}</h1>
      <form className="caja__scan" onSubmit={onSubmit}>
        <label>
          {strings.cajaInputLabel}
          <input
            ref={inputRef}
            autoFocus
            autoComplete="off"
            value={input}
            placeholder={strings.cajaInputPlaceholder}
            onChange={(event) => {
              const value = formatScanInput(event.target.value);
              if (isCompleteCashierCode(value) && !scan.isPending) submit(value);
              else setInput(value);
            }}
          />
        </label>
        <div className="caja__actions">
          <button type="submit" disabled={scan.isPending || input.trim() === ""}>
            {scan.isPending ? strings.cajaSearching : strings.cajaSearch}
          </button>
          {isCameraScanSupported() && (
            <button type="button" className="secondary" onClick={() => setCamera((open) => !open)}>
              {camera ? strings.cajaCameraClose : strings.cajaCameraOpen}
            </button>
          )}
        </div>
      </form>

      {camera && (
        <CameraScanner
          onCode={(code) => {
            setCamera(false);
            submit(code);
          }}
        />
      )}

      {invalid && (
        <p role="alert" className="login__error">
          {strings.cajaInvalidInput}
        </p>
      )}
      {scan.isError && (
        <p role="alert" className="login__error">
          {scanErrorMessage(scan.error)}
        </p>
      )}

      {scanSession && <MemberCard scanSession={scanSession} secondsLeft={secondsLeft} expired={expired} onReset={reset} />}
    </section>
  );
}

function MemberCard({
  scanSession,
  secondsLeft,
  expired,
  onReset,
}: {
  scanSession: ScanSession;
  secondsLeft: number;
  expired: boolean;
  onReset: () => void;
}) {
  const { member, points } = scanSession;
  const name = [member.firstName, member.lastName].filter(Boolean).join(" ");
  return (
    <article className={`caja__member${expired ? " caja__member--expired" : ""}`} aria-label={strings.cajaMemberCard}>
      <header>
        <div>
          <h2>{name}</h2>
          <p>
            {strings.cajaMemberNumber} {member.memberNumber}
            {scanSession.method === "CODE" && <span className="caja__tag">{strings.cajaByCode}</span>}
            {!member.emailVerified && <span className="caja__tag caja__tag--warn">{strings.cajaEmailNotVerified}</span>}
          </p>
        </div>
        <p className="caja__timer" data-testid="scan-timer">
          {expired ? strings.cajaExpired : `${strings.cajaSessionLeft} ${formatCountdown(secondsLeft)}`}
        </p>
      </header>
      <dl className="caja__balances">
        <div>
          <dt>{strings.cajaPoints}</dt>
          <dd data-testid="points-balance">{points.balance}</dd>
        </div>
      </dl>
      <button type="button" onClick={onReset}>
        {strings.cajaNewScan}
      </button>
    </article>
  );
}
