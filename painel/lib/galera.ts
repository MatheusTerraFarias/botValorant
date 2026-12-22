import type { Membro } from "./grupo";
import { type Resumo, noModo, porAgente, porMapa, resumir } from "./perfil/agregacoes";
import type { PartidaStat } from "./perfil/partidas";

/* Regras de Galera.kt e HallDaFama.kt. */

export const ORDENS = ["elo", "rr", "kd", "partidas"] as const;
export type Ordem = (typeof ORDENS)[number];

/** Nick do jogo; sem nick, o nome da conta no bot. */
export const nomeMembro = (m: Pick<Membro, "nick" | "nome">) => m.nick?.split("#")[0].trim() || m.nome;
/** Tiers 0 a 2 são "sem classificação". */
export const temElo = (tier: number | null): tier is number => tier !== null && tier >= 3;

/** Só as partidas do [modo] (null = todos): RR e partidas desde [desde]; K/D, HS, vitórias e favoritos desde [desdeMedias]. */
export function noPeriodo(m: Membro, ps: PartidaStat[], desde: number, modo: string | null = null, desdeMedias = desde): Membro {
  const aPartir = (ms: number) => ps.filter((p) => (p.inicio ?? 0) >= ms && noModo(p.fila, modo));
  const r = resumir(aPartir(desde)), base = aPartir(desdeMedias), x = resumir(base);
  return {
    ...m, rrSemana: r.rr ?? 0, partidasSemana: r.partidas, kd: x.partidas ? x.kd : null, hs: x.hs, vitorias: x.vitoriasPct,
    agenteTop: porAgente(base)[0]?.chave ?? null, mapaTop: porMapa(base)[0]?.chave ?? null,
  };
}

/** Só o Competitivo (e "todos") tem RR. */
export const temRr = (modo: string | null) => modo === null || modo === "competitive";

/** Empate fica na ordem do elo, que é a que já vem do banco; sem dado vai para o fim. */
export function ordenarMembros(ms: Membro[], ordem: Ordem): Membro[] {
  if (ordem === "elo") return ms;
  const valor = (m: Membro) => (ordem === "rr" ? m.rrSemana : ordem === "kd" ? (m.kd ?? -1) : m.partidasSemana);
  return [...ms].sort((a, b) => valor(b) - valor(a));
}

/** Quem mais subiu, mais jogou e tem o melhor K/D; null quando ninguém passa de zero. */
export function destaques(ms: Membro[]) {
  const melhor = (valor: (m: Membro) => number) => {
    const m = ms.reduce<Membro | null>((a, b) => (a && valor(a) >= valor(b) ? a : b), null);
    return m && valor(m) > 0 ? m : null;
  };
  return { subiu: melhor((m) => m.rrSemana), jogou: melhor((m) => m.partidasSemana), kd: melhor((m) => m.kd ?? 0) };
}

/** Quem leva a linha: 1 = você, -1 = a outra pessoa, 0 = empate, null = sem dado para comparar. */
export type Vencedor = 1 | -1 | 0 | null;
const quem = (eu: number | null, outro: number | null): Vencedor => (eu === null || outro === null ? null : (Math.sign(eu - outro) as 1 | -1 | 0));

export function comparar(eu: Membro, outro: Membro): Record<"elo" | "kd" | "hs" | "vitorias" | "partidas", Vencedor> {
  const elo = (m: Membro) => (temElo(m.tier) ? m.tier * 1000 + (m.rr ?? 0) : null);
  const [a, b] = [elo(eu), elo(outro)];
  return {
    elo: a === null && b === null ? null : quem(a ?? -1, b ?? -1), // quem tem elo ganha de quem não tem
    kd: quem(eu.kd, outro.kd), hs: quem(eu.hs, outro.hs), vitorias: quem(eu.vitorias, outro.vitorias),
    partidas: quem(eu.partidasSemana, outro.partidasSemana),
  };
}

const MES = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Sao_Paulo", year: "numeric", month: "2-digit" });
/** "2026-12", no fuso do grupo. */
export const mesDe = (ms: number) => MES.format(ms).slice(0, 7);
export const nomeDoMes = (mes: string) => {
  const t = new Intl.DateTimeFormat("pt-BR", { timeZone: "UTC", month: "long", year: "numeric" }).format(new Date(`${mes}-15T00:00:00Z`));
  return t[0].toUpperCase() + t.slice(1);
};

export type DoMembro = { membro: Membro; partidas: PartidaStat[] };

export const mesesComPartidas = (dados: DoMembro[]): string[] =>
  [...new Set(dados.flatMap((d) => d.partidas.flatMap((p) => (p.inicio === null ? [] : [mesDe(p.inicio)]))))].sort().reverse();

/** Mínimo de partidas no mês para K/D e vitórias %: um jogo de sorte não ganha prêmio. */
export const MINIMO_HALL = 10;
export type Premio = { titulo: string; regra: string; ranking: { membro: Membro; valor: string }[] };

export function premiosDoMes(dados: DoMembro[], mes: string): Premio[] {
  const doMes = dados.flatMap(({ membro, partidas }) => {
    const ps = partidas.filter((p) => p.inicio !== null && mesDe(p.inicio) === mes);
    return ps.length ? [{ membro, r: resumir(ps) }] : [];
  });
  const premio = (titulo: string, regra: string, valor: (r: Resumo) => number | null, texto: (v: number) => string): Premio => ({
    titulo, regra,
    ranking: doMes
      .flatMap(({ membro, r }) => { const v = valor(r); return v === null ? [] : [{ membro, v }]; })
      .sort((a, b) => b.v - a.v).slice(0, 3)
      .map(({ membro, v }) => ({ membro, valor: texto(v) })),
  });
  const bastante = (r: Resumo) => r.partidas >= MINIMO_HALL;
  const n = (v: number, casas: number) => v.toLocaleString("pt-BR", { minimumFractionDigits: casas, maximumFractionDigits: casas });
  return [
    premio("Mais subiu", "Soma do RR das competitivas do mês", (r) => (r.rr && r.rr > 0 ? r.rr : null), (v) => `+${v} RR`),
    premio("Mais jogou", "Partidas no mês, de qualquer modo", (r) => r.partidas, (v) => (v === 1 ? "1 partida" : `${v} partidas`)),
    premio("Melhor K/D", `Abates por morte, com ${MINIMO_HALL} partidas ou mais`, (r) => (bastante(r) ? r.kd : null), (v) => n(v, 2)),
    premio("Mais vitórias", `Vitórias, com ${MINIMO_HALL} partidas ou mais`, (r) => (bastante(r) ? r.vitoriasPct : null), (v) => `${v}%`),
    premio("Mais tempo de jogo", "Soma da duração das partidas", (r) => r.horas || null, (v) => `${n(v, 1)} h`),
  ].filter((p) => p.ranking.length);
}
