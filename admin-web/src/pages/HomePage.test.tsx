import { describe, expect, it, vi, afterEach } from "vitest";
import { render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { HomePage } from "./HomePage";

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <HomePage />
    </QueryClientProvider>,
  );
}

describe("HomePage", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("muestra el título y el estado del BFF", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn().mockResolvedValue(new Response(JSON.stringify({ status: "UP" }), { status: 200 })),
    );

    renderPage();

    expect(screen.getByRole("heading", { name: "Hola Maná" })).toBeInTheDocument();
    expect(await screen.findByText("UP")).toBeInTheDocument();
  });

  it("avisa si el BFF no responde", async () => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response("", { status: 502 })));

    renderPage();

    expect(await screen.findByText("Sin conexión con el BFF")).toBeInTheDocument();
  });
});
