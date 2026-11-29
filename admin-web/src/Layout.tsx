import { NavLink, Navigate, Outlet } from "react-router";
import logoBlanco from "./assets/brand/logo-blanco-sin-fondo.png";
import { ChangePasswordPage } from "./pages/ChangePasswordPage";
import { useLogout, useSession } from "./session";
import { strings } from "./strings";

/**
 * Layout protegido (SCRUM-60): sin sesión lleva al login. Mientras el staff tenga que cambiar la contraseña
 * (AUTH-R22) solo muestra esa pantalla (SCRUM-62).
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
        <div className="layout__brand">
          <img className="layout__logo" src={logoBlanco} alt={strings.appTitle} />
          {!user.mustChangePassword && (
            <nav className="layout__nav">
              <NavLink to="/" end>
                {strings.navHome}
              </NavLink>
              <NavLink to="/caja">{strings.navCaja}</NavLink>
            </nav>
          )}
        </div>
        <span className="layout__user">
          <span data-testid="staff-name">{user.firstName}</span>
          <span className="layout__role">{strings.roles[user.role]}</span>
          <button type="button" onClick={() => logoutMutation.mutate(csrfToken)} disabled={logoutMutation.isPending}>
            {strings.logout}
          </button>
        </span>
      </header>
      <main className="layout__main">
        {user.mustChangePassword ? <ChangePasswordPage csrfToken={csrfToken} /> : <Outlet />}
      </main>
    </div>
  );
}
