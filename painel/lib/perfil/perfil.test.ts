import { describe, it, expect } from "vitest";
import { readFileSync } from "node:fs";
import { gruposPartida, nomeModo, parseHistorico, parseFichas, parsePartida, parseRr, semNome, type PartidaStat } from "./partidas";
import { type FiltroJogadores, destaquesJogadores, filtrarJogadores, juntar, noModo, quemJogou, porAgente, porAliado, porArma, porAto, porClasse, porMapa, resumir, serieRr } from "./agregacoes";
import { parseElo } from "./elo";
import { montarMaestria, parseContratosAgente } from "./maestria";

// Mesmos arquivos e valores esperados dos testes do app: os números do site têm de bater com os de lá.
const fixture = (n: string) => JSON.parse(readFileSync(`../app-android/app/src/test/resources/${n}.json`, "utf8"));
const mapas = { "/game/maps/ascent/ascent": { nome: "Ascent", splash: "s", faixa: "f" } };
const agentes = {
  "add6443a-41bd-e414-f6ad-e58d267f4e95": { nome: "Jett", icone: "j", classe: "Duelista" },
  "a3bfb853-43b2-7238-a4f1-ad90e9e46bcc": { nome: "Reyna", icone: "r", classe: "Duelista" },
};
const stat = (x: Partial<PartidaStat> = {}): PartidaStat => ({
  id: "m", inicio: 0, fila: "competitive", mapa: "bind", agente: "jett", venceu: true, k: 10, d: 5, a: 0,
  tirosCabeca: 10, tirosTotal: 40, rr: null, rounds: 20, dano: 3000, duracaoMs: 1_800_000, temporada: "ato-1",
  score: null, armas: null, aliados: null, adversarios: null, card: null, placar: null, ...x,
});

describe("partida", () => {
  it("vitória, placar do seu lado, ACS e HS como no app", () => {
    const p = parsePartida(fixture("match_details"), "eu-puuid", mapas, agentes);
    expect(p.stat).toMatchObject({ id: "m-1", venceu: true, k: 20, d: 15, a: 5, placar: "13–9", rounds: 22, inicio: 1764000000000 });
    expect(p.mapa).toBe("Ascent");
    expect(p.jogadores.find((j) => j.voce)).toMatchObject({ nome: "Eu", tag: "BR1", agente: "Jett", acs: 272, hs: 23 });
    const g = gruposPartida(p);
    expect(g.map((x) => x.titulo)).toEqual(["Seu time", "Time inimigo"]);
    expect(g[0].jogadores.map((j) => j.nome)).toEqual(["Aliado", "Eu"]);
  });
  it("derrota mostra o placar do outro lado", () => {
    const p = parsePartida(fixture("match_details"), "outro-puuid", mapas, agentes);
    expect(p.stat).toMatchObject({ venceu: false, placar: "9–13" });
  });
  it("jogador fora da partida fica sem resultado", () => {
    const p = parsePartida(fixture("match_details"), "ninguem", mapas, agentes);
    expect(p.stat).toMatchObject({ venceu: null, k: 0, agente: null, dano: null });
  });
  it("mata-mata não mostra 0–0 nem divide por zero", () => {
    const p = parsePartida(
      {
        matchInfo: { mapId: "/Game/Maps/Jam/Jam", queueID: "deathmatch" },
        players: [{ subject: "eu", teamId: "eu", stats: { score: 1500, kills: 30 } }, { subject: "b", teamId: "b" }, { subject: "c", teamId: "c" }],
        teams: [{ teamId: "eu", won: true, roundsWon: 0 }, { teamId: "b", won: false, roundsWon: 0 }],
      }, "eu", {}, {});
    expect(p.stat).toMatchObject({ placar: "", rounds: null, score: null });
    expect(p.mapa).toBe("Jam");
    expect(p.jogadores[0].acs).toBe(1500);
    expect(gruposPartida(p).map((g) => g.titulo)).toEqual(["Jogadores"]);
  });
  it("JSON torto não derruba", () => {
    expect(parsePartida({ players: null, teams: 3, roundResults: "x" }, "eu", {}, {}).jogadores).toEqual([]);
  });
  it("histórico, RR, nomes que faltam e modos", () => {
    expect(parseHistorico(fixture("match_history")).map((h) => h.id)).toEqual(["m-1", "m-2", "m-3"]);
    expect(parseRr(fixture("competitive_updates"))).toEqual({ "m-1": 18, "m-3": -15, "m-zero": 0 });
    expect(semNome(fixture("match_details"))).toEqual(["outro-puuid"]);
    expect([nomeModo("swiftplay"), nomeModo(""), nomeModo("premier")]).toEqual(["Frenético", "Personalizado", "premier"]);
  });
  it("armas: rounds, rounds ganhos e abates só de arma", () => {
    const p = parsePartida(
      {
        matchInfo: {}, players: [{ subject: "eu", teamId: "Red" }, { subject: "z", teamId: "Red" }, { subject: "i", teamId: "Blue" }],
        teams: [],
        roundResults: [
          { winningTeam: "Red", playerStats: [{ subject: "eu", economy: { weapon: "VANDAL" } }] },
          { winningTeam: "Blue", playerStats: [{ subject: "eu", economy: { weapon: "vandal" } }] },
        ],
        kills: [
          { killer: "eu", finishingDamage: { damageType: "Weapon", damageItem: "Vandal" } },
          { killer: "eu", finishingDamage: { damageType: "Ability", damageItem: "x" } },
          { killer: "i", finishingDamage: { damageType: "Weapon", damageItem: "Vandal" } },
        ],
      }, "eu", {}, {});
    expect(p.stat.armas).toEqual({ vandal: { abates: 1, rounds: 2, roundsGanhos: 1 } });
    expect(p.stat.aliados).toEqual(["z"]);
    expect(p.stat.adversarios).toEqual(["i"]);
  });
});

