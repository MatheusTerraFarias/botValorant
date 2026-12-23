import "server-only";
import { agentes } from "./catalogo";
import { type Partida, agregar, datasDaLoja, inicioSemana, maisFrequente, ultimoElo } from "./grupo";
import { MUITAS, dentroDoLimite } from "./limite";
import { chamar } from "./supabase";

type Resposta = { status: number; corpo: object };
export type ResumoChat = { galera: string | null; naoLidas: number; silenciada: boolean };

const INVALIDO: Resposta = { status: 400, corpo: { erro: "dados inválidos" } };
const FORA: Resposta = { status: 403, corpo: { erro: "você não está nesta galera" } };
const recusa = (erro: string): Resposta => ({ status: 409, corpo: { erro } });

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const uuid = (v: unknown) => (typeof v === "string" && UUID.test(v) ? v.toLowerCase() : null);
const inteiro = (v: unknown): v is number => Number.isSafeInteger(v) && (v as number) >= 0;
const funcao = async (nome: string, body: object) => (await chamar(`rpc/${nome}`, "", { method: "POST", body })).json();
const linhas = async <T>(tabela: string, query: string) => (await (await chamar(tabela, query)).json()) as T[];

/** O texto limpo (até 300 letras) ou null. Invisíveis não passam, fora o que junta emojis compostos (família, tom de pele). */
export function textoDaMensagem(v: unknown): string | null {
  if (typeof v !== "string") return null;
  const texto = v.replace(/\r\n?/g, "\n").trim().replace(/\n{3,}/g, "\n\n");
  const semJuncao = texto.replace(/(?<=[\p{Extended_Pictographic}\p{Emoji_Modifier}\uFE0F])\u200D(?=\p{Extended_Pictographic})/gu, "");
  if (!texto || [...texto].length > 300 || /[\p{Cf}\p{Co}\p{Cs}]|(?!\n)\p{Cc}/u.test(semJuncao)) return null;
  return texto;
}

/** As skins da loja de hoje que o bot guardou; vazio se ele ainda não passou. */
export async function diariaDeHoje(conta: string): Promise<{ id: string; preco: number }[]> {
  const [loja] = await linhas<{ diaria: { id: string; preco: number }[] | null }>("historico_loja", `?conta_id=eq.${encodeURIComponent(conta)}&data=in.(${datasDaLoja().join(",")})&select=diaria&order=data.desc&limit=1`);
  return loja?.diaria ?? [];
}

/** O cartão, montado com o que está no banco: do aparelho só vem QUAL partida ou skin. A exceção é a maestria, que o banco não tem. */
async function montarCartao(conta: string, tipo: unknown, p: Record<string, unknown>): Promise<object | Resposta> {
  const da = `conta_id=eq.${encodeURIComponent(conta)}`;
  if (tipo === "partida") {
    const id = uuid(p.partida);
    if (!id) return INVALIDO;
    const [l] = await linhas<Partida>("partida_conta", `?${da}&match_id=eq.${id}&select=match_id,fila,mapa,agente,venceu,k,d,a,rr,hs_cabeca,hs_total`);
    if (!l) return recusa("Essa partida ainda não chegou ao HavenHub. Tente de novo mais tarde.");
    const hs = l.hs_total ? Math.round(((l.hs_cabeca ?? 0) * 100) / l.hs_total) : null;
    return { partida: id, fila: l.fila, mapa: l.mapa, agente: l.agente, venceu: l.venceu, k: l.k, d: l.d, a: l.a, rr: l.rr, hs };
  }
  if (tipo === "numeros") {
    const semana = inicioSemana();
    const [partidas, elo] = await Promise.all([
      linhas<Partida>("partida_conta", `?${da}&inicio=gte.${encodeURIComponent(semana.toISOString())}&select=inicio,fila,venceu,k,d,hs_cabeca,hs_total,rr`),
      ultimoElo(conta),
    ]);
    if (!partidas.length) return recusa("Você ainda não tem partidas nesta semana.");
    const n = agregar(partidas, semana);
    return { kd: n.kd, hs: n.hs, vitorias: n.vitorias, partidas: n.partidasSemana, rrSemana: n.rrSemana, tier: elo?.tier ?? null, rr: elo?.rr ?? null };
  }
  if (tipo === "loja") {
    const id = uuid(p.skin);
    if (!id) return INVALIDO;
    const skin = (await diariaDeHoje(conta)).find((s) => s.id.toLowerCase() === id);
    return skin ? { skin: id, preco: skin.preco } : recusa("Essa skin não está na sua loja de hoje no HavenHub. Se a loja acabou de virar, tente de novo daqui a pouco.");
  }
  if (tipo === "maestria") {
    const agente = uuid(p.agente);
    if (!agente || !inteiro(p.nivel) || p.nivel < 1 || p.nivel > 999 || !(await agentes())[agente]) return INVALIDO;
    return { agente, nivel: p.nivel };
  }
  return INVALIDO;
}

