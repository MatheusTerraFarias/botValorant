import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { listarContas, trocarCookie, removerConta } from "./contas";

const fetchMock = vi.fn();

beforeEach(() => {
  process.env.SUPABASE_URL = "https://abc.supabase.co/";
  process.env.SUPABASE_KEY = "chave-secreta";
  fetchMock.mockReset();
  fetchMock.mockResolvedValue(new Response("[]", { status: 200 }));
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

describe("contas", () => {
  it("listarContas não pede ssid e manda os dois headers", async () => {
    await listarContas();
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toContain("https://abc.supabase.co/rest/v1/contas?");
    expect(url).not.toContain("ssid");
    expect(url).toContain("order=criado_em.asc");
    expect(init.headers.apikey).toBe("chave-secreta");
    expect(init.headers.Authorization).toBe("Bearer chave-secreta");
  });
  it("trocarCookie faz PATCH com ssid, status novo e status_msg null", async () => {
    await trocarCookie("id-1", "novo-ssid");
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toContain("id=eq.id-1");
    expect(init.method).toBe("PATCH");
    expect(JSON.parse(init.body)).toEqual({
      ssid: "novo-ssid",
      status: "novo",
      status_msg: null,
    });
  });
  it("removerConta faz DELETE id=eq.X", async () => {
    await removerConta("id-2");
    const [url, init] = fetchMock.mock.calls[0];
    expect(init.method).toBe("DELETE");
    expect(url).toContain("id=eq.id-2");
  });
  it("erro não vaza a chave", async () => {
    fetchMock.mockResolvedValue(new Response("x", { status: 500 }));
    const erro = await listarContas().then(
      () => null,
      (e: Error) => e,
    );
    expect(erro?.message).toMatch(/500/);
    expect(erro?.message).not.toContain("chave-secreta");
  });
});
