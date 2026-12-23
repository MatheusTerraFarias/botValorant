import "server-only";
import { normalizarCodigo, usarConvite, ligarConviteConta } from "./convites";
import {
  inserirContaApp,
  assumirConta,
  contaPorChave,
  atualizarSsidDaMesmaConta,
  assumirContaPorPuuid,
  inserirContaPuuid,
  contasEsperando,
  decidirConta,
  pedirEntrada,
} from "./contas";
import { entrarNaRiot } from "./riot";
import { gerarChaveApp, hashChave } from "./chave-app";
import { normalizarSsid } from "./ssid";
import { historicoDaConta } from "./historico";
import { grupoDoBot, partidasDoMembro } from "./grupo";
import { MUITAS, dentroDoLimite } from "./limite";
import { aprovar } from "./sessao-site";
import { criarPedidoPush, pedidoPushRecente, registrarDispositivo } from "./push";

export type Resposta = { status: number; corpo: object };

const INVALIDO: Resposta = { status: 400, corpo: { erro: "dados inválidos" } };
const CONVITE_INVALIDO: Resposta = { status: 403, corpo: { erro: "convite inválido" } };
const LOGIN_INVALIDO: Resposta = { status: 403, corpo: { erro: "login inválido" } };
const RIOT_FORA: Resposta = { status: 503, corpo: { erro: "tente de novo" } };
const NAO_ENCONTRADA: Resposta = { status: 404, corpo: { erro: "conta não encontrada" } };
const FALHA: Resposta = { status: 500, corpo: { erro: "tente de novo" } };

function campo(entrada: unknown, nome: string): string | null {
  if (typeof entrada !== "object" || entrada === null) return null;
  const v = (entrada as Record<string, unknown>)[nome];
  return typeof v === "string" ? v : null;
}

function lerSsid(entrada: unknown): string | null {
  const bruto = campo(entrada, "ssid");
  if (bruto === null) return null;
  const ssid = normalizarSsid(bruto);
  return ssid ? ssid : null;
}

function lerChave(entrada: unknown): string | null {
  const c = campo(entrada, "chave");
  return c !== null && c.length >= 20 && c.length <= 100 ? c : null;
}

// Loga só o tipo do erro: a mensagem pode conter ssid, chave ou código.
function falha(e: unknown): Resposta {
  console.error("app-api: erro inesperado", e instanceof Error ? e.name : typeof e);
  return FALHA;
}

export async function conectar(entrada: unknown): Promise<Resposta> {
  const bruto = campo(entrada, "codigo");
  const codigo = bruto === null ? null : normalizarCodigo(bruto);
  const ssid = lerSsid(entrada);
  if (!codigo || !ssid) return INVALIDO;
  try {
    const convite = await usarConvite(codigo);
    if (!convite) return CONVITE_INVALIDO;
    const { chave, hash } = gerarChaveApp();
    if (convite.conta_id) {
      if (!(await assumirConta(convite.conta_id, ssid, hash))) return CONVITE_INVALIDO;
    } else {
      const id = await inserirContaApp(convite.nome, ssid, hash);
      await ligarConviteConta(codigo, id);
    }
    return { status: 200, corpo: { nome: convite.nome, chave } };
  } catch (e) {
    return falha(e);
  }
}

/** Login livre: o servidor valida o ssid na Riot e acha (ou cria) a conta pelo puuid. */
export async function entrar(entrada: unknown): Promise<Resposta> {
  const ssid = lerSsid(entrada);
  if (!ssid) return INVALIDO;
  try {
    const riot = await entrarNaRiot(ssid);
    if (riot.tipo === "invalido") return LOGIN_INVALIDO;
    if (riot.tipo === "fora") return RIOT_FORA;
    const { chave, hash } = gerarChaveApp();
    let nome = await assumirContaPorPuuid(riot.puuid, riot.ssid, hash);
    if (nome === null) {
      const novo = riot.nome ?? "Jogador";
      // Outro pedido pode ter criado a conta agora (unique do puuid): relê e assume.
      nome = (await inserirContaPuuid(novo, riot.puuid, riot.ssid, hash))
        ? novo
        : await assumirContaPorPuuid(riot.puuid, riot.ssid, hash);
    }
    if (nome === null) return FALHA;
    return { status: 200, corpo: { nome, chave } };
  } catch (e) {
    return falha(e);
  }
}

/**
 * Reconectar: o ssid novo tem de ser da mesma conta Riot da chave. A Riot diz o puuid;
 * o PATCH só pega a linha da chave com puuid vazio (preenche) ou igual.
 */
export async function atualizar(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  const ssid = lerSsid(entrada);
  if (!chave || !ssid) return INVALIDO;
  try {
    const riot = await entrarNaRiot(ssid);
    if (riot.tipo === "invalido") return LOGIN_INVALIDO;
    if (riot.tipo === "fora") return RIOT_FORA;
    const hash = hashChave(chave);
    const r = await atualizarSsidDaMesmaConta(hash, riot.puuid, riot.ssid);
    if (r.tipo === "ok") return { status: 200, corpo: { nome: r.nome } };
    // Nada mudou: chave desconhecida (404) ou conta Riot diferente (403).
    const conta = await contaPorChave(hash);
    if (!conta) return NAO_ENCONTRADA;
    return { status: 403, corpo: { erro: "outra conta Riot", nome: conta.nome } };
  } catch (e) {
    return falha(e);
  }
}

