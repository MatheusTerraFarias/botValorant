import type { AgenteInfo } from "../catalogo";
import type { PartidaCompleta } from "../grupo";
import { simples } from "../colecao";
import { type PartidaStat, type UsoArma, pct, soma } from "./partidas";

/* Contas de Estatisticas.kt e Agregacoes.kt. Partida sem um dado fica fora da conta daquele número. */

const DIA_MS = 86_400_000;

export function doServidor(p: PartidaCompleta): PartidaStat {
  const inicio = p.inicio ? Date.parse(p.inicio) : NaN;
  return {
    id: p.match_id.toLowerCase(),
    inicio: Number.isNaN(inicio) ? null : inicio,
    fila: p.fila ?? "",
    mapa: p.mapa?.toLowerCase() || null,
    agente: p.agente?.toLowerCase() || null,
    venceu: p.venceu,
    k: p.k ?? 0,
    d: p.d ?? 0,
    a: p.a ?? 0,
    tirosCabeca: p.hs_cabeca ?? 0,
    tirosTotal: p.hs_total ?? 0,
    rr: p.rr,
    rounds: p.rounds || null,
    dano: p.dano,
    duracaoMs: p.duracao_ms,
    temporada: p.temporada?.toLowerCase() || null,
    score: p.score,
    armas: p.extra?.armas ?? null,
    aliados: p.extra?.aliados ?? null,
    adversarios: p.extra?.adversarios ?? null,
    card: null,
    placar: null,
  };
}

/** Junta pelo id: a do servidor vence e a da Riot completa o que faltar; mais novas primeiro. */
export function juntar(servidor: PartidaStat[], riot: PartidaStat[], desde: number | null = null): PartidaStat[] {
  const porId = new Map(servidor.map((p) => [p.id, p]));
  for (const r of riot) {
    if (!r.id) continue;
    const s = porId.get(r.id);
    porId.set(
      r.id,
      s
        ? {
            ...s,
            rr: s.rr ?? r.rr, mapa: s.mapa ?? r.mapa, agente: s.agente ?? r.agente, rounds: s.rounds ?? r.rounds,
            dano: s.dano ?? r.dano, duracaoMs: s.duracaoMs ?? r.duracaoMs, temporada: s.temporada ?? r.temporada,
            score: s.score ?? r.score, armas: s.armas ?? r.armas, aliados: s.aliados ?? r.aliados,
            adversarios: s.adversarios ?? r.adversarios, card: s.card ?? r.card,
            a: s.a || r.a, placar: s.placar ?? r.placar,
          }
        : r,
    );
  }
  return [...porId.values()]
    .filter((p) => p.inicio !== null && (desde === null || p.inicio >= desde))
    .sort((a, b) => b.inicio! - a.inicio!);
}

export type Resumo = {
  partidas: number;
  vitorias: number;
  derrotas: number;
  vitoriasPct: number | null;
  kd: number;
  hs: number | null;
  adr: number | null;
  acs: number | null;
  rr: number | null;
  horas: number | null;
};

export function resumir(ps: PartidaStat[]): Resumo {
  const k = soma(ps, (p) => p.k);
  const d = soma(ps, (p) => p.d);
  const vitorias = ps.filter((p) => p.venceu === true).length;
  const derrotas = ps.filter((p) => p.venceu === false).length;
  const porRound = (campo: "dano" | "score") => {
    const com = ps.filter((p) => p.rounds && p[campo] !== null);
    return com.length ? Math.round(soma(com, (p) => p[campo]!) / soma(com, (p) => p.rounds!)) : null;
  };
  const rrs = ps.filter((p) => p.rr !== null);
  const duracoes = ps.filter((p) => p.duracaoMs !== null);
  return {
    partidas: ps.length,
    vitorias,
    derrotas,
    vitoriasPct: pct(vitorias, vitorias + derrotas),
    kd: d === 0 ? k : k / d,
    hs: pct(soma(ps, (p) => p.tirosCabeca), soma(ps, (p) => p.tirosTotal)),
    adr: porRound("dano"),
    acs: porRound("score"),
    rr: rrs.length ? soma(rrs, (p) => p.rr!) : null,
    horas: duracoes.length ? soma(duracoes, (p) => p.duracaoMs!) / 3.6e6 : null,
  };
}

