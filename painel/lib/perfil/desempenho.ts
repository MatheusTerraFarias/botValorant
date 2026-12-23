import type { AgenteInfo, MapaInfo } from "../catalogo";
import { type Linha, type Resumo, porAgente, porMapa, resumir } from "./agregacoes";
import { type PartidaStat, pct } from "./partidas";

const MINIMO = 3;

/** Atos que já começaram, do mais novo ao mais antigo. */
export const atosRecentes = (atos: Record<string, { nome: string; inicio: number | null }>, agora: number, n = 6) =>
  Object.entries(atos).filter(([, a]) => a.inicio !== null && a.inicio <= agora).sort(([, a], [, b]) => b.inicio! - a.inicio!)
    .slice(0, n).map(([id, a]) => ({ id, nome: a.nome }));

const dia = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Sao_Paulo" });

/** [ps] já vem da mais nova à mais antiga; a chave é o dia em São Paulo (AAAA-MM-DD). */
export function porDia(ps: PartidaStat[]): { dia: string; partidas: PartidaStat[]; resumo: Resumo }[] {
  const dias = new Map<string, PartidaStat[]>();
  for (const p of ps) {
    const d = dia.format(p.inicio!);
    dias.set(d, [...(dias.get(d) ?? []), p]);
  }
  return [...dias].map(([d, partidas]) => ({ dia: d, partidas, resumo: resumir(partidas) }));
}

/** Melhor = mais vitórias, com 3 partidas ou mais. [sequencia]: resultados iguais seguidos até agora (sem contar os sem resultado). */
export function destaquesPeriodo(ps: PartidaStat[]) {
  const melhor = (linhas: Linha[]) => linhas.filter((l) => l.partidas >= MINIMO && l.vitoriasPct !== null).sort((a, b) => b.vitoriasPct! - a.vitoriasPct! || b.kd - a.kd)[0] ?? null;
  const comFim = ps.filter((p) => p.venceu !== null), venceu = comFim[0]?.venceu;
  const troca = comFim.findIndex((p) => p.venceu !== venceu);
  return {
    agente: melhor(porAgente(ps)),
    mapa: melhor(porMapa(ps)),
    partida: [...ps].sort((a, b) => b.k - a.k || a.d - b.d)[0] ?? null,
    sequencia: comFim.length ? { venceu: venceu!, n: troca < 0 ? comFim.length : troca } : null,
  };
}

/** Resumo de antes, para comparar; null quando há partidas de menos para a comparação dizer algo. */
export const comparados = (agora: PartidaStat[], antes: PartidaStat[]): Resumo | null => (agora.length >= 5 && antes.length >= 5 ? resumir(antes) : null);

export type Dentro = Linha & { nome: string; imagem: string | null };
export type ItemDesempenho = Linha & { id: string; nome: string; detalhe: string | null; arte: string | null; cores: string[]; dentro: Dentro[] };

/** Agentes com os mapas de cada um, ou mapas com os agentes de cada um. */
export function itensDesempenho(tipo: "agentes" | "mapas", ps: PartidaStat[], as: Record<string, AgenteInfo>, ms: Record<string, MapaInfo>): ItemDesempenho[] {
  const nomeMapa = (c: string) => ms[c]?.nome ?? c.split("/").pop()!;
  const doAgente = (l: Linha): Dentro => ({ ...l, nome: as[l.chave]?.nome || "Agente", imagem: as[l.chave]?.icone ?? null });
  const doMapa = (l: Linha): Dentro => ({ ...l, nome: nomeMapa(l.chave), imagem: ms[l.chave]?.faixa ?? null });
  if (tipo === "agentes") {
    return porAgente(ps).map((l) => {
      const a = as[l.chave], cores = a?.cores ?? [];
      return { ...l, id: l.chave, nome: a?.nome || "Agente", detalhe: a?.classe ?? null, arte: a?.retrato ?? null, cores: cores.length ? [cores[0], cores[2] ?? cores[0]] : [], dentro: porMapa(ps.filter((p) => p.agente === l.chave)).map(doMapa) };
    });
  }
  return porMapa(ps).map((l) => ({ ...l, id: l.chave, nome: nomeMapa(l.chave), detalhe: null, arte: ms[l.chave]?.splash ?? null, cores: [], dentro: porAgente(ps.filter((p) => p.mapa === l.chave)).map(doAgente) }));
}

export type OrdemItens = "partidas" | "vitoriasPct" | "kd" | "hs" | "adr";

/** Do maior para o menor. Fora de "mais jogados", quem tem menos de 3 partidas vai para o fim: 1 vitória em 1 não é 100%. */
export const ordenarItens = <T extends Linha>(itens: T[], ordem: OrdemItens): T[] =>
  [...itens].sort((a, b) =>
    (ordem === "partidas" ? 0 : Number(b.partidas >= MINIMO) - Number(a.partidas >= MINIMO)) || (b[ordem] ?? -1) - (a[ordem] ?? -1) || b.partidas - a.partidas);

type Placar = { vitorias: number; derrotas: number };
/** % de vitórias nas partidas do total que não são [essas]. */
export const semEssas = (total: Placar, essas: Placar) =>
  pct(total.vitorias - essas.vitorias, total.vitorias + total.derrotas - essas.vitorias - essas.derrotas);
