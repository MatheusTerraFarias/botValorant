import { describe, it, expect } from "vitest";
import { gerarChaveApp, hashChave } from "./chave-app";

describe("chave do app", () => {
  it("hashChave é sha256 hex", () => {
    expect(hashChave("abc")).toBe(
      "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
    );
  });
  it("gerarChaveApp devolve 32 bytes e o hash correspondente", () => {
    const { chave, hash } = gerarChaveApp();
    expect(hash).toBe(hashChave(chave));
    expect(Buffer.from(chave, "base64url").length).toBe(32);
  });
});