export type Linha = Resumo & { chave: string };

/** Agrupa por [chave] (null fica de fora); mais jogados primeiro, depois maior vitória %. */
export function agrupar(ps: PartidaStat[], chave: (p: PartidaStat) => string | null | undefined): Linha[] {
  const grupos = new Map<string, PartidaStat[]>();
  for (const p of ps) {
    const c = chave(p);
    if (!c) continue;
    const g = grupos.get(c);
    if (g) g.push(p);
    else grupos.set(c, [p]);
  }
  return [...grupos]
    .map(([c, g]) => ({ chave: c, ...resumir(g) }))
    .sort((a, b) => b.partidas - a.partidas || (b.vitoriasPct ?? -1) - (a.vitoriasPct ?? -1));
}

export const porAgente = (ps: PartidaStat[]) => agrupar(ps, (p) => p.agente);
export const porMapa = (ps: PartidaStat[]) => agrupar(ps, (p) => p.mapa);
export const porClasse = (ps: PartidaStat[], agentes: Record<string, AgenteInfo>) =>
  agrupar(ps, (p) => p.agente && agentes[p.agente]?.classe);

/** Atos do mais recente ao mais antigo. */
export function porAto(ps: PartidaStat[]): Linha[] {
  const novo = new Map<string, number>();
  for (const p of ps) if (p.temporada) novo.set(p.temporada, Math.max(novo.get(p.temporada) ?? 0, p.inicio ?? 0));
  return agrupar(ps, (p) => p.temporada).sort((a, b) => novo.get(b.chave)! - novo.get(a.chave)!);
}

export function porArma(ps: PartidaStat[]): { arma: string; abates: number; rounds: number; vitoriasPct: number | null }[] {
  const total = new Map<string, UsoArma>();
  for (const p of ps) {
    for (const [id, u] of Object.entries(p.armas ?? {})) {
      const t = total.get(id) ?? { abates: 0, rounds: 0, roundsGanhos: 0 };
      total.set(id, { abates: t.abates + u.abates, rounds: t.rounds + u.rounds, roundsGanhos: t.roundsGanhos + u.roundsGanhos });
    }
  }
  return [...total]
    .map(([arma, u]) => ({ arma, abates: u.abates, rounds: u.rounds, vitoriasPct: pct(u.roundsGanhos, u.rounds) }))
    .sort((a, b) => b.abates - a.abates || b.rounds - a.rounds);
}

/** Gente do grupo que esteve no seu time. */
export function porAliado<M extends { id: string; puuid: string | null }>(ps: PartidaStat[], membros: M[], euId: string) {
  return membros
    .flatMap((m) => {
      const puuid = m.puuid?.toLowerCase();
      if (m.id === euId || !puuid) return [];
      const juntos = ps.filter((p) => p.aliados?.some((a) => a.toLowerCase() === puuid));
      return juntos.length ? [{ membro: m, ...resumir(juntos) }] : [];
    })
    .sort((a, b) => b.partidas - a.partidas || (b.vitoriasPct ?? -1) - (a.vitoriasPct ?? -1));
}

/** [vitorias] e [derrotas]: só no mesmo time. [partida]: a mais recente em que a pessoa apareceu. */
export type Encontro = { puuid: string; com: number; contra: number; vitorias: number; derrotas: number; ultima: number; partida: string };

