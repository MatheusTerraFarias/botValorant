import "server-only";
import { cache } from "react";
import { agentes, atoAtual, atos, cards, mapas, tiers } from "../catalogo";
import { daGalera, galerasDaConta } from "../galeras";
import { type Membro, grupoDoBot, partidasDoMembro } from "../grupo";
import { LoginExpirado, RiotHttp, type SessaoRiot, comSessao, ehVisita, riotGet, riotNomes } from "../riot-cliente";
import { type JogadorVisto, doServidor, juntar, quemJogou } from "./agregacoes";
import type { ContaSite } from "../sessao-site";
import { type Elo, parseElo } from "./elo";
import { lista, txt } from "./json";
import { type Ficha, type PartidaStat, type Placar, parseFichas, parseHistorico, parsePartida, parseRr, semNome } from "./partidas";

export type Falha = "login" | "riot";
export const falhaDe = (e: unknown): Falha => (e instanceof LoginExpirado ? "login" : "riot");

export const DIAS_SERVIDOR = 120;
const PAGINA = 20;
const LIMITE_ATO = 300;

/** Roda [f] em todos, no máximo [n] por vez (a Riot limita rajadas). */
async function emLotes<T, R>(xs: T[], n: number, f: (x: T) => Promise<R>): Promise<R[]> {
  const saida: R[] = [];
  for (let i = 0; i < xs.length; i += n) saida.push(...(await Promise.all(xs.slice(i, i + n).map(f))));
  return saida;
}

/** Partida terminada não muda: guarda as já lidas na memória do servidor. */
const lidas = new Map<string, PartidaStat>();

/** Partida → card e elo de quem jogou, para os banners de Jogadores. */
const fichas = new Map<string, Ficha[]>();
function guardarFichas(id: string, f: Ficha[]): Ficha[] {
  if (fichas.size > 2000) fichas.clear();
  fichas.set(id, f);
  return f;
}

async function lerStat(s: SessaoRiot, id: string, puuid = s.puuid): Promise<PartidaStat> {
  const chave = `${puuid}:${id}`;
  const pronta = lidas.get(chave);
  if (pronta) return pronta;
  const [json, ms, as] = await Promise.all([riotGet(s, `match-details/v1/matches/${id}`), mapas(), agentes()]);
  const stat = { ...parsePartida(json, puuid, ms, as).stat, id };
  guardarFichas(id, parseFichas(json));
  if (lidas.size > 1000) lidas.clear();
  lidas.set(chave, stat);
  return stat;
}

const comRr = (p: PartidaStat, rr: Record<string, number>): PartidaStat =>
  p.fila.toLowerCase() === "competitive" ? { ...p, rr: rr[p.id] ?? null } : p;

/** Lê as partidas [ids]; as que falharem ficam de fora. 429 e login vencido sobem. */
export async function lerPartidas(contaId: string, ids: string[], puuid?: string): Promise<PartidaStat[]> {
  const r = await emLotes(ids, 3, (id) =>
    comSessao(contaId, (s) => lerStat(s, id, puuid)).catch((e) => {
      if (e instanceof LoginExpirado || (e instanceof RiotHttp && e.codigo === 429)) throw e;
      return null;
    }));
  return r.filter((p) => p !== null);
}

const caminhoRr = (puuid: string, i: number) =>
  `mmr/v1/players/${puuid}/competitiveupdates?startIndex=${i}&endIndex=${i + PAGINA}&queue=competitive`;

export const doServidorTudo = cache(async (contaId: string): Promise<PartidaStat[]> =>
  ehVisita(contaId) ? [] : ((await partidasDoMembro(contaId, contaId, DIAS_SERVIDOR)) ?? []).map(doServidor));

/** Quem está na galera aberta (null = a principal), do maior elo ao menor; vazio se a pessoa não está nela. */
export const grupo = cache(async (conta: ContaSite, galera: string | null): Promise<Membro[]> => {
  if (galera === null) return conta.ativo ? grupoDoBot() : [];
  const ids = await daGalera(galera, conta.id);
  return ids ? grupoDoBot(undefined, undefined, ids) : [];
});

/** Todo mundo das galeras da pessoa, sem repetir. */
export async function conhecidos(conta: ContaSite): Promise<Membro[]> {
  const todas = [null, ...(await galerasDaConta(conta.id)).map((g) => g.id)];
  const membros = (await Promise.all(todas.map((g) => grupo(conta, g)))).flat();
  return [...new Map(membros.map((m) => [m.id, m])).values()];
}