/** Quem aprova a entrada na Galera: as mesmas contas que podem avisar o grupo, enquanto ativas. */
const administra = (c: { ativo: boolean; pode_notificar: boolean }) => c.ativo && c.pode_notificar === true;

export async function estado(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  if (!chave) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    return {
      status: 200,
      corpo: {
        nome: conta.nome, status: conta.status, ativo: conta.ativo, pediu: conta.esperando, podeNotificar: conta.pode_notificar === true,
        ...(administra(conta) && { esperando: await contasEsperando() }),
      },
    };
  } catch (e) {
    return falha(e);
  }
}

const TOKEN_PUSH = /^[A-Za-z0-9_:\-.]{20,4096}$/;
const SEM_PERMISSAO: Resposta = { status: 403, corpo: { erro: "sem permissão" } };
const AGUARDE: Resposta = { status: 429, corpo: { erro: "aguarde um minuto" } };

/** O app registra o token de notificação do celular (chamado a cada abertura; só atualiza). */
export async function dispositivo(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  const token = campo(entrada, "token");
  if (!chave || token === null || !TOKEN_PUSH.test(token)) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    await registrarDispositivo(token, conta.id);
    return { status: 200, corpo: { ok: true } };
  } catch (e) {
    return falha(e);
  }
}

/**
 * O botão "Avisar atualização": só contas com permissão (conferida aqui, no servidor). Cria o pedido que o bot
 * empurra para todos os celulares em até um minuto; um segundo pedido no mesmo minuto é recusado.
 */
export async function avisarAtualizacao(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  if (!chave) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    if (conta.pode_notificar !== true) return SEM_PERMISSAO;
    if (await pedidoPushRecente("atualizacao", 60)) return AGUARDE;
    await criarPedidoPush("atualizacao", conta.id);
    return { status: 200, corpo: { ok: true } };
  } catch (e) {
    return falha(e);
  }
}

export async function historico(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  if (!chave) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    return { status: 200, corpo: { dias: await historicoDaConta(conta.id) } };
  } catch (e) {
    return falha(e);
  }
}

const INATIVA: Resposta = { status: 403, corpo: { erro: "conta inativa" } };

export async function grupo(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  if (!chave) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    if (!conta.ativo) return INATIVA;
    const membros = (await grupoDoBot()).map((m) => ({ ...m, voce: m.id === conta.id }));
    return { status: 200, corpo: { membros } };
  } catch (e) {
    return falha(e);
  }
}

const CODIGO_VENCIDO: Resposta = { status: 410, corpo: { erro: "código vencido" } };

/** O app aprova a entrada no site: liga o código do QR à conta da chave. */
export async function loginSite(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  const codigo = normalizarCodigo(campo(entrada, "codigo") ?? "");
  if (!chave || !codigo) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    if (!conta.ativo) return INATIVA;
    if (!(await dentroDoLimite(`codigo-site:${conta.id}`, 10, 600))) return { status: 429, corpo: { erro: MUITAS } };
    return (await aprovar(codigo, conta.id)) ? { status: 200, corpo: { ok: true } } : CODIGO_VENCIDO;
  } catch (e) {
    return falha(e);
  }
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** O botão "Pedir para entrar" da Galera: avisa quem administra. Quem foi recusado pode insistir, mas pouco. */
export async function pedirParaEntrar(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  if (!chave) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    if (!conta.ativo && !conta.esperando) {
      if (!(await dentroDoLimite(`pedir-galera:${conta.id}`, 2, 86400))) return { status: 429, corpo: { erro: MUITAS } };
      // O aviso é extra: sem ele, o pedido ainda aparece para quem administra ao abrir o app.
      if (await pedirEntrada(conta.id)) await criarPedidoPush("conta_nova", conta.id).catch(falha);
    }
    return { status: 200, corpo: { ok: true } };
  } catch (e) {
    return falha(e);
  }
}

/** Aprova ou recusa quem pediu para entrar. `ok: false` = o outro administrador já decidiu. */
export async function decidirContaNova(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  const alvo = campo(entrada, "conta");
  const decisao = campo(entrada, "decisao");
  if (!chave || alvo === null || !UUID.test(alvo) || (decisao !== "aprovar" && decisao !== "recusar")) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    if (!administra(conta)) return SEM_PERMISSAO;
    return { status: 200, corpo: { ok: await decidirConta(alvo, decisao === "aprovar") } };
  } catch (e) {
    return falha(e);
  }
}

/** `dias` opcional (padrão 30), inteiro entre 1 e 120. */
function lerDias(entrada: unknown): number {
  const v = (entrada as Record<string, unknown>).dias;
  return typeof v === "number" && Number.isFinite(v) ? Math.min(120, Math.max(1, Math.floor(v))) : 30;
}

export async function partidasMembro(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  const alvo = campo(entrada, "conta");
  if (!chave || alvo === null || !UUID.test(alvo)) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    if (!conta.ativo) return INATIVA;
    const partidas = await partidasDoMembro(alvo, conta.id, lerDias(entrada));
    return partidas === null ? NAO_ENCONTRADA : { status: 200, corpo: { partidas } };
  } catch (e) {
    return falha(e);
  }
}
