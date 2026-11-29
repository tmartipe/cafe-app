import { afterEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createMemoryRouter, RouterProvider } from "react-router";
import { routes } from "../router";

const user = { id: "0193", email: "admin@mana.local", firstName: "Ana", role: "MANAGER", mustChangePassword: false };
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
const problem = (code: string, status: number) =>
  new Response(JSON.stringify({ type: "about:blank", title: code, status, code }), {
    status,
    headers: { "Content-Type": "application/problem+json" },
  });

/** BFF falso: cada URL responde con su handler; las demás, 404. */
function stubBff(handlers: Record<string, () => Response>) {
  const fetchMock = vi.fn<(input: RequestInfo | URL, init?: RequestInit) => Promise<Response>>((input) => {
    const url = typeof input === "string" ? input : input.toString();
    const handler = handlers[url];
    return Promise.resolve(handler ? handler() : new Response("", { status: 404 }));
  });
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return router;
}

describe("login del staff", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("sin sesión, el panel redirige al login", async () => {
    stubBff({ "/bff/session": () => problem("AUTH_UNAUTHENTICATED", 401) });

    const router = renderAt("/");

    expect(await screen.findByRole("heading", { name: "Iniciá sesión" })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/login");
  });

  it("con email y contraseña correctos entra al panel y muestra el staff", async () => {
    let loggedIn = false;
    const fetchMock = stubBff({
      "/bff/session": () => (loggedIn ? json({ user, csrfToken: "csrf-1" }) : problem("AUTH_UNAUTHENTICATED", 401)),
      "/bff/login": () => {
        loggedIn = true;
        return json({ user, csrfToken: "csrf-1" });
      },
      "/bff/health": () => json({ status: "UP" }),
    });
    const router = renderAt("/login");

    fireEvent.change(await screen.findByLabelText("Email"), { target: { value: " admin@mana.local " } });
    fireEvent.change(screen.getByLabelText("Contraseña"), { target: { value: "la-correcta" } });
    fireEvent.click(screen.getByRole("button", { name: "Iniciar sesión" }));

    expect(await screen.findByTestId("staff-name")).toHaveTextContent("Ana");
    expect(screen.getByText("Encargado")).toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/");
    const loginCall = fetchMock.mock.calls.find(([url]) => url === "/bff/login");
    expect(JSON.parse(String(loginCall?.[1]?.body))).toEqual({ email: "admin@mana.local", password: "la-correcta" });
  });

  it("muestra el error del BFF y no deja la contraseña escrita", async () => {
    stubBff({
      "/bff/session": () => problem("AUTH_UNAUTHENTICATED", 401),
      "/bff/login": () => problem("AUTH_INVALID_CREDENTIALS", 401),
    });
    renderAt("/login");

    fireEvent.change(await screen.findByLabelText("Email"), { target: { value: "admin@mana.local" } });
    fireEvent.change(screen.getByLabelText("Contraseña"), { target: { value: "otra" } });
    fireEvent.click(screen.getByRole("button", { name: "Iniciar sesión" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("El email o la contraseña no son correctos.");
    expect(screen.getByLabelText("Contraseña")).toHaveValue("");
  });

  it("AUTH-R24: cerrar sesión manda el CSRF y vuelve al login", async () => {
    let loggedIn = true;
    const fetchMock = stubBff({
      "/bff/session": () => (loggedIn ? json({ user, csrfToken: "csrf-1" }) : problem("AUTH_UNAUTHENTICATED", 401)),
      "/bff/logout": () => {
        loggedIn = false;
        return new Response(null, { status: 204 });
      },
      "/bff/health": () => json({ status: "UP" }),
    });
    const router = renderAt("/");

    fireEvent.click(await screen.findByRole("button", { name: "Cerrar sesión" }));

    await waitFor(() => expect(router.state.location.pathname).toBe("/login"));
    const logoutCall = fetchMock.mock.calls.find(([url]) => url === "/bff/logout");
    expect(new Headers(logoutCall?.[1]?.headers).get("X-CSRF-Token")).toBe("csrf-1");
  });

  it("AUTH-R22: con 'debe cambiar la contraseña' solo muestra el cambio; al guardar aparece el panel", async () => {
    const fetchMock = stubBff({
      "/bff/session": () => json({ user: { ...user, mustChangePassword: true }, csrfToken: "csrf-1" }),
      "/bff/password/change": () => json({ user }),
      "/bff/health": () => json({ status: "UP" }),
    });
    renderAt("/");

    expect(await screen.findByRole("heading", { name: "Elegí una contraseña nueva" })).toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Hola Maná" })).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText("Contraseña actual"), { target: { value: "cambiar-en-el-primer-login" } });
    fireEvent.change(screen.getByLabelText(/^Contraseña nueva/), { target: { value: "una-nueva-larga" } });
    fireEvent.change(screen.getByLabelText("Repetí la contraseña nueva"), { target: { value: "otra-distinta" } });
    fireEvent.click(screen.getByRole("button", { name: "Guardar contraseña" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Las contraseñas nuevas no coinciden.");

    fireEvent.change(screen.getByLabelText("Repetí la contraseña nueva"), { target: { value: "una-nueva-larga" } });
    fireEvent.click(screen.getByRole("button", { name: "Guardar contraseña" }));

    expect(await screen.findByRole("heading", { name: "Hola Maná" })).toBeInTheDocument();
    const call = fetchMock.mock.calls.find(([url]) => url === "/bff/password/change");
    expect(new Headers(call?.[1]?.headers).get("X-CSRF-Token")).toBe("csrf-1");
    expect(JSON.parse(String(call?.[1]?.body))).toEqual({
      currentPassword: "cambiar-en-el-primer-login",
      newPassword: "una-nueva-larga",
    });
  });

  it("muestra el error si la contraseña actual no es correcta", async () => {
    stubBff({
      "/bff/session": () => json({ user: { ...user, mustChangePassword: true }, csrfToken: "csrf-1" }),
      "/bff/password/change": () => problem("AUTH_CURRENT_PASSWORD_INVALID", 422),
    });
    renderAt("/");

    fireEvent.change(await screen.findByLabelText("Contraseña actual"), { target: { value: "otra" } });
    fireEvent.change(screen.getByLabelText(/^Contraseña nueva/), { target: { value: "una-nueva-larga" } });
    fireEvent.change(screen.getByLabelText("Repetí la contraseña nueva"), { target: { value: "una-nueva-larga" } });
    fireEvent.click(screen.getByRole("button", { name: "Guardar contraseña" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("La contraseña actual no es correcta.");
  });
});
