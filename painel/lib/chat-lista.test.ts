import { describe, expect, it } from "vitest";
import { LIMITE_PUXADA, puxada, type Mensagem, abreBloco, horaDe, juntar, rotuloDoDia, trecho } from "./chat-lista";

const m = (id: number, extra: Partial<Mensagem> = {}): Mensagem => ({ id, conta: "a", nome: "Ana", voce: false, tipo: "texto", texto: "oi", cartao: null, em: "2026-12-23T13:00:00Z", ...extra });
const pagina = (mensagens: Mensagem[], apagadas: number[] = []) => ({ mensagens, apagadas, modera: false, silenciada: false });

describe("juntar", () => {
  it("põe em ordem, sem repetir, e tira as apagadas", () => {
    expect(juntar([m(2), m(3)], pagina([m(3), m(1), m(4)], [2])).map((x) => x.id)).toEqual([1, 3, 4]);
  });
  it("a resposta a uma apagada deixa de mostrar o texto", () => {
    const resposta = { id: 2, nome: "Bia", voce: false, tipo: "texto", texto: "segredo" };
    const [r] = juntar([m(3, { resposta })], pagina([], [2]));
    expect(r.resposta).toEqual({ id: 2, nome: null, voce: false, tipo: null, texto: null });
    expect(trecho(r.resposta!)).toBe("Mensagem apagada");
  });
  it("o trecho de um cartão diz o que ele é", () => {
    expect(trecho({ tipo: "texto", texto: "oi" })).toBe("oi");
    expect(trecho({ tipo: "partida", texto: null })).toBe("Partida");
    expect(trecho({ tipo: "novo", texto: null })).toBe("Mensagem");
  });
});

describe("dia, hora e blocos no fuso de Brasília", () => {
  const agora = Date.parse("2026-12-23T15:00:00Z");
  it("Hoje, Ontem e a data", () => {
    expect(rotuloDoDia("2026-12-23T03:00:00Z", agora)).toBe("Hoje");
    expect(rotuloDoDia("2026-12-23T02:59:00Z", agora)).toBe("Ontem");
    expect(rotuloDoDia("2026-12-20T12:00:00Z", agora)).toBe("20/12");
    expect(horaDe("2026-12-23T13:05:00Z")).toBe("10:05");
  });
  it("mostra o nome de novo quando muda a pessoa, passa tempo ou veio um aviso", () => {
    expect(abreBloco(undefined, m(1))).toBe(true);
    expect(abreBloco(m(1), m(2, { em: "2026-12-23T13:04:00Z" }))).toBe(false);
    expect(abreBloco(m(1), m(2, { em: "2026-12-23T13:06:00Z" }))).toBe(true);
    expect(abreBloco(m(1), m(2, { conta: "b" }))).toBe(true);
    expect(abreBloco(m(1, { tipo: "sistema" }), m(2))).toBe(true);
  });
});

it("arrastar para responder: só para a direita, com folga no começo e um fim", () => {
  expect(puxada(-80)).toBe(0);
  expect(puxada(8)).toBe(0); // o dedo treme ao tocar
  expect(puxada(40)).toBeLessThan(LIMITE_PUXADA);
  expect(puxada(70)).toBeGreaterThanOrEqual(LIMITE_PUXADA);
  expect(puxada(900)).toBe(puxada(500));
});
