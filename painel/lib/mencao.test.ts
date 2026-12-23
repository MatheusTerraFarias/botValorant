import { describe, expect, it } from "vitest";
import { marcar, pedacos, sugestoes } from "./mencao";

const nomes = ["Ana", "Ana Nova", "x.(Ç)", "Bruno"];
const sugere = (t: string, cursor = t.length) => sugestoes(t, cursor, nomes);

describe("marcar alguém no chat", () => {
  it("sugere quem começa com o que foi escrito depois da arroba", () => {
    expect(sugere("@")).toEqual(nomes);
    expect(sugere("bora @an")).toEqual(["Ana", "Ana Nova"]);
    expect(sugere("@ana n")).toEqual(["Ana Nova"]);
    expect(sugere("oi @bru, vem", 7)).toEqual(["Bruno"]);
    for (const t of ["oi @zé", "@Bruno vem", "eu@", ""]) expect(sugere(t)).toEqual([]);
  });
  it("troca só o pedaço escrito e deixa o cursor depois do nome", () => {
    expect(marcar("bora @an", 8, "Ana Nova")).toEqual(["bora @Ana Nova ", 15]);
    expect(marcar("oi @bru vem", 7, "Bruno")).toEqual(["oi @Bruno vem", 10]);
  });
  it("destaca o nome inteiro, sem ligar para maiúsculas", () => {
    expect(pedacos("@ana nova e @Bruno!", nomes)).toEqual(["", "@ana nova", " e ", "@Bruno", "!"]);
    expect(pedacos("e aí @X.(ç) vem", nomes)[1]).toBe("@X.(ç)");
    expect(pedacos("@Anabela e Ana", nomes)).toEqual(["@Anabela e Ana"]);
    expect(pedacos("@ana", [])).toEqual(["@ana"]);
  });
});
