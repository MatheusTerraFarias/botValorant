import { describe, expect, it } from "vitest";
import { type Mensagem, abreBloco, horaDe, juntar, rotuloDoDia } from "./chat-lista";

const m = (id: number, extra: Partial<Mensagem> = {}): Mensagem => ({ id, conta: "a", nome: "Ana", voce: false, tipo: "texto", texto: "oi", cartao: null, em: "2026-12-23T13:00:00Z", ...extra });
const pagina = (mensagens: Mensagem[], apagadas: number[] = []) => ({ mensagens, apagadas, modera: false, silenciada: false });

describe("juntar", () => {
  it("põe em ordem, sem repetir, e tira as apagadas", () => {
    expect(juntar([m(2), m(3)], pagina([m(3), m(1), m(4)], [2])).map((x) => x.id)).toEqual([1, 3, 4]);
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
