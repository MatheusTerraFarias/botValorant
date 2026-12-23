import { expect, it, vi } from "vitest";
import { type Artes, cartaoPronto } from "./chat-site";

vi.mock("./supabase", () => ({ chamar: vi.fn() }));
const artes: Artes = {
  mapas: { "/mapa/x": { nome: "Ascent", splash: null, faixa: "faixa.png" } },
  agentes: { jett: { nome: "Jett", icone: "jett.png", classe: null } },
  tiers: { 18: { nome: "Diamante 1", imagem: "d1.png" } },
  skins: { s1: { nome: "Vandal Origem", imagem: "v.png" } },
};

it("partida: ids em maiúsculas também acham a arte; RR só no competitivo", () => {
  const c = { partida: "p1", fila: "competitive", mapa: "/Mapa/X", agente: "JETT", venceu: false, k: 11, d: 17, a: 4, rr: -18, hs: 19 };
  expect(cartaoPronto("partida", c, artes)).toEqual({
    titulo: "Derrota", tom: "ruim", detalhe: "Ascent · Competitivo", imagem: "jett.png", fundo: "faixa.png", partida: "p1",
    numeros: [["K/D/A", "11/17/4", ""], ["HS", "19%", ""], ["RR", "−18", "ruim"]],
  });
  expect(cartaoPronto("partida", { ...c, fila: "unrated", venceu: null }, artes)).toMatchObject({ titulo: "Empate", tom: "", numeros: [["K/D/A", "11/17/4", ""], ["HS", "19%", ""]] });
});
it("números, maestria e loja", () => {
  expect(cartaoPronto("numeros", { kd: 1.234, hs: 27, vitorias: null, partidas: 1, rrSemana: 48, tier: 18, rr: 40 }, artes)).toMatchObject({ titulo: "Minha semana", detalhe: "Diamante 1, 40 RR · 1 partida", imagem: "d1.png", numeros: [["K/D", "1,23", ""], ["HS", "27%", ""], ["Vitórias", "—", ""], ["RR", "+48", "bom"]] });
  expect(cartaoPronto("maestria", { agente: "jett", nivel: 16 }, artes)).toMatchObject({ titulo: "Jett", detalhe: "Maestria 16" });
  expect(cartaoPronto("loja", { skin: "S1", preco: 1775 }, artes)).toMatchObject({ titulo: "Vandal Origem", detalhe: "Na loja de hoje por 1.775 VP", larga: true, skin: "s1" });
});
it("tipo que o site não conhece e cartão torto não quebram", () => {
  expect(cartaoPronto("coisa", { x: 1 }, artes)).toBeNull();
  expect(cartaoPronto("partida", null, artes)).toBeNull();
  expect(cartaoPronto("partida", {}, artes)).toMatchObject({ detalhe: "Mapa · Partida", imagem: null });
});
