import { createHash, createHmac, timingSafeEqual } from "node:crypto";

export const NOME_COOKIE = "sessao";
export const VALIDADE_MS = 30 * 24 * 60 * 60 * 1000;
export const SEGREDO_MIN = 32;

function assinar(exp: string, segredo: string): string {
  return createHmac("sha256", segredo).update(exp).digest("hex");
}

export function criarToken(segredo: string, agora = Date.now()): string {
  const exp = String(agora + VALIDADE_MS);
  return `${exp}.${assinar(exp, segredo)}`;
}

export function tokenValido(
  token: string | undefined,
  segredo: string,
  agora = Date.now(),
): boolean {
  if (!token || !segredo) return false;
  const partes = token.split(".");
  if (partes.length !== 2) return false;
  const [exp, sig] = partes;
  if (!/^\d+$/.test(exp) || !/^[0-9a-f]{64}$/.test(sig)) return false;
  const esperado = Buffer.from(assinar(exp, segredo), "hex");
  const recebido = Buffer.from(sig, "hex");
  if (esperado.length !== recebido.length) return false;
  if (!timingSafeEqual(esperado, recebido)) return false;
  return Number(exp) > agora;
}

export function senhaCorreta(tentativa: string, senha: string): boolean {
  const a = createHash("sha256").update(tentativa).digest();
  const b = createHash("sha256").update(senha).digest();
  return timingSafeEqual(a, b);
}

/** Configuração válida? Sem senha ou com segredo curto, o login falha fechado. */
export function configuracaoOk(
  senha: string | undefined,
  segredo: string | undefined,
): boolean {
  return !!senha && !!segredo && segredo.length >= SEGREDO_MIN;
}
