import { describe, it, expect } from "vitest";
import { criarToken, tokenValido, senhaCorreta } from "./sessao";

const SEGREDO = "x".repeat(40);
const DIA = 24 * 60 * 60 * 1000;

describe("sessao", () => {
  it("token recém-criado é válido", () => {
    expect(tokenValido(criarToken(SEGREDO), SEGREDO)).toBe(true);
  });
  it("token adulterado é inválido", () => {
    const [exp, sig] = criarToken(SEGREDO).split(".");
    expect(tokenValido(`${Number(exp) + 1000}.${sig}`, SEGREDO)).toBe(false);
    expect(tokenValido(`${exp}.${sig.slice(0, -1) + (sig.endsWith("0") ? "1" : "0")}`, SEGREDO)).toBe(false);
    expect(tokenValido("lixo", SEGREDO)).toBe(false);
    expect(tokenValido(undefined, SEGREDO)).toBe(false);
    expect(tokenValido("", SEGREDO)).toBe(false);
  });
  it("token expirado é inválido", () => {
    const t = criarToken(SEGREDO, 1_000_000);
    expect(tokenValido(t, SEGREDO, 1_000_000 + 29 * DIA)).toBe(true);
    expect(tokenValido(t, SEGREDO, 1_000_000 + 31 * DIA)).toBe(false);
  });
  it("segredo errado é inválido", () => {
    expect(tokenValido(criarToken(SEGREDO), "y".repeat(40))).toBe(false);
  });
  it("senhaCorreta", () => {
    expect(senhaCorreta("abc", "abc")).toBe(true);
    expect(senhaCorreta("abd", "abc")).toBe(false);
    expect(senhaCorreta("", "abc")).toBe(false);
  });
});