describe("agregações", () => {
  it("por agente: vitórias, K/D, horas e ADR só de quem tem o dado", () => {
    const ps = [
      stat({ id: "1", k: 20, d: 10 }),
      stat({ id: "2", venceu: false, k: 10, d: 10, dano: 2000 }),
      stat({ id: "3", mapa: "haven", k: 10, d: 20 }),
      stat({ id: "4", mapa: "haven", k: 10, d: 10, dano: null, duracaoMs: null }),
      stat({ id: "5", agente: "sova" }),
    ];
    expect(porAgente(ps)[0]).toMatchObject({ chave: "jett", partidas: 4, vitoriasPct: 75, kd: 1, horas: 1.5, adr: 133 });
    expect(porMapa(ps.slice(0, 4)).map((m) => [m.chave, m.vitoriasPct])).toEqual([["haven", 100], ["bind", 50]]);
  });
  it("sem partidas não quebra", () => {
    expect(resumir([])).toMatchObject({ partidas: 0, kd: 0, vitoriasPct: null, hs: null, adr: null, rr: null, horas: null });
  });
  it("junta: servidor vence, Riot completa, sem horário sai", () => {
    const r = juntar([stat({ id: "1", inicio: 5, rr: null, k: 9 })], [stat({ id: "1", inicio: 5, rr: 18, placar: "13–9" }), stat({ id: "2", inicio: 9 }), stat({ id: "3", inicio: null })]);
    expect(r.map((p) => p.id)).toEqual(["2", "1"]);
    expect(r[1]).toMatchObject({ k: 9, rr: 18, placar: "13–9" });
  });
  it("armas, atos, funções, aliados, RR e filtro de modo", () => {
    expect(porArma([stat({ armas: { a: { abates: 5, rounds: 10, roundsGanhos: 6 } } }), stat({ armas: { a: { abates: 2, rounds: 0, roundsGanhos: 0 } } }), stat()]))
      .toEqual([{ arma: "a", abates: 7, rounds: 10, vitoriasPct: 60 }]);
    expect(porAto([stat({ temporada: "v", inicio: 1 }), stat({ temporada: "v", inicio: 2 }), stat({ temporada: "n", inicio: 3 })]).map((a) => a.chave)).toEqual(["n", "v"]);
    expect(porClasse([stat({ agente: Object.keys(agentes)[0] }), stat({ agente: "fora" })], agentes).map((c) => c.chave)).toEqual(["Duelista"]);
    const m = [{ id: "eu", puuid: "P0" }, { id: "ana", puuid: "P1" }, { id: "caio", puuid: null }];
    expect(porAliado([stat({ aliados: ["p1", "p0"] }), stat({ aliados: null })], m, "eu").map((a) => [a.membro.id, a.partidas])).toEqual([["ana", 1]]);
    expect(serieRr([stat({ inicio: 2, rr: -5 }), stat({ inicio: 1, rr: 20 }), stat({ inicio: 3, fila: "unrated", rr: 9 })])).toEqual([20, 15]);
    expect(["", "custom", "unrated"].map((f) => noModo(f, "personalizadas"))).toEqual([true, true, false]);
  });
});

it("elo como no app", () => {
  const n = fixture("mmr_normal");
  expect(parseElo(n, "aaaa-atual")).toEqual({ tier: 18, rr: 52, maiorTier: 19 });
  expect(parseElo(n, null)).toEqual({ tier: 18, rr: 52, maiorTier: 19 });
  expect(parseElo(n, "cccc-nova")).toBeNull();
  expect(parseElo(fixture("mmr_sem_ranqueada"), "aaaa-atual")).toBeNull();
});

