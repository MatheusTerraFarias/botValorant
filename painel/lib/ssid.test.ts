import { describe, expect, it } from "vitest";
import { normalizarSsid } from "./ssid";

describe("normalizarSsid", () => {
  it("mantém valor simples", () => expect(normalizarSsid("abc")).toBe("abc"));
  it("remove prefixo ssid=", () => expect(normalizarSsid("ssid=abc")).toBe("abc"));
  it("remove aspas", () => {
    expect(normalizarSsid('"abc"')).toBe("abc");
    expect(normalizarSsid("'abc'")).toBe("abc");
  });
  it("remove prefixo maiúsculo, ; final e espaços", () =>
    expect(normalizarSsid("  SSID=abc ; ")).toBe("abc"));
  it("vazio continua vazio", () => expect(normalizarSsid('  ssid=""; ')).toBe(""));
});