/** Quem jogou com você (no time ou contra), do encontro mais recente ao mais antigo. */
export function quemJogou(ps: PartidaStat[]): Encontro[] {
  const todos = new Map<string, Encontro>();
  const contar = (puuid: string, campo: "com" | "contra", p: PartidaStat) => {
    const id = puuid.toLowerCase(), inicio = p.inicio ?? 0;
    const e = todos.get(id) ?? { puuid: id, com: 0, contra: 0, vitorias: 0, derrotas: 0, ultima: inicio, partida: p.id };
    e[campo]++;
    if (campo === "com" && p.venceu !== null) e[p.venceu ? "vitorias" : "derrotas"]++;
    if (inicio > e.ultima) Object.assign(e, { ultima: inicio, partida: p.id });
    todos.set(id, e);
  };
  for (const p of ps) {
    p.aliados?.forEach((x) => contar(x, "com", p));
    p.adversarios?.forEach((x) => contar(x, "contra", p));
  }
  return [...todos.values()].sort((a, b) => b.ultima - a.ultima || b.com + b.contra - (a.com + a.contra));
}

export type JogadorVisto = Encontro & { nome: string };
export type Lado = "todos" | "com" | "contra";
export type OrdemJogadores = "nome" | "com" | "vitorias" | "contra" | "ultima";
export type FiltroJogadores = { busca: string; lado: Lado; minimo: number; ordem: OrdemJogadores; desc: boolean };

/** % de vitórias no mesmo time; null = nenhuma partida juntos com resultado. */
export const vitoriasJuntos = (j: Encontro) => pct(j.vitorias, j.vitorias + j.derrotas);

/** [minimo] conta as partidas do [lado] escolhido. Quem não tem o dado da coluna fica no fim nos dois sentidos. */
export function filtrarJogadores<T extends JogadorVisto>(todos: T[], { busca, lado, minimo, ordem, desc }: FiltroJogadores): T[] {
  const alvo = simples(busca), sentido = desc ? -1 : 1;
  const valor = (j: T) => (ordem === "vitorias" ? vitoriasJuntos(j) : ordem === "nome" ? null : j[ordem]);
  return todos
    .filter((j) => (lado === "todos" ? j.com + j.contra : j[lado]) >= minimo && simples(j.nome).includes(alvo))
    .sort((a, b) => {
      if (ordem === "nome") return sentido * a.nome.localeCompare(b.nome, "pt-BR");
      const x = valor(a), y = valor(b);
      if (x === null || y === null) return Number(x === null) - Number(y === null);
      return sentido * (x - y) || b.com - a.com || b.ultima - a.ultima;
    });
}

const MIN_DUPLA = 3;

/** Quem mais caiu no seu time, com quem você mais vence (3 partidas ou mais) e quem mais caiu contra. */
export function destaquesJogadores<T extends JogadorVisto>(todos: T[]): { parceiro: T | null; dupla: T | null; rival: T | null } {
  const primeiro = (lado: Lado, minimo: number, ordem: OrdemJogadores) => filtrarJogadores(todos, { busca: "", lado, minimo, ordem, desc: true })[0] ?? null;
  return { parceiro: primeiro("com", 2, "com"), dupla: primeiro("com", MIN_DUPLA, "vitorias"), rival: primeiro("contra", 2, "contra") };
}

/** RR acumulado das últimas [max] competitivas, da mais velha à mais nova. */
export function serieRr(ps: PartidaStat[], max = 20): number[] {
  let total = 0;
  return ps
    .filter((p) => p.fila.toLowerCase() === "competitive" && p.rr !== null && p.inicio !== null)
    .sort((a, b) => a.inicio! - b.inicio!)
    .slice(-max)
    .map((p) => (total += p.rr!));
}

export const desdeDias = (dias: number, agora = Date.now()) => agora - dias * DIA_MS;

export const FILTROS: { modo: string; rotulo: string }[] = [
  { modo: "competitive", rotulo: "Competitivo" },
  { modo: "unrated", rotulo: "Sem classificação" },
  { modo: "swiftplay", rotulo: "Frenético" },
  { modo: "spikerush", rotulo: "Disputa da Spike" },
  { modo: "deathmatch", rotulo: "Mata-mata" },
  { modo: "hurm", rotulo: "Mata-mata em equipe" },
  { modo: "personalizadas", rotulo: "Personalizadas" },
];

export function noModo(fila: string, modo: string | null): boolean {
  if (modo === null) return true;
  const f = fila.toLowerCase();
  return modo === "personalizadas" ? f === "" || f === "custom" : f === modo;
}
