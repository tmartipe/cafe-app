import { Outlet } from "react-router";
import { strings } from "./strings";

/** Layout base. El layout protegido con el staff logueado llega en SCRUM-60. */
export function Layout() {
  return (
    <div className="layout">
      <header className="layout__header">{strings.appTitle}</header>
      <main className="layout__main">
        <Outlet />
      </main>
    </div>
  );
}
