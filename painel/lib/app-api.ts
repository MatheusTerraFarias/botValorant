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
import { CONVITE_INVALIDO as CONVITE_VELHO, apagarGalera, conviteDe, criarGalera, daGalera, entrarNaGalera, galerasDaConta, nomeDeGalera, passarGalera, removerDaGalera, sairDaGalera, trocarCodigo } from "./galeras";
import { MUITAS, dentroDoLimite } from "./limite";
import { chat as acaoDoChat, resumoDosChats } from "./chat";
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
    const [galeras, chats] = await Promise.all([galerasDaConta(conta.id), resumoDosChats(conta.id)]);
    return {
      status: 200,
      corpo: {
        nome: conta.nome, status: conta.status, ativo: conta.ativo, pediu: conta.esperando, podeNotificar: conta.pode_notificar === true,
        galeras, chats,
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
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** `galera` do pedido: undefined = a principal; null = veio torta. */
function lerGalera(entrada: unknown): string | undefined | null {
  if ((entrada as Record<string, unknown>).galera === undefined) return undefined;
  const g = campo(entrada, "galera");
  return g !== null && UUID.test(g) ? g : null;
}

export async function grupo(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  if (!chave) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    const galera = lerGalera(entrada);
    if (galera === null) return INVALIDO;
    const ids = galera && (await daGalera(galera, conta.id));
    if (galera ? !ids : !conta.ativo) return INATIVA;
    const membros = (await grupoDoBot(undefined, undefined, ids || undefined)).map((m) => ({ ...m, voce: m.id === conta.id }));
    return { status: 200, corpo: { membros } };
  } catch (e) {
    return falha(e);
  }
}

const recusado = (erro: string): Resposta => ({ status: 409, corpo: { erro } });

/** Tudo o que se faz com uma galera própria. Recusa de regra = 409 com o texto pronto para mostrar. */
export async function galera(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  if (!chave) return INVALIDO;
  const acao = campo(entrada, "acao");
  const id = lerGalera(entrada);
  try {
    const conta = await contaPorChave(hashChave(chave));
    if (!conta) return NAO_ENCONTRADA;
    if (acao === "criar") {
      const nome = nomeDeGalera(campo(entrada, "nome"));
      if (!nome) return recusado("O nome precisa ter de 3 a 24 letras.");
      if (!(await dentroDoLimite(`galera-criar:${conta.id}`, 10, 86400))) return { status: 429, corpo: { erro: MUITAS } };
      const r = await criarGalera(conta.id, nome);
      return "recusa" in r ? recusado(r.recusa) : { status: 200, corpo: r };
    }
    if (acao === "ver" || acao === "entrar") {
      const codigo = normalizarCodigo(campo(entrada, "codigo") ?? "");
      if (!codigo) return recusado("O código tem 8 letras e números.");
      if (!(await dentroDoLimite(`galera-codigo:${conta.id}`, 10, 600))) return { status: 429, corpo: { erro: MUITAS } };
      if (acao === "ver") {
        const convite = await conviteDe(codigo, conta.id);
        return convite ? { status: 200, corpo: convite } : recusado(CONVITE_VELHO);
      }
      const r = await entrarNaGalera(conta.id, codigo);
      return "recusa" in r ? recusado(r.recusa) : { status: 200, corpo: r };
    }
    if (!id) return INVALIDO;
    if (acao === "sair") return (await sairDaGalera(id, conta.id)) ? { status: 200, corpo: { ok: true } } : recusado("Quem criou a galera não pode sair, só apagar.");
    if (acao === "apagar") return (await apagarGalera(id, conta.id)) ? { status: 200, corpo: { ok: true } } : SEM_PERMISSAO;
    if (acao === "trocar") {
      const codigo = await trocarCodigo(id, conta.id);
      return codigo ? { status: 200, corpo: { codigo } } : SEM_PERMISSAO;
    }
    if (acao === "remover" || acao === "passar") {
      const alvo = campo(entrada, "conta");
      if (alvo === null || !UUID.test(alvo) || alvo.toLowerCase() === conta.id) return INVALIDO;
      if (acao === "passar") {
        const recusa = await passarGalera(id, conta.id, alvo);
        return recusa === null ? { status: 200, corpo: { ok: true } } : recusa === "nao_e_dona" ? SEM_PERMISSAO : recusado(recusa);
      }
      const codigo = await removerDaGalera(id, conta.id, alvo);
      return codigo ? { status: 200, corpo: { codigo } } : SEM_PERMISSAO;
    }
    return INVALIDO;
  } catch (e) {
    return falha(e);
  }
}

/** Ler, enviar, apagar e silenciar no chat das galeras. */
export async function chat(entrada: unknown): Promise<Resposta> {
  const chave = lerChave(entrada);
  if (!chave) return INVALIDO;
  try {
    const conta = await contaPorChave(hashChave(chave));
    return conta ? await acaoDoChat(conta.id, entrada) : NAO_ENCONTRADA;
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
    if (!conta.ativo && !(await galerasDaConta(conta.id)).length) return INATIVA;
    if (!(await dentroDoLimite(`codigo-site:${conta.id}`, 10, 600))) return { status: 429, corpo: { erro: MUITAS } };
    return (await aprovar(codigo, conta.id)) ? { status: 200, corpo: { ok: true } } : CODIGO_VENCIDO;
  } catch (e) {
    return falha(e);
  }
}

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
    const galera = lerGalera(entrada);
    if (galera === null) return INVALIDO;
    let quemPede = conta.id;
    if (galera) {
      const ids = await daGalera(galera, conta.id);
      if (!ids) return INATIVA;
      if (!ids.includes(alvo.toLowerCase())) return NAO_ENCONTRADA;
      quemPede = alvo; // os dois estão nesta galera: vale como se a pessoa visse as próprias partidas
    } else if (!conta.ativo && alvo !== conta.id) return INATIVA;
    const partidas = await partidasDoMembro(alvo, quemPede, lerDias(entrada));
    return partidas === null ? NAO_ENCONTRADA : { status: 200, corpo: { partidas } };
  } catch (e) {
    return falha(e);
  }
}
