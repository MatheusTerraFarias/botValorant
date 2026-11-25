import "server-only";
import { chamar as chamarSb } from "./supabase";

export type Conta = {
  id: string;
  nome: string;
  ativo: boolean;
  status: "novo" | "ok" | "expirado" | "erro";
  status_msg: string | null;
  ultimo_envio: string | null;
};

const chamar = (query: string, init: Parameters<typeof chamarSb>[2] = {}) =>
  chamarSb("contas", query, init);

const filtroId = (id: string) => `?id=eq.${encodeURIComponent(id)}`;

export async function listarContas(): Promise<Conta[]> {
  const res = await chamar(
    "?select=id,nome,ativo,status,status_msg,ultimo_envio&order=criado_em.asc",
  );
  return (await res.json()) as Conta[];
}

export async function adicionarConta(nome: string, ssid: string): Promise<void> {
  await chamar("", { method: "POST", body: { nome, ssid }, minimal: true });
}

export async function trocarCookie(id: string, ssid: string): Promise<void> {
  await chamar(filtroId(id), {
    method: "PATCH",
    body: { ssid, status: "novo", status_msg: null },
    minimal: true,
  });
}

export async function alternarAtivo(id: string, ativo: boolean): Promise<void> {
  await chamar(filtroId(id), { method: "PATCH", body: { ativo }, minimal: true });
}

export async function removerConta(id: string): Promise<void> {
  await chamar(filtroId(id), { method: "DELETE" });
}
