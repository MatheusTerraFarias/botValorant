import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import {
  gerarCodigo,
  formatarCodigo,
  normalizarCodigo,
  usarConvite,
  criarConvite,
} from "./convites";

const fetchMock = vi.fn();
beforeEach(() => {
  process.env.SUPABASE_URL = "https://abc.supabase.co/";
  process.env.SUPABASE_KEY = "chave-secreta";
  fetchMock.mockReset();
  fetchMock.mockResolvedValue(new Response("[]", { status: 200 }));
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

describe("código de convite", () => {
  it("gerarCodigo usa só o alfabeto", () => {
    for (let i = 0; i < 200; i++) {
      expect(gerarCodigo()).toMatch(/^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{8}$/);
    }
  });
  it("normalizarCodigo aceita espaço, hífen e minúsculas", () => {
    expect(normalizarCodigo("k7p2 qx9m")).toBe("K7P2QX9M");
    expect(normalizarCodigo("K7P2-QX9M")).toBe("K7P2QX9M");
  });
  it("normalizarCodigo rejeita tamanho errado e caractere fora do alfabeto", () => {
    expect(normalizarCodigo("K7P2QX9")).toBeNull();
    expect(normalizarCodigo("K7P2QX90")).toBeNull();
  });
  it("formatarCodigo põe hífen", () => expect(formatarCodigo("K7P2QX9M")).toBe("K7P2-QX9M"));
});

describe("convites", () => {
  it("usarConvite faz PATCH condicional e devolve null se nada casou", async () => {
    expect(await usarConvite("K7P2QX9M")).toBeNull();
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toContain("codigo=eq.K7P2QX9M");
    expect(url).toContain("usado_em=is.null");
    expect(url).toContain("expira_em=gt.");
    expect(init.method).toBe("PATCH");
    expect(init.headers.Prefer).toBe("return=representation");
  });
  it("usarConvite devolve a linha", async () => {
    const linha = { codigo: "K7P2QX9M", nome: "Ana", expira_em: "x", conta_id: null };
    fetchMock.mockResolvedValue(new Response(JSON.stringify([linha]), { status: 200 }));
    expect(await usarConvite("K7P2QX9M")).toEqual(linha);
  });
  it("criarConvite faz POST com expiração em 7 dias", async () => {
    const codigo = await criarConvite("Ana", null);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe("https://abc.supabase.co/rest/v1/convites");
    expect(init.method).toBe("POST");
    const body = JSON.parse(init.body);
    expect(body.nome).toBe("Ana");
    expect(body.conta_id).toBeNull();
    expect(body.codigo).toBe(codigo);
    expect(codigo).toMatch(/^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{8}$/);
    const esperado = Date.now() + 7 * 24 * 3600_000;
    expect(Math.abs(Date.parse(body.expira_em) - esperado)).toBeLessThan(60_000);
  });
});
