import { readFileSync } from "node:fs";
import { expect, it } from "vitest";
import { parsePartida } from "./partidas";
import { cena, parseReplay, relogio } from "./replay";

const json = JSON.parse(readFileSync("../app-android/app/src/test/resources/replay.json", "utf8"));
const mini = { imagem: "mini", xm: 0.0001, ym: -0.0001, xs: 0.5, ys: 0.5 };
const mapa = "/game/maps/ascent/ascent";

it("replay: abates, plantio e desarme em ordem, com as posições em % do mapa", () => {
  const [r1, r2] = parseReplay(json, mini);
  expect(r1).toEqual([
    { ms: 10000, tipo: "abate", quem: null, vitima: "eu", arma: null, com: "Habilidade", x: 60, y: 50, vivos: [] },
    { ms: 20000, tipo: "plantou", quem: "rival", vitima: null, arma: null, com: "B", x: 70, y: 40, vivos: [{ puuid: "eu", x: 50, y: 50 }] },
    { ms: 30000, tipo: "abate", quem: "eu", vitima: "rival", arma: "9c82e19d-4575-0200-1a81-3eacf00cf872", com: "", x: 50, y: 60, vivos: [{ puuid: "eu", x: 70, y: 40 }] },
    { ms: 50000, tipo: "desarmou", quem: "eu", vitima: null, arma: null, com: "", x: 50, y: 50, vivos: [] },
  ]);
  expect(r2).toEqual([]);
});
it("partida leva o replay e o lado de cada round; sem mapa com escala não há replay", () => {
  const info = { nome: "Ascent", splash: null, faixa: null };
  const p = parsePartida(json, "eu", { [mapa]: { ...info, mini } }, {});
  expect(p.replay?.imagem).toBe("mini");
  expect(p.replay?.rounds.map((m) => m.length)).toEqual([4, 0]);
  expect(p.rounds.map((r) => r.atacando)).toEqual([true, false]);
  expect(parsePartida(json, "eu", { [mapa]: info }, {}).replay).toBeNull();
  expect(parsePartida(json, "ninguem", { [mapa]: { ...info, mini } }, {}).replay).toBeNull();
});
it("relógio do round", () => expect([relogio(0), relogio(9900), relogio(90419)]).toEqual(["0:00", "0:09", "1:30"]));
it("cena: quem morreu fica marcado até reaparecer vivo, e a spike aparece depois do plantio", () => {
  const [r1] = parseReplay(json, mini);
  expect(cena(r1, 0)).toEqual({ vivos: [], mortos: [{ puuid: "eu", x: 60, y: 50 }], spike: null });
  // Reviveu: está entre os vivos do plantio, então sai dos mortos.
  expect(cena(r1, 1)).toEqual({ vivos: [{ puuid: "eu", x: 50, y: 50 }], mortos: [], spike: { x: 70, y: 40 } });
  // Desarme sem posições: ficam as do momento anterior.
  expect(cena(r1, 3)).toEqual({ vivos: [{ puuid: "eu", x: 70, y: 40 }], mortos: [{ puuid: "rival", x: 50, y: 60 }], spike: { x: 70, y: 40 } });
});
