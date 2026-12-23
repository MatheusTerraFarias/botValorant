import { describe, expect, it } from "vitest";
import { atosRecentes, comparados, destaquesPeriodo, itensDesempenho, ordenarItens, porDia, semEssas } from "./desempenho";
import type { PartidaStat } from "./partidas";

const stat = (x: Partial<PartidaStat> = {}): PartidaStat => ({
  id: "m", inicio: 0, fila: "competitive", mapa: "bind", agente: "jett", venceu: true, k: 10, d: 5, a: 0,
  tirosCabeca: 10, tirosTotal: 40, rr: null, rounds: 20, dano: 3000, duracaoMs: 1_800_000, temporada: "ato-1",
  score: null, armas: null, aliados: null, adversarios: null, card: null, placar: null, ...x,
});
const as = {
  jett: { nome: "Jett", icone: "j", classe: "Duelista", retrato: "J", cores: ["#111111", "#222222", "#333333"] },
  sova: { nome: "Sova", icone: "s", classe: "Iniciador" },
};
const ms = { bind: { nome: "Bind", splash: "B", faixa: "b" }, haven: { nome: "Haven", splash: "H", faixa: "h" } };

describe("partidas por dia", () => {
  it("separa pelo dia de São Paulo e soma vitórias, derrotas e RR", () => {
    const dias = porDia([
      stat({ id: "a", inicio: Date.parse("2026-12-23T12:00:00Z"), rr: 20 }),
      stat({ id: "b", inicio: Date.parse("2026-12-23T01:00:00Z"), venceu: false, rr: -15 }), // 22h do dia 22
      stat({ id: "c", inicio: Date.parse("2026-12-22T20:00:00Z"), venceu: null }),
    ]);
    expect(dias.map((d) => [d.dia, d.partidas.map((p) => p.id), d.resumo.vitorias, d.resumo.derrotas, d.resumo.rr])).toEqual([
      ["2026-12-23", ["a"], 1, 0, 20],
      ["2026-12-22", ["b", "c"], 0, 1, -15],
    ]);
  });
});

describe("atos para escolher", () => {
  it("os que já começaram, do mais novo ao mais antigo", () => {
    const ato = (nome: string, inicio: number | null) => ({ nome, inicio, fim: null });
    const todos = { a: ato("Ato 1", 10), c: ato("Ato 3", 30), futuro: ato("Ato 4", 99), b: ato("Ato 2", 20), semData: ato("?", null) };
    expect(atosRecentes(todos, 50)).toEqual([{ id: "c", nome: "Ato 3" }, { id: "b", nome: "Ato 2" }, { id: "a", nome: "Ato 1" }]);
    expect(atosRecentes(todos, 50, 1)).toHaveLength(1);
  });
});

describe("destaques do período", () => {
  it("melhor agente e mapa pedem 3 partidas; a sequência para no primeiro resultado diferente", () => {
    const ps = [
      stat({ id: "1" }), stat({ id: "2", venceu: null }), stat({ id: "3", k: 31, d: 12 }),
      stat({ id: "4", venceu: false, mapa: "haven" }), stat({ id: "5", agente: "sova", mapa: "haven" }),
    ];
    const d = destaquesPeriodo(ps);
    expect(d.agente?.chave).toBe("jett"); // sova tem 100%, mas só 1 partida
    expect(d.mapa?.chave).toBe("bind");
    expect(d.partida?.id).toBe("3");
    expect(d.sequencia).toEqual({ venceu: true, n: 2 });
  });
  it("sem partidas não há destaque", () => {
    expect(destaquesPeriodo([])).toEqual({ agente: null, mapa: null, partida: null, sequencia: null });
  });
});

describe("comparação com o período anterior", () => {
  it("só compara com 5 partidas ou mais dos dois lados", () => {
    const quatro = Array.from({ length: 4 }, () => stat()), cinco = Array.from({ length: 5 }, () => stat({ k: 5 }));
    expect(comparados(cinco, quatro)).toBeNull();
    expect(comparados(quatro, cinco)).toBeNull();
    expect(comparados(cinco, cinco)?.kd).toBe(1);
  });
});

describe("agentes e mapas", () => {
  const ps = [stat(), stat(), stat({ mapa: "haven", venceu: false }), stat({ agente: "sova", mapa: "haven" })];
  it("cada agente traz os mapas dele, e cada mapa os agentes", () => {
    const [jett, sova] = itensDesempenho("agentes", ps, as, ms);
    expect(jett).toMatchObject({ id: "jett", nome: "Jett", detalhe: "Duelista", arte: "J", cores: ["#111111", "#333333"] });
    expect(jett.dentro.map((d) => [d.nome, d.partidas, d.vitoriasPct])).toEqual([["Bind", 2, 100], ["Haven", 1, 0]]);
    expect(sova.dentro.map((d) => d.nome)).toEqual(["Haven"]);
    const mapas = itensDesempenho("mapas", ps, as, ms);
    expect(mapas.find((m) => m.id === "haven")).toMatchObject({ nome: "Haven", arte: "H", dentro: [{ nome: "Sova" }, { nome: "Jett" }] });
  });
  it("nas ordens de desempenho quem tem menos de 3 partidas fica no fim", () => {
    const itens = itensDesempenho("agentes", ps, as, ms);
    expect(ordenarItens(itens, "vitoriasPct").map((i) => i.id)).toEqual(["jett", "sova"]);
    expect(ordenarItens(itens, "partidas").map((i) => i.id)).toEqual(["jett", "sova"]);
  });
  it("vitórias quando a pessoa não estava", () => {
    expect(semEssas({ vitorias: 6, derrotas: 4 }, { vitorias: 2, derrotas: 3 })).toBe(80);
    expect(semEssas({ vitorias: 2, derrotas: 3 }, { vitorias: 2, derrotas: 3 })).toBeNull();
  });
});