/** Últimas partidas na Riot (10, ou 20 de um modo) juntas com as que o bot guardou. */
export const partidasDe = cache(async (contaId: string, modo: string | null) => {
  const servidor = doServidorTudo(contaId);
  try {
    const fila = modo === "personalizadas" ? "custom" : modo;
    const [hist, rr] = await Promise.all([
      comSessao(contaId, (s) =>
        riotGet(s, `match-history/v1/history/${s.puuid}?startIndex=0&endIndex=${fila || ehVisita(contaId) ? PAGINA : 10}${fila ? `&queue=${fila}` : ""}`)).catch((e) => {
        // Modo nunca jogado: 400 com sessão boa é "não há histórico", não falha.
        if (fila && e instanceof RiotHttp && e.codigo === 400) return {};
        throw e;
      }),
      comSessao(contaId, (s) => riotGet(s, caminhoRr(s.puuid, 0))).then(parseRr, () => ({}) as Record<string, number>),
    ]);
    const novas = await lerPartidas(contaId, parseHistorico(hist).map((h) => h.id));
    return { partidas: juntar(await servidor, novas.map((p) => comRr(p, rr))), falha: null };
  } catch (e) {
    return { partidas: juntar(await servidor, []), falha: falhaDe(e) };
  }
});

export async function eloDe(contaId: string): Promise<{ elo: Elo | null; falha: Falha | null }> {
  try {
    const ato = await atoAtual();
    return { elo: parseElo(await comSessao(contaId, (s) => riotGet(s, `mmr/v1/players/${s.puuid}`)), ato), falha: null };
  } catch (e) {
    return { elo: null, falha: falhaDe(e) };
  }
}

/** Pagina até passar do começo do ato. 400 além da primeira página = fim do que a Riot guarda. */
async function paginar<T>(contaId: string, caminho: (puuid: string, i: number) => string, ler: (j: Awaited<ReturnType<typeof riotGet>>) => { itens: T[]; inicios: (number | null)[] }, inicioAto: number | null): Promise<T[]> {
  const tudo: T[] = [];
  for (let i = 0; i < LIMITE_ATO; i += PAGINA) {
    let pagina;
    try {
      pagina = ler(await comSessao(contaId, (s) => riotGet(s, caminho(s.puuid, i))));
    } catch (e) {
      if (i > 0 && e instanceof RiotHttp && e.codigo === 400) break;
      throw e;
    }
    tudo.push(...pagina.itens);
    const horas = pagina.inicios.filter((h) => h !== null);
    if (!pagina.inicios.length || (inicioAto !== null && horas.length && Math.min(...horas) < inicioAto)) break;
  }
  return tudo;
}

/** O que falta baixar do ato: as partidas do servidor já prontas, os ids que faltam e o RR de cada uma. */
export async function planoDoAto(contaId: string, ato: string) {
  const limites = (await atos())[ato];
  if (!limites) return null;
  const dentro = (t: number | null) => t !== null && (limites.inicio === null || t >= limites.inicio) && (limites.fim === null || t < limites.fim);
  const prontas = (await doServidorTudo(contaId)).filter((p) => (p.temporada ? p.temporada === ato : dentro(p.inicio)));
  const tem = new Set(prontas.map((p) => p.id));
  const hist = await paginar(contaId, (p, i) => `match-history/v1/history/${p}?startIndex=${i}&endIndex=${i + PAGINA}`, (j) => {
    const h = parseHistorico(j);
    return { itens: h, inicios: h.map((x) => x.inicio) };
  }, limites.inicio);
  const rrs = await paginar(contaId, caminhoRr, (j) => {
    const ms = lista(j, "Matches");
    return { itens: Object.entries(parseRr(j)), inicios: ms.map((m) => (typeof m.MatchStartTime === "number" ? m.MatchStartTime : null)) };
  }, limites.inicio).catch(() => [] as [string, number][]);
  const faltam = [...new Set(hist.filter((h) => dentro(h.inicio) && !tem.has(h.id)).map((h) => h.id))];
  return { prontas, faltam, rr: Object.fromEntries(rrs) };
}

