import { afterEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createMemoryRouter, RouterProvider } from "react-router";
import { routes } from "../router";
import { formatScanInput, isCompleteCashierCode, parseScanInput } from "../scan";

const staff = { id: "s1", email: "staff@mana.local", firstName: "Sol", role: "STAFF", mustChangePassword: false };
const scanSession = {
  scanSessionId: "0193-sesion",
  method: "QR",
  expiresAt: new Date(Date.now() + 5 * 60 * 1000).toISOString(),
  member: { id: "0193-ana", firstName: "Ana", lastName: "Pérez", memberNumber: 10234, emailVerified: false },
  points: { balance: 140 },
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

function stubBff(scan: () => Response) {
  const fetchMock = vi.fn<(input: RequestInfo | URL, init?: RequestInit) => Promise<Response>>((input) => {
    const url = typeof input === "string" ? input : input.toString();
    if (url === "/bff/session") return Promise.resolve(json({ user: staff, csrfToken: "csrf-1" }));
    if (url === "/bff/api/scan-sessions") return Promise.resolve(scan());
    return Promise.resolve(new Response("", { status: 404 }));
  });
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

function renderCaja() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={createMemoryRouter(routes, { initialEntries: ["/caja"] })} />
    </QueryClientProvider>,
  );
}

describe("Caja", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("el lector USB tipea el QR y Enter: abre la sesión y muestra la ficha", async () => {
    const fetchMock = stubBff(() => json(scanSession, 201));
    renderCaja();

    const input = await screen.findByLabelText("Escaneá el QR del socio o tipeá su código de caja");
    fireEvent.change(input, { target: { value: "CAFE1:0193-ana:482913" } });
    fireEvent.submit(input);

    expect(await screen.findByRole("heading", { name: "Ana Pérez" })).toBeInTheDocument();
    expect(screen.getByTestId("points-balance")).toHaveTextContent("140");
    expect(screen.getByText("Email sin verificar")).toBeInTheDocument();
    expect(screen.getByTestId("scan-timer")).toHaveTextContent(/Sesión: [45]:\d\d/);
    const call = fetchMock.mock.calls.find(([url]) => url === "/bff/api/scan-sessions");
    expect(JSON.parse(String(call?.[1]?.body))).toEqual({ code: "CAFE1:0193-ana:482913" });
    expect(new Headers(call?.[1]?.headers).get("X-CSRF-Token")).toBe("csrf-1");
  });

  it("el código de caja se agrupa de a 4 y se envía solo al completar el octavo dígito", async () => {
    const fetchMock = stubBff(() => json({ ...scanSession, method: "CODE" }, 201));
    renderCaja();

    const input = await screen.findByLabelText("Escaneá el QR del socio o tipeá su código de caja");
    fireEvent.change(input, { target: { value: "48291" } });
    expect(input).toHaveValue("4829 1");
    expect(fetchMock.mock.calls.some(([url]) => url === "/bff/api/scan-sessions")).toBe(false);
    fireEvent.change(input, { target: { value: "4829 1307" } });

    expect(await screen.findByText("Código de caja")).toBeInTheDocument();
    const call = fetchMock.mock.calls.find(([url]) => url === "/bff/api/scan-sessions");
    expect(JSON.parse(String(call?.[1]?.body))).toEqual({ code: "48291307" });
  });

  it("el número de socio no busca: pide el código de caja", async () => {
    const fetchMock = stubBff(() => json(scanSession, 201));
    renderCaja();

    const input = await screen.findByLabelText("Escaneá el QR del socio o tipeá su código de caja");
    fireEvent.change(input, { target: { value: "10234" } });
    fireEvent.click(screen.getByRole("button", { name: "Buscar socio" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("el número de socio no sirve");
    expect(fetchMock.mock.calls.some(([url]) => url === "/bff/api/scan-sessions")).toBe(false);
  });

  it("con el ingreso por código bloqueado avisa cuántos minutos faltan", async () => {
    stubBff(() =>
      new Response(JSON.stringify({ title: "Demasiados intentos. Probá de nuevo en un rato.", status: 429, code: "RATE_LIMITED" }), {
        status: 429,
        headers: { "Content-Type": "application/problem+json", "Retry-After": "250" },
      }),
    );
    renderCaja();

    const input = await screen.findByLabelText("Escaneá el QR del socio o tipeá su código de caja");
    fireEvent.change(input, { target: { value: "00000000" } });

    expect(await screen.findByRole("alert")).toHaveTextContent("Probá de nuevo en 5 min o escaneá el QR");
  });

  it("muestra el mensaje del backend si el código venció", async () => {
    stubBff(() =>
      new Response(
        JSON.stringify({ title: "El código venció. Pedile al socio que muestre el código nuevo.", status: 422, code: "MEMBER_CODE_EXPIRED" }),
        { status: 422, headers: { "Content-Type": "application/problem+json" } },
      ),
    );
    renderCaja();

    const input = await screen.findByLabelText("Escaneá el QR del socio o tipeá su código de caja");
    fireEvent.change(input, { target: { value: "CAFE1:0193-ana:000000" } });
    fireEvent.submit(input);

    expect(await screen.findByRole("alert")).toHaveTextContent("El código venció.");
  });

  it("parseScanInput distingue QR, código de caja, número de socio y basura", () => {
    expect(parseScanInput("cafe1:abc:123456")).toEqual({ code: "cafe1:abc:123456" });
    expect(parseScanInput(" 4829 1307 ")).toEqual({ code: "48291307" });
    expect(parseScanInput("4829-1307")).toEqual({ code: "48291307" });
    expect(parseScanInput("10234")).toBeNull();
    expect(parseScanInput("482913071")).toBeNull();
    expect(parseScanInput("https://manacafe.com")).toBeNull();
  });

  it("formatScanInput agrupa dígitos y no toca lo que tipea el lector", () => {
    expect(formatScanInput("48291307")).toBe("4829 1307");
    expect(formatScanInput("4829 13079")).toBe("4829 1307");
    expect(formatScanInput("482")).toBe("482");
    expect(formatScanInput("CAFE1:abc")).toBe("CAFE1:abc");
    expect(isCompleteCashierCode("4829 1307")).toBe(true);
    expect(isCompleteCashierCode("4829 130")).toBe(false);
  });
});
