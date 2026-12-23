import { expect, test } from "vitest";
import { comparar, destaques, mesDe, mesesComPartidas, noPeriodo, nomeDoMes, nomeMembro, ordenarMembros, premiosDoMes } from "./galera";
import type { Membro } from "./grupo";
import type { PartidaStat } from "./perfil/partidas";

const m = (id: string, x: Partial<Membro> = {}): Membro => ({ id, nome: id, puuid: null, nick: null, card: null, tier: 10, rr: 0, lojaHoje: [], loginExpirou: false, buscando: false, kd: null, hs: null, vitorias: null, agenteTop: null, mapaTop: null, rrSemana: 0, partidasSemana: 0, ...x });
const p = (inicio: string, x: Partial<PartidaStat> = {}) => ({ id: inicio, inicio: Date.parse(inicio), fila: "competitive", mapa: null, agente: null, venceu: true, k: 10, d: 10, a: 0, tirosCabeca: 0, tirosTotal: 0, rr: null, rounds: null, dano: null, duracaoMs: null, temporada: null, score: null, armas: null, aliados: null, adversarios: null, card: null, placar: null, ...x }) as PartidaStat;

test("ordena com sem dado no fim e empate na ordem do elo", () => {
  const ms = [m("a", { kd: 1 }), m("b"), m("c", { kd: 2 }), m("d", { kd: 1 })];
  expect(ordenarMembros(ms, "kd").map((x) => x.id)).toEqual(["c", "a", "d", "b"]);
  expect(ordenarMembros(ms, "elo")).toBe(ms);
  expect(nomeMembro(m("a", { nick: "Zeeus#BR1" }))).toBe("Zeeus");
});

test("destaque só para quem passou de zero", () => {
  expect(destaques([m("a", { rrSemana: -5 }), m("b", { partidasSemana: 3 })])).toMatchObject({ subiu: null, jogou: { id: "b" }, kd: null });
  expect(destaques([])).toEqual({ subiu: null, jogou: null, kd: null });
});

test("na comparação, quem tem elo ganha de quem não tem; sem dado não há vencedor", () => {
  expect(comparar(m("a", { tier: 12, rr: 5, kd: 1.2 }), m("b", { tier: 12, rr: 40 }))).toMatchObject({ elo: -1, kd: null, partidas: 0 });
  expect(comparar(m("a", { tier: 3 }), m("b", { tier: null })).elo).toBe(1);
  expect(comparar(m("a", { tier: 0 }), m("b", { tier: null })).elo).toBeNull();
});

test("números do ato só com as partidas dele", () => {
  const r = noPeriodo(m("a", { rrSemana: 99 }), [p("2026-12-10T12:00:00Z", { rr: 20 }), p("2026-01-01T12:00:00Z", { rr: 50 })], Date.parse("2026-12-01T00:00:00Z"));
  expect(r).toMatchObject({ rrSemana: 20, partidasSemana: 1, kd: 1, vitorias: 100 });
  expect(noPeriodo(m("a", { kd: 3 }), [], 0).kd).toBeNull();
});

test("só o modo escolhido: RR e partidas da semana, médias de 30 dias", () => {
  const ps = [
    p("2026-12-10T12:00:00Z", { rr: 20 }), p("2026-12-10T13:00:00Z", { fila: "swiftplay", k: 30, agente: "jett" }),
    p("2026-12-01T12:00:00Z", { fila: "swiftplay", agente: "jett", venceu: false }), p("2026-01-01T12:00:00Z", { fila: "swiftplay", k: 99 }),
  ];
  const [semana, mes] = [Date.parse("2026-12-07T03:00:00Z"), Date.parse("2026-11-15T00:00:00Z")];
  expect(noPeriodo(m("a"), ps, semana, "swiftplay", mes)).toMatchObject({ rrSemana: 0, partidasSemana: 1, kd: 2, vitorias: 50, agenteTop: "jett" });
  expect(noPeriodo(m("a", { agenteTop: "sova" }), ps, semana, "hurm", mes)).toMatchObject({ partidasSemana: 0, kd: null, agenteTop: null });
});

test("o mês é o de Brasília e K/D pede 10 partidas", () => {
  expect(mesDe(Date.parse("2026-12-01T01:00:00Z"))).toBe("2026-11");
  expect(nomeDoMes("2026-12")).toBe("Dezembro de 2026");
  const muitas = Array.from({ length: 10 }, (_, i) => p(`2026-12-1${i}T12:00:00Z`, { rr: 5 }));
  const dados = [{ membro: m("sorte"), partidas: [p("2026-12-02T12:00:00Z", { k: 40, d: 1, rr: -3 })] }, { membro: m("b"), partidas: [...muitas, p("2026-11-05T12:00:00Z")] }];
  expect(mesesComPartidas(dados)).toEqual(["2026-12", "2026-11"]);
  const premios = premiosDoMes(dados, "2026-12");
  expect(premios.map((x) => [x.titulo, x.ranking.map((r) => `${r.membro.id} ${r.valor}`)])).toEqual([
    ["Mais subiu", ["b +50 RR"]], ["Mais jogou", ["b 10 partidas", "sorte 1 partida"]], ["Melhor K/D", ["b 1,00"]], ["Mais vitórias", ["b 100%"]],
  ]);
});
