import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { changePassword, fetchSession, login, logout, type BffSessionInfo } from "./api";

export const SESSION_QUERY_KEY = ["bff-session"] as const;

/** Sesión del staff según el BFF: `null` si no hay. Se consulta al cargar el admin. */
export function useSession() {
  return useQuery({ queryKey: SESSION_QUERY_KEY, queryFn: fetchSession, retry: false, staleTime: 60_000 });
}

export function useLogin() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ email, password }: { email: string; password: string }) => login(email, password),
    onSuccess: (session) => client.setQueryData<BffSessionInfo | null>(SESSION_QUERY_KEY, session),
  });
}

export function useLogout() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (csrfToken: string) => logout(csrfToken),
    // Aunque el BFF falle, el navegador sale: la cookie se borra al vencer o en el próximo login.
    onSettled: () => {
      client.setQueryData<BffSessionInfo | null>(SESSION_QUERY_KEY, null);
      client.removeQueries({ predicate: (query) => query.queryKey[0] !== SESSION_QUERY_KEY[0] });
    },
  });
}

export function useChangePassword() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (input: { csrfToken: string; currentPassword: string; newPassword: string }) =>
      changePassword(input.csrfToken, input.currentPassword, input.newPassword),
    onSuccess: (user) =>
      client.setQueryData<BffSessionInfo | null>(SESSION_QUERY_KEY, (current) => (current ? { ...current, user } : current)),
  });
}
