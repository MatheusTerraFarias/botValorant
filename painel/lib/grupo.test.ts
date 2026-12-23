import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import {
  inicioSemana,
  datasDaLoja,
  hojeBrasilia,
  agregar,
  ordenar,
  grupoDoBot,
  partidasDoMembro,
  type Partida,
} from "./grupo";

const fetchMock = vi.fn();
beforeEach(() => {
  process.env.SUPABASE_URL = "https://abc.supabase.co/";
  process.env.SUPABASE_KEY = "chave-secreta";
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

const json = (v: unknown) => new Response(JSON.stringify(v), { status: 200 });

function partida(p: Partial<Partida>): Partida {
  return {
    conta_id: "c1",
    match_id: "m",
    inicio: "2026-12-02T20:00:00Z",
    fila: "competitive",
    mapa: "/Game/Maps/Ascent/Ascent",
    agente: "jett",
    venceu: true,
    k: 10,
    d: 10,
    a: 0,
    score: 0,
    rounds: 20,
    hs_cabeca: 0,
    hs_total: 0,
    rr: null,
    ...p,
  };
}

describe("inicioSemana", () => {
  it("quarta à tarde volta para segunda 00h de Brasília", () => {
    // 2026-12-03 é quinta-feira.
    expect(inicioSemana(new Date("2026-12-03T18:00:00Z")).toISOString()).toBe(
      "2026-11-30T03:00:00.000Z",
    );
  });
  it("domingo 23h de Brasília (segunda em UTC) ainda é a semana anterior", () => {
    expect(inicioSemana(new Date("2026-12-07T02:30:00Z")).toISOString()).toBe(
      "2026-11-30T03:00:00.000Z",
    );
  });
  it("segunda 00h30 de Brasília começa a semana nova", () => {
    expect(inicioSemana(new Date("2026-12-07T03:30:00Z")).toISOString()).toBe(
      "2026-12-07T03:00:00.000Z",
    );
  });
});

describe("hojeBrasilia", () => {
  it("usa a data de Brasília", () => {
    expect(hojeBrasilia(new Date("2026-12-04T02:00:00Z"))).toBe("2026-12-03");
    expect(hojeBrasilia(new Date("2026-12-04T03:00:00Z"))).toBe("2026-12-04");
  });
});

describe("agregar", () => {
  const semana = new Date("2026-11-30T03:00:00Z");
  it("sem partidas dá nulos e zeros", () => {
    expect(agregar([], semana)).toEqual({
      kd: null,
      hs: null,
      vitorias: null,
      agenteTop: null,
      mapaTop: null,
      rrSemana: 0,
      partidasSemana: 0,
    });
  });
  it("soma K/D, HS ponderado, vitórias e tops", () => {
    const ps = [
      partida({ match_id: "1", k: 20, d: 10, hs_cabeca: 10, hs_total: 40, venceu: true, rr: 20, agente: "jett" }),
      partida({ match_id: "2", k: 5, d: 15, hs_cabeca: 5, hs_total: 10, venceu: false, rr: -15, agente: "sova", mapa: "/m/bind" }),
      partida({ match_id: "3", k: 7, d: 2, venceu: null, fila: "unrated", rr: null, agente: "jett", inicio: "2026-12-01T10:00:00Z" }),
      // Fora da semana: entra nos agregados, não na semana.
      partida({ match_id: "4", k: 0, d: 3, venceu: true, rr: 18, agente: "sova", mapa: "/m/bind", inicio: "2026-11-29T10:00:00Z" }),
      // Não-competitiva com rr não soma em rrSemana.
      partida({ match_id: "5", k: 0, d: 0, venceu: false, fila: "unrated", rr: 99, agente: "jett", inicio: "2026-12-02T10:00:00Z" }),
    ];
    expect(agregar(ps, semana)).toEqual({
      kd: Math.round((32 / 30) * 100) / 100,
      hs: 30, // 15 / 50
      vitorias: 50, // 2 de 4 decididas
      agenteTop: "jett",
      mapaTop: "/Game/Maps/Ascent/Ascent",
      rrSemana: 5,
      partidasSemana: 4,
    });
  });
  it("sem mortes divide por 1", () => {
    expect(agregar([partida({ k: 7, d: 0 })], semana).kd).toBe(7);
  });
});

describe("ordenar", () => {
  it("tier desc, rr desc, nulos no fim", () => {
    const ms = [
      { id: "a", tier: 10, rr: 50 },
      { id: "b", tier: null, rr: null },
      { id: "c", tier: 12, rr: 10 },
      { id: "d", tier: 10, rr: 80 },
      { id: "e", tier: 10, rr: null },
    ];
    expect(ordenar(ms).map((m) => m.id)).toEqual(["c", "d", "a", "e", "b"]);
  });
});

describe("grupoDoBot", () => {
  const agora = new Date("2026-12-03T18:00:00Z");
  function responder(dados: Record<string, unknown>) {
    fetchMock.mockImplementation(async (url: string) => {
      const tabela = url.split("/rest/v1/")[1].split("?")[0];
      return json(dados[tabela] ?? []);
    });
  }

  it("monta os membros ativos com consultas em lote e ordena", async () => {
    responder({
      contas: [
        { id: "c1", nome: "Ana", status: "ok", puuid: "p1" },
        { id: "c2", nome: "Bia", status: "expirado", puuid: null },
        { id: "c3", nome: "Caio", status: "novo" },
      ],
      elo_conta: [
        { conta_id: "c1", data: "2026-12-03", tier: 15, rr: 40, nick: "ana#br1", card: "card1" },
        { conta_id: "c2", data: "2026-12-03", tier: 18, rr: 5, nick: "bia#br1", card: "card2" },
        { conta_id: "c1", data: "2026-12-02", tier: 14, rr: 90, nick: "velho", card: "x" },
      ],
      partida_conta: [
        partida({ conta_id: "c1", match_id: "1", k: 20, d: 10, hs_cabeca: 5, hs_total: 20, rr: 18 }),
        partida({ conta_id: "c2", match_id: "2", k: 5, d: 10, venceu: false, rr: -10 }),
      ],
      historico_loja: [{ conta_id: "c1", diaria: [{ id: "ontem", preco: 1 }] }, { conta_id: "c1", diaria: [{ id: "s1", preco: 875 }, { id: "s2", preco: 1775 }] }],
    });
    const membros = await grupoDoBot(agora);
    expect(fetchMock).toHaveBeenCalledTimes(4);
    expect(membros.map((m) => m.id)).toEqual(["c2", "c1", "c3"]);
    expect(membros[1]).toEqual({
      id: "c1",
      nome: "Ana",
      puuid: "p1",
      nick: "ana#br1",
      card: "card1",
      tier: 15,
      rr: 40,
      rrSemana: 18,
      partidasSemana: 1,
      kd: 2,
      hs: 25,
      vitorias: 100,
      agenteTop: "jett",
      mapaTop: "/Game/Maps/Ascent/Ascent",
      lojaHoje: ["s1", "s2"],
      loginExpirou: false,
      buscando: false,
    });
    expect(membros[0].loginExpirou).toBe(true);
    expect(membros[0].puuid).toBeNull();
    expect(membros[2].puuid).toBeNull();
    expect(membros[0].lojaHoje).toEqual([]);
    expect(membros[2]).toMatchObject({ nick: null, tier: null, rr: null, kd: null, partidasSemana: 0 });

    const urls = fetchMock.mock.calls.map((c) => c[0] as string);
    const contas = urls.find((u) => u.includes("/contas?"))!;
    expect(contas).toContain("ativo=eq.true");
    expect(contas).toContain("select=id,nome,status,puuid");
    expect(contas).not.toMatch(/ssid|chave/);
    expect(urls.find((u) => u.includes("/partida_conta?"))).toContain("conta_id=in.(c1,c2,c3)");
    expect(urls.find((u) => u.includes("/partida_conta?"))).toContain(
      `inicio=gte.${encodeURIComponent("2026-11-03T18:00:00.000Z")}`,
    );
    expect(urls.find((u) => u.includes("/historico_loja?"))).toContain("data=in.(2026-12-02,2026-12-03)&select=conta_id,diaria&order=data.asc");
    const elo = urls.find((u) => u.includes("/elo_conta?"))!;
    expect(elo).toContain("data=gte.2026-11-26");
    expect(elo).toContain("&limit=1000&offset=0");
    expect(urls.find((u) => u.includes("/partida_conta?"))).toContain("&limit=1000&offset=0");
  });

  it("pagina partida_conta e elo_conta até uma página curta, sem truncar", async () => {
    const todas = [1, 2, 3, 4, 5].map((i) =>
      partida({ conta_id: "c1", match_id: String(i), k: 10, d: 5, rr: 10 }),
    );
    const elos = [
      { conta_id: "c1", data: "2026-12-03", tier: 15, rr: 40, nick: "n", card: "x" },
      { conta_id: "c1", data: "2026-12-02", tier: 14, rr: 10, nick: "n", card: "x" },
    ];
    fetchMock.mockImplementation(async (url: string) => {
      const tabela = url.split("/rest/v1/")[1].split("?")[0];
      const offset = Number(/offset=(\d+)/.exec(url)?.[1] ?? 0);
      const limit = Number(/limit=(\d+)/.exec(url)?.[1] ?? 1e9);
      if (tabela === "contas") return json([{ id: "c1", nome: "Ana", status: "ok" }]);
      if (tabela === "partida_conta") return json(todas.slice(offset, offset + limit));
      if (tabela === "elo_conta") return json(elos.slice(offset, offset + limit));
      return json([]);
    });
    const [m] = await grupoDoBot(agora, 2);
    expect(m.partidasSemana).toBe(5);
    expect(m.rrSemana).toBe(50);
    expect(m.tier).toBe(15);
    const offsets = fetchMock.mock.calls
      .map((c) => c[0] as string)
      .filter((u) => u.includes("/partida_conta?"))
      .map((u) => /offset=(\d+)/.exec(u)?.[1]);
    expect(offsets).toEqual(["0", "2", "4"]);
    const elosChamadas = fetchMock.mock.calls.filter((c) => (c[0] as string).includes("/elo_conta?"));
    expect(elosChamadas).toHaveLength(2); // 2 cheia + 0 curta
  });

  it("sem contas ativas não faz as outras consultas", async () => {
    responder({ contas: [] });
    expect(await grupoDoBot(agora)).toEqual([]);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});

describe("partidasDoMembro", () => {
  const agora = new Date("2026-12-03T18:00:00Z");
  it("conta ativa devolve as partidas dos últimos dias com as colunas novas", async () => {
    const ps = [partida({ match_id: "1" })];
    fetchMock.mockResolvedValueOnce(json([{ id: "c2" }])).mockResolvedValueOnce(json(ps));
    expect(await partidasDoMembro("c2", "c1", 30, agora)).toEqual(ps);
    const [u1, u2] = fetchMock.mock.calls.map((c) => c[0] as string);
    expect(u1).toContain("/contas?id=eq.c2&ativo=eq.true&select=id");
    expect(u2).toContain("/partida_conta?conta_id=eq.c2");
    expect(u2).toContain(`inicio=gte.${encodeURIComponent("2026-11-03T18:00:00.000Z")}`);
    expect(u2).toContain(",rr,dano,duracao_ms,temporada,extra&");
    expect(u2).toContain("order=inicio.desc,match_id.asc&limit=1000&offset=0");
  });
  it("pagina e para no máximo de partidas", async () => {
    const todas = Array.from({ length: 7 }, (_, i) => partida({ match_id: String(i) }));
    fetchMock.mockImplementation(async (url: string) => {
      const offset = Number(/offset=(\d+)/.exec(url)![1]);
      const limit = Number(/limit=(\d+)/.exec(url)![1]);
      return json(todas.slice(offset, offset + limit));
    });
    const r = await partidasDoMembro("c1", "c1", 120, agora, 2, 5);
    expect(r!.map((p) => p.match_id)).toEqual(["0", "1", "2", "3", "4"]);
    expect(fetchMock).toHaveBeenCalledTimes(3);
    expect(fetchMock.mock.calls[0][0]).toContain(
      `inicio=gte.${encodeURIComponent("2026-08-05T18:00:00.000Z")}`,
    );
  });
  it("conta inativa de outro dá null", async () => {
    fetchMock.mockResolvedValueOnce(json([]));
    expect(await partidasDoMembro("c2", "c1")).toBeNull();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
  it("a própria conta pode, mesmo inativa", async () => {
    fetchMock.mockResolvedValueOnce(json([]));
    expect(await partidasDoMembro("c1", "c1")).toEqual([]);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0][0]).toContain("/partida_conta?");
  });
});

it("a loja das 21h vale até as 21h do dia seguinte", () => {
  expect(datasDaLoja(new Date("2026-12-22T15:55:00Z"))).toEqual(["2026-12-21", "2026-12-22"]); // 12h55
  expect(datasDaLoja(new Date("2026-12-22T23:59:00Z"))).toEqual(["2026-12-21", "2026-12-22"]); // 20h59
  expect(datasDaLoja(new Date("2026-12-23T00:05:00Z"))).toEqual(["2026-12-22"]); // 21h05
  expect(datasDaLoja(new Date("2026-12-23T03:30:00Z"))).toEqual(["2026-12-22", "2026-12-23"]); // 0h30
});