/** Quantas partidas do ato a página busca na Riot de cada vez (cada uma pesa, e a Riot limita rajadas). */
const LOTE_ATO = 24;

/** Partidas de um ato: as guardadas, mais [lotes] das que só a Riot tem; [faltam] = quantas ficaram de fora. */
export async function partidasDoAto(contaId: string, ato: string, lotes: number) {
  let plano: Awaited<ReturnType<typeof planoDoAto>> = null, novas: PartidaStat[] = [], falha: Falha | null = null;
  try {
    plano = await planoDoAto(contaId, ato);
    if (plano) novas = await lerPartidas(contaId, plano.faltam.slice(0, lotes * LOTE_ATO));
  } catch (e) {
    falha = falhaDe(e);
  }
  const prontas = plano?.prontas ?? (await doServidorTudo(contaId)).filter((p) => p.temporada === ato);
  return { partidas: juntar([...prontas, ...novas].map((p) => (plano && p.rr === null ? comRr(p, plano.rr) : p)), []), falha, faltam: (plano?.faltam.length ?? 0) - novas.length };
}

const nomes = new Map<string, string>();
const MAX_JOGADORES = 600;

/** Nick#tag de cada puuid; quem a Riot não responder fica de fora. */
async function nomesDe(contaId: string, puuids: string[]): Promise<Map<string, string>> {
  const faltam = puuids.filter((p) => !nomes.has(p));
  const lotes = Array.from({ length: Math.ceil(faltam.length / 100) }, (_, i) => faltam.slice(i * 100, i * 100 + 100));
  await emLotes(lotes, 2, async (lote) => {
    const r = await comSessao(contaId, (s) => riotNomes(s, lote));
    if (nomes.size > 20_000) nomes.clear();
    r.forEach((n, p) => n.nome && nomes.set(p, `${n.nome}#${n.tag}`));
  });
  return new Map(puuids.flatMap((p) => (nomes.has(p) ? [[p, nomes.get(p)!]] : [])));
}

/** Quem jogou com você nas partidas guardadas (120 dias) e nas últimas da Riot. */
export async function jogadoresDe(contaId: string): Promise<{ jogadores: JogadorVisto[]; falha: Falha | null }> {
  const { partidas, falha } = await partidasDe(contaId, null);
  const todos = quemJogou(partidas).slice(0, MAX_JOGADORES);
  try {
    const n = await nomesDe(contaId, todos.map((e) => e.puuid));
    return { jogadores: todos.flatMap((e) => (n.has(e.puuid) ? [{ ...e, nome: n.get(e.puuid)! }] : [])), falha };
  } catch (e) {
    return { jogadores: [], falha: falhaDe(e) };
  }
}

export type Visual = { banner: string | null; elo: { nome: string; imagem: string | null } | null };

/** Banner e elo de quem esteve em cada partida; a que falhar fica de fora. [soLidas]: só o que já está na memória, sem ir à Riot. */
export async function visuaisDe(contaId: string, ids: string[], soLidas = false): Promise<Record<string, Record<string, Visual>>> {
  const [cs, ts, lista] = await Promise.all([cards(), tiers(), emLotes(ids, 3, async (id) => {
    const prontas = fichas.get(id);
    if (prontas || soLidas) return prontas;
    return comSessao(contaId, (s) => riotGet(s, `match-details/v1/matches/${id}`)).then((j) => guardarFichas(id, parseFichas(j)), (e) => {
      if (e instanceof LoginExpirado || (e instanceof RiotHttp && e.codigo === 429)) throw e;
    });
  })]);
  return Object.fromEntries(ids.flatMap((id, i) => (lista[i] ? [[id, Object.fromEntries(lista[i].map((f) => [
    f.puuid, { banner: cs[f.card ?? ""]?.largo ?? null, elo: f.tier > 2 && ts[f.tier] ? ts[f.tier] : null },
  ]))]] : [])));
}