/** O agente que a [conta] mais joga no último ato em que jogou. É só a foto do aviso: na falha, nenhum. */
async function agenteDoAto(conta: string): Promise<string | null> {
  try {
    const ps = await linhas<{ agente: string; temporada: string }>("partida_conta", `?conta_id=eq.${encodeURIComponent(conta)}&agente=not.is.null&temporada=not.is.null&select=agente,temporada&order=inicio.desc.nullslast&limit=1000`);
    return maisFrequente(ps.filter((p) => p.temporada === ps[0].temporada).map((p) => p.agente));
  } catch (e) {
    console.error("chat: não deu para ver o agente do aviso", e instanceof Error ? e.name : typeof e);
    return null;
  }
}

/** As não lidas de cada galera, com o agente de quem falou. */
async function avisos(conta: string): Promise<object[]> {
  const galeras: { mensagens: { conta: string }[] }[] = (await funcao("avisos_chat", { p_conta: conta })) ?? [];
  const contas = [...new Set(galeras.flatMap((g) => g.mensagens.map((m) => m.conta)))];
  const agente = new Map(await Promise.all(contas.map(async (c) => [c, await agenteDoAto(c)] as const)));
  return galeras.map((g) => ({ ...g, mensagens: g.mensagens.map((m) => ({ ...m, agente: agente.get(m.conta) ?? null })) }));
}

/** Tudo o que se faz no chat de uma galera. Quem está nela é conferido no banco, dentro da mesma operação. */
export async function chat(conta: string, entrada: unknown): Promise<Resposta> {
  const p = (entrada ?? {}) as Record<string, unknown>;
  if (p.acao === "avisos") return { status: 200, corpo: { galeras: await avisos(conta) } };
  const galera = p.galera === undefined ? null : uuid(p.galera);
  if (p.galera !== undefined && !galera) return INVALIDO;
  const quem = { p_conta: conta, p_galera: galera };

  if (p.acao === "ler") {
    if ((p.depois !== undefined && !inteiro(p.depois)) || (p.antes !== undefined && !inteiro(p.antes))) return INVALIDO;
    const lido = await funcao("ler_chat", { ...quem, p_depois: p.depois ?? null, p_antes: p.antes ?? null });
    return lido ? { status: 200, corpo: lido } : FORA;
  }
  if (p.acao === "enviar") {
    const chave = uuid(p.envio);
    if (!chave || (p.responde !== undefined && !inteiro(p.responde))) return INVALIDO;
    if (!(await dentroDoLimite(`chat:${conta}`, 10, 30))) return { status: 429, corpo: { erro: MUITAS } };
    const tipo = p.tipo ?? "texto";
    const texto = tipo === "texto" ? textoDaMensagem(p.texto) : null;
    if (tipo === "texto" && !texto) return recusa("A mensagem precisa ter de 1 a 300 letras, sem caracteres invisíveis.");
    const cartao = tipo === "texto" ? null : await montarCartao(conta, tipo, p);
    if (cartao && "status" in cartao) return cartao as Resposta;
    const id = await funcao("enviar_mensagem", { ...quem, p_chave: chave, p_tipo: tipo, p_texto: texto, p_cartao: cartao, p_responde: p.responde ?? null });
    return id ? { status: 200, corpo: { id } } : FORA;
  }
  if (p.acao === "apagar") {
    if (!inteiro(p.id)) return INVALIDO;
    return { status: 200, corpo: { ok: await funcao("apagar_mensagem", { ...quem, p_id: p.id }) } };
  }
  if (p.acao === "silenciar" || p.acao === "ouvir") {
    return (await funcao("silenciar_chat", { ...quem, p_sim: p.acao === "silenciar" })) ? { status: 200, corpo: { ok: true } } : FORA;
  }
  return INVALIDO;
}

/** Não lidas de cada galera. O chat fora do ar não pode derrubar o resto do app: na falha, nenhuma. */
export async function resumoDosChats(conta: string): Promise<ResumoChat[]> {
  try {
    return (await funcao("resumo_chats", { p_conta: conta })) ?? [];
  } catch (e) {
    console.error("chat: não deu para contar as não lidas", e instanceof Error ? e.name : typeof e);
    return [];
  }
}
