import "server-only";
import { createHmac } from "node:crypto";
import { chamar } from "./supabase";

export const MUITAS = "Muitas tentativas. Espere alguns minutos e tente de novo.";

/** Conta mais uma tentativa de [chave]; false quando passou de [limite] na janela. */
export async function dentroDoLimite(chave: string, limite: number, janelaS: number): Promise<boolean> {
  try {
    const res = await chamar("rpc/contar_tentativa", "", { method: "POST", body: { p_chave: chave, p_janela_s: janelaS } });
    return ((await res.json()) as number) <= limite;
  } catch (e) {
    // Banco fora do ar não pode trancar todo mundo para fora.
    console.error("limite: não deu para contar", e instanceof Error ? e.message : typeof e);
    return true;
  }
}

/** O mesmo limite por conexão. O IP não é guardado: só um HMAC dele. */
export function ipDentroDoLimite(h: Headers, acao: string, limite: number, janelaS = 600): Promise<boolean> {
  const ip = h.get("x-real-ip") ?? "local"; // a Vercel sobrescreve este cabeçalho: quem chama não escolhe
  // No IPv6 cada casa recebe um bloco /64 inteiro: conta o bloco, não o endereço.
  const origem = ip.includes(":") && !ip.includes(".") ? ip.split("::")[0].split(":").slice(0, 4).join(":") : ip;
  const quem = createHmac("sha256", process.env.PAINEL_SEGREDO ?? "").update(origem).digest("hex").slice(0, 32);
  return dentroDoLimite(`${acao}:${quem}`, limite, janelaS);
}
