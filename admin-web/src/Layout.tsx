import { Navigate, Outlet } from "react-router";
import { useLogout, useSession } from "./session";
import { strings } from "./strings";

/**
 * Layout protegido (SCRUM-60): sin sesión lleva al login. Mientras el staff tenga que cambiar la contraseña
 * (AUTH-R22) no muestra el panel; la pantalla de cambio llega en SCRUM-62.
 */
export function Layout() {
  const session = useSession();
  const logoutMutation = useLogout();

  if (session.isPending) return <p className="layout__status">{strings.loading}</p>;
  if (session.isError) return <p className="layout__status" role="alert">{strings.sessionError}</p>;
  if (!session.data) return <Navigate to="/login" replace />;

  const { user, csrfToken } = session.data;
  return (
    <div className="layout">
      <header className="layout__header">
        <span>{strings.appTitle}</span>
        <span className="layout__user">
          <span data-testid="staff-name">
            {user.firstName} · {strings.roles[user.role]}
          </span>
          <button type="button" onClick={() => logoutMutation.mutate(csrfToken)} disabled={logoutMutation.isPending}>
            {strings.logout}
          </button>
        </span>
      </header>
      <main className="layout__main">
        {user.mustChangePassword ? (
          <section>
            <h1>{strings.mustChangePasswordTitle}</h1>
            <p>{strings.mustChangePasswordBody}</p>
          </section>
        ) : (
          <Outlet />
        )}
      </main>
    </div>
  );
}