/** Perfil de outro jogador: elo e as últimas 20 partidas, lidos com a sessão de quem pede. */
export async function perfilDe(contaId: string, puuid: string) {
  const [nome, ato] = await Promise.all([nomesDe(contaId, [puuid]).then((n) => n.get(puuid) ?? null), atoAtual()]);
  const [elo, hist, rr] = await Promise.all([
    comSessao(contaId, (s) => riotGet(s, `mmr/v1/players/${puuid}`)).then((j) => parseElo(j, ato), () => null),
    comSessao(contaId, (s) => riotGet(s, `match-history/v1/history/${puuid}?startIndex=0&endIndex=${PAGINA}`)),
    comSessao(contaId, (s) => riotGet(s, caminhoRr(puuid, 0))).then(parseRr, () => ({}) as Record<string, number>),
  ]);
  const lidas = await lerPartidas(contaId, parseHistorico(hist).map((h) => h.id), puuid);
  return { nome, elo, partidas: juntar([], lidas.map((p) => comRr(p, rr))) };
}

/** Placar completo, com os nicks que a Riot manda à parte; [de] = ver pelo lado de outro jogador. */
export async function placarDe(contaId: string, id: string, de?: string): Promise<Placar> {
  const [ms, as] = await Promise.all([mapas(), agentes()]);
  const { placar, rr } = await comSessao(contaId, async (s) => {
    const puuid = de ?? s.puuid;
    const [json, rr] = await Promise.all([
      riotGet(s, `match-details/v1/matches/${id}`),
      riotGet(s, caminhoRr(puuid, 0)).then(parseRr, () => ({}) as Record<string, number>),
    ]);
    const faltavam = await riotNomes(s, semNome(json)).catch(() => new Map<string, { nome: string; tag: string }>());
    const p = parsePartida(json, puuid, ms, as);
    for (const j of p.jogadores) {
      const n = j.nome ? undefined : faltavam.get(j.puuid);
      if (n?.nome) Object.assign(j, n);
    }
    return { placar: p, rr };
  });
  const guardada = de ? undefined : (await doServidorTudo(contaId)).find((p) => p.id === id);
  const stat = comRr({ ...placar.stat, id }, rr);
  return { ...placar, stat: { ...stat, rr: stat.rr ?? guardada?.rr ?? null } };
}

const VALE_ELO = 10 * 60_000;
const elosLidos = new Map<string, { tier: number; ate: number }>();

/** Elo de cada jogador (0 = sem elo; quem a Riot não responder fica de fora). Competitiva: o da hora da partida; nos outros modos, o de agora. */
export async function elosDaPartida(contaId: string, p: Placar): Promise<Map<string, number>> {
  const competitiva = p.stat.fila.toLowerCase() === "competitive";
  const elos = new Map(p.jogadores.filter((j) => competitiva || j.tier > 0).map((j) => [j.puuid, j.tier]));
  const faltam = p.jogadores.map((j) => j.puuid).filter((id) => {
    const lido = elosLidos.get(id);
    if (!elos.has(id) && lido && lido.ate > Date.now()) elos.set(id, lido.tier);
    return !elos.has(id);
  });
  if (!faltam.length) return elos;
  const ato = await atoAtual();
  await emLotes(faltam, 5, async (id) => {
    try {
      const tier = parseElo(await comSessao(contaId, (s) => riotGet(s, `mmr/v1/players/${id}`)), ato)?.tier ?? 0;
      if (elosLidos.size > 5000) elosLidos.clear();
      elosLidos.set(id, { tier, ate: Date.now() + VALE_ELO });
      elos.set(id, tier);
    } catch { /* fica sem ícone */ }
  });
  return elos;
}

/** Card equipado agora; null se a Riot não responder (a página usa o último guardado). */
export const cardDe = (contaId: string): Promise<string | null> =>
  comSessao(contaId, async (s) => {
    const j = await riotGet(s, `personalization/v3/players/${s.puuid}/playerloadout`);
    return txt(j.Identity as Record<string, unknown> | null, "PlayerCardID")?.toLowerCase() ?? null;
  }).catch(() => null);

/** Partidas guardadas de alguém, mais novas primeiro. Só para um membro que veio de [grupo], que confere quem pode ver. */
export const partidasDoMembroDe = async (contaId: string, dias = DIAS_SERVIDOR): Promise<PartidaStat[]> =>
  juntar(((await partidasDoMembro(contaId, contaId, dias)) ?? []).map(doServidor), []);

/** A galera aberta com as partidas de cada um (120 dias), na ordem do elo. */
export const partidasDoGrupo = cache(async (conta: ContaSite, galera: string | null) =>
  emLotes(await grupo(conta, galera), 5, async (membro) => ({ membro, partidas: await partidasDoMembroDe(membro.id) })));
