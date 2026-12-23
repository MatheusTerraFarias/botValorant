import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { historicoDaConta } from "./historico";

const fetchMock = vi.fn();
beforeEach(() => {
  process.env.SUPABASE_URL = "https://abc.supabase.co/";
  process.env.SUPABASE_KEY = "chave-secreta";
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

describe("historicoDaConta", () => {
  it("busca os últimos 365 dias da conta, do mais novo ao mais velho", async () => {
    const linhas = [
      { data: "2026-12-02", diaria: [{ id: "s1", preco: 875 }], mercado: null, acessorios: null },
    ];
    fetchMock.mockResolvedValue(new Response(JSON.stringify(linhas), { status: 200 }));
    expect(await historicoDaConta("c1")).toEqual(linhas);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe(
      "https://abc.supabase.co/rest/v1/historico_loja" +
        "?conta_id=eq.c1&select=data,diaria,mercado,acessorios&order=data.desc&limit=365",
    );
    expect(init.method).toBe("GET");
    expect(init.headers.apikey).toBe("chave-secreta");
  });
  it("respeita o número de dias", async () => {
    fetchMock.mockResolvedValue(new Response("[]", { status: 200 }));
    await historicoDaConta("c1", 7);
    expect(fetchMock.mock.calls[0][0]).toContain("&limit=7");
  });
  it("erro do Supabase propaga", async () => {
    fetchMock.mockResolvedValue(new Response("x", { status: 500 }));
    await expect(historicoDaConta("c1")).rejects.toThrow();
  });
});
