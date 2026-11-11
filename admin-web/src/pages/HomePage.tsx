import { useQuery } from "@tanstack/react-query";
import { fetchBffHealth } from "../api";
import { strings } from "../strings";

export function HomePage() {
  const health = useQuery({ queryKey: ["bff-health"], queryFn: fetchBffHealth, retry: false });

  const status = health.isPending
    ? strings.bffStatusLoading
    : health.isError
      ? strings.bffStatusError
      : health.data.status;

  return (
    <section>
      <h1>{strings.homeTitle}</h1>
      <p>{strings.homeSubtitle}</p>
      <p>
        {strings.bffStatusLabel}: <strong data-testid="bff-status">{status}</strong>
      </p>
    </section>
  );
}
