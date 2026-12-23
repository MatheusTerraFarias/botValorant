import "server-only";
import { cache } from "react";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { abrirVisita } from "./riot-cliente";
import { COOKIE_RIOT, COOKIE_SITE, type ContaSite, contaDaSessao } from "./sessao-site";

/** Conta de quem entrou no site (ou a visita, para quem não tem conta); uma consulta por página. */
export const contaAtual = cache(async (): Promise<ContaSite | null> => {
  const jarra = await cookies();
  const conta = await contaDaSessao(jarra.get(COOKIE_SITE)?.value);
  if (conta) return conta;
  const token = jarra.get(COOKIE_RIOT)?.value;
  const visita = token ? await abrirVisita(token) : null;
  return visita && { ...visita, ativo: false };
});

export async function exigirConta(): Promise<ContaSite> {
  return (await contaAtual()) ?? redirect("/entrar");
}
