import "server-only";
import { randomInt } from "node:crypto";
import { chamar as chamarSb } from "./supabase";

export type Convite = { codigo: string; nome: string; expira_em: string; conta_id: string | null };

const ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
const VALIDADE_MS = 7 * 24 * 3600_000;

const chamar = (query: string, init: Parameters<typeof chamarSb>[2] = {}) =>
  chamarSb("convites", query, init);

const filtroCodigo = (codigo: string) => `codigo=eq.${encodeURIComponent(codigo)}`;

export function gerarCodigo(): string {
  let c = "";
  for (let i = 0; i < 8; i++) c += ALFABETO[randomInt(ALFABETO.length)];
  return c;
}

export function formatarCodigo(c: string): string {
  return `${c.slice(0, 4)}-${c.slice(4)}`;
}

export function normalizarCodigo(entrada: string): string | null {
  const c = entrada.toUpperCase().replace(/[\s-]/g, "");
  return new RegExp(`^[${ALFABETO}]{8}$`).test(c) ? c : null;
}

export async function criarConvite(nome: string, contaId: string | null): Promise<string> {
  const codigo = gerarCodigo();
  const expira_em = new Date(Date.now() + VALIDADE_MS).toISOString();
  await chamar("", {
    method: "POST",
    body: { codigo, nome, expira_em, conta_id: contaId },
    minimal: true,
  });
  return codigo;
}

export async function listarConvitesPendentes(): Promise<Convite[]> {
  const agora = encodeURIComponent(new Date().toISOString());
  const res = await chamar(
    `?select=codigo,nome,expira_em,conta_id&usado_em=is.null&expira_em=gt.${agora}&order=criado_em.desc`,
  );
  return (await res.json()) as Convite[];
}

export async function apagarConvite(codigo: string): Promise<void> {
  await chamar(`?${filtroCodigo(codigo)}`, { method: "DELETE", minimal: true });
}

export async function usarConvite(codigo: string): Promise<Convite | null> {
  const agora = new Date().toISOString();
  const res = await chamar(
    `?${filtroCodigo(codigo)}&usado_em=is.null&expira_em=gt.${encodeURIComponent(agora)}&select=codigo,nome,expira_em,conta_id`,
    { method: "PATCH", body: { usado_em: agora }, representation: true },
  );
  const linhas = (await res.json()) as Convite[];
  return linhas[0] ?? null;
}

export async function ligarConviteConta(codigo: string, contaId: string): Promise<void> {
  await chamar(`?${filtroCodigo(codigo)}`, {
    method: "PATCH",
    body: { conta_id: contaId },
    minimal: true,
  });
}
