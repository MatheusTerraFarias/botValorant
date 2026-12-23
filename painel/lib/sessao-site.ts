import "server-only";
import { chamar } from "./supabase";
import { gerarChaveApp, hashChave } from "./chave-app";
import { gerarCodigo } from "./convites";

export const COOKIE_SITE = "conta_site";
/** Visitante (sem conta no HavenHub): o próprio token da Riot, que dura 1 h. Nunca vai para o banco. */
export const COOKIE_RIOT = "visita_riot";
export const VALIDADE_VISITA_MS = 55 * 60_000;
export const VALIDADE_PEDIDO_MS = 3 * 60_000;
export const VALIDADE_SESSAO_MS = 30 * 86_400_000;

export type ContaSite = { id: string; nome: string; ativo: boolean; puuid: string | null };

const TABELA = "sessoes_site";
const em = (ms: number) => new Date(Date.now() + ms).toISOString();
const agora = () => encodeURIComponent(new Date().toISOString());

/**
 * Pedido de entrada: o navegador fica com o segredo (cookie) e o QR mostra o código.
 * A mesma linha vira a sessão quando o app aprova.
 */
export async function criarPedido(): Promise<{ segredo: string; codigo: string }> {
  await chamar(TABELA, `?expira_em=lt.${agora()}`, { method: "DELETE", minimal: true });
  const { chave: segredo, hash } = gerarChaveApp();
  const codigo = gerarCodigo();
  await chamar(TABELA, "", {
    method: "POST",
    body: { hash, codigo, expira_em: em(VALIDADE_PEDIDO_MS) },
    minimal: true,
  });
  return { segredo, codigo };
}

/** Quem provou na Riot que é dono da conta entra direto, sem código. Devolve o segredo do cookie. */
export async function criarSessao(contaId: string): Promise<string> {
  const { chave: segredo, hash } = gerarChaveApp();
  await chamar(TABELA, "", {
    method: "POST",
    body: { hash, conta_id: contaId, expira_em: em(VALIDADE_SESSAO_MS) },
    minimal: true,
  });
  return segredo;
}

/** O app aprovou: liga o pedido à conta e queima o código. false = vencido ou já usado. */
export async function aprovar(codigo: string, contaId: string): Promise<boolean> {
  const res = await chamar(
    TABELA,
    `?codigo=eq.${encodeURIComponent(codigo)}&conta_id=is.null&expira_em=gt.${agora()}&select=hash`,
    {
      method: "PATCH",
      body: { conta_id: contaId, codigo: null, expira_em: em(VALIDADE_SESSAO_MS) },
      representation: true,
    },
  );
  return ((await res.json()) as unknown[]).length > 0;
}

/** Conta da sessão; null se venceu, não foi aprovada ou a conta não está na principal nem em galera nenhuma. */
export async function contaDaSessao(segredo: string | undefined): Promise<ContaSite | null> {
  if (!segredo || !/^[A-Za-z0-9_-]{43}$/.test(segredo)) return null;
  const res = await chamar(
    TABELA,
    `?hash=eq.${hashChave(segredo)}&expira_em=gt.${agora()}&select=contas(id,nome,ativo,puuid,galera_membros(galera_id))`,
  );
  const conta = ((await res.json()) as { contas: (ContaSite & { galera_membros: unknown[] }) | null }[])[0]?.contas;
  if (!conta) return null;
  const { galera_membros, ...resto } = conta;
  return resto.ativo || galera_membros.length ? resto : null;
}

/** Sai do site em todos os navegadores; o app no celular continua conectado. */
export async function encerrarTodas(contaId: string): Promise<void> {
  await chamar(TABELA, `?conta_id=eq.${encodeURIComponent(contaId)}`, { method: "DELETE", minimal: true });
}

export async function encerrar(segredo: string): Promise<void> {
  await chamar(TABELA, `?hash=eq.${hashChave(segredo)}`, { method: "DELETE", minimal: true });
}