it("maestria junta contrato, posse e nível novo, e ordena pelo novo", () => {
  const nivel = (uuid: string, doughCost?: number) => ({ reward: { type: "Spray", uuid, amount: 1 }, ...(doughCost ? { doughCost, isPurchasableWithDough: true } : {}) });
  const contrato = (uuid: string, ag: string) => ({ uuid, content: { relationType: "Agent", relationUuid: ag, chapters: [{ levels: [nivel(`${ag}-A`, 2000), nivel(`${ag}-B`, 2500)] }] } });
  const c = parseContratosAgente([contrato("C1", "JETT"), contrato("c2", "sova"), contrato("c3", "kayo"), { uuid: "p", content: { relationType: "Season" } }]);
  const r = montarMaestria(c, { Contracts: [{ ContractDefinitionID: "c1", ProgressionLevelReached: 1 }, { ContractDefinitionID: "c2", ProgressionLevelReached: 9 }] },
    { Bonsais: [{ BonsaiID: "Jett", Flourish: { LongLevel: 16, ShortLevel: 2 } }] }, new Set(["kayo-b"]));
  expect(r.map((m) => [m.agente, m.maestria, m.maestriaAto, m.premios.map((p) => p.tem), m.faltaKc])).toEqual([
    ["jett", 16, 2, [true, false], 2500],
    ["sova", null, null, [true, true], 0],
    ["kayo", null, null, [false, true], 2000],
  ]);
  expect(r[0].premios[1]).toEqual({ tipo: "Spray", uuid: "jett-b", quantidade: 1, kc: 2500, tem: false });
});

it("quem jogou com você: soma com, contra e vitórias juntos, mais recente primeiro", () => {
  const ps = [stat({ id: "m1", inicio: 1, aliados: ["A"], adversarios: ["b"] }), stat({ id: "m2", inicio: 2, aliados: ["c"], adversarios: ["a"], venceu: false }),
    stat({ id: "m0", inicio: 0, aliados: ["a"], adversarios: [], venceu: null }), stat({ inicio: 9 })];
  expect(quemJogou(ps)).toEqual([
    { puuid: "a", com: 2, contra: 1, vitorias: 1, derrotas: 0, ultima: 2, partida: "m2" },
    { puuid: "c", com: 1, contra: 0, vitorias: 0, derrotas: 1, ultima: 2, partida: "m2" },
    { puuid: "b", com: 0, contra: 1, vitorias: 0, derrotas: 0, ultima: 1, partida: "m1" },
  ]);
});

describe("lista de jogadores", () => {
  const j = (nome: string, com: number, contra: number, vitorias: number, ultima: number) =>
    ({ puuid: nome, nome: `${nome}#BR1`, com, contra, vitorias, derrotas: com - vitorias, ultima, partida: "m" });
  const todos = [j("Ána", 1, 1, 1, 9), j("bia", 3, 0, 1, 5), j("Caio", 0, 4, 0, 7), j("duda", 2, 0, 2, 1)];
  const nicks = (f: Partial<FiltroJogadores>) => filtrarJogadores(todos, { busca: "", lado: "todos", minimo: 1, ordem: "ultima", desc: true, ...f }).map((x) => x.puuid);
  it("duas vezes ou mais conta só o lado escolhido", () => {
    expect(nicks({ minimo: 2 })).toEqual(["Ána", "Caio", "bia", "duda"]);
    expect(nicks({ minimo: 2, lado: "com" })).toEqual(["bia", "duda"]);
    expect(nicks({ minimo: 2, lado: "contra" })).toEqual(["Caio"]);
    expect(nicks({ lado: "contra" })).toEqual(["Ána", "Caio"]);
  });
  it("busca sem acento e ordena nos dois sentidos; sem partida juntos fica no fim", () => {
    expect(nicks({ busca: " ana#br" })).toEqual(["Ána"]);
    expect(nicks({ ordem: "nome", desc: false })).toEqual(["Ána", "bia", "Caio", "duda"]);
    expect(nicks({ ordem: "com" })).toEqual(["bia", "duda", "Ána", "Caio"]);
    expect(nicks({ ordem: "vitorias" })).toEqual(["duda", "Ána", "bia", "Caio"]);
    expect(nicks({ ordem: "vitorias", desc: false })).toEqual(["bia", "duda", "Ána", "Caio"]);
  });
  it("destaques: parceiro, melhor dupla com pelo menos 3 partidas e rival", () => {
    const d = destaquesJogadores([...todos, j("edu", 3, 1, 3, 0)]);
    expect([d.parceiro?.puuid, d.dupla?.puuid, d.rival?.puuid]).toEqual(["bia", "edu", "Caio"]);
    expect(destaquesJogadores([j("a", 1, 1, 1, 1)])).toEqual({ parceiro: null, dupla: null, rival: null });
  });
});

it("fichas: card e elo de cada jogador da partida", () => {
  expect(parseFichas({ players: [{ subject: "A1", playerCard: "CARD", competitiveTier: 18 }, { subject: "b", competitiveTier: 0 }, {}] }))
    .toEqual([{ puuid: "a1", card: "card", tier: 18 }, { puuid: "b", card: null, tier: 0 }]);
});

it("placar visto pelo lado de outro jogador", () => {
  const p = parsePartida(fixture("match_details"), "rival-puuid", mapas, agentes);
  expect(p.stat.placar).toBe("9–13");
  expect(gruposPartida(p, "Rival").map((g) => g.titulo)).toEqual(["Time de Rival", "Outro time"]);
});

it("elo de cada jogador na partida; sem o campo, 0", () => {
  const p = parsePartida({ players: [{ subject: "A", competitiveTier: 14 }, { subject: "b" }] }, "a", {}, {});
  expect(p.jogadores.map((j) => j.tier)).toEqual([14, 0]);
});
