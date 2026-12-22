import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { registrarDispositivo, criarPedidoPush, pedidoPushRecente } from "./push";

const fetchMock = vi.fn();

beforeEach(() => {
  process.env.SUPABASE_URL = "https://abc.supabase.co/";
  process.env.SUPABASE_KEY = "chave-secreta";
  fetchMock.mockReset();
  fetchMock.mockResolvedValue(new Response("[]", { status: 200 }));
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

describe("push", () => {
  it("registrarDispositivo faz upsert pelo token", async () => {
    await registrarDispositivo("tok-123", "c1");
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe("https://abc.supabase.co/rest/v1/dispositivos?on_conflict=token");
    expect(init.method).toBe("POST");
    expect(init.headers.Prefer).toBe("resolution=merge-duplicates,return=minimal");
    const corpo = JSON.parse(init.body);
    expect(corpo.token).toBe("tok-123");
    expect(corpo.conta_id).toBe("c1");
  });
  it("criarPedidoPush cria o pedido do tipo e da conta", async () => {
    await criarPedidoPush("atualizacao", "c1");
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe("https://abc.supabase.co/rest/v1/pedidos_push");
    expect(JSON.parse(init.body)).toEqual({ tipo: "atualizacao", conta_id: "c1" });
  });
  it("pedidoPushRecente olha os últimos segundos", async () => {
    expect(await pedidoPushRecente("atualizacao", 60)).toBe(false);
    expect(fetchMock.mock.calls[0][0]).toContain("pedidos_push?tipo=eq.atualizacao&criado_em=gt.");
    fetchMock.mockResolvedValue(new Response('[{"id":1}]', { status: 200 }));
    expect(await pedidoPushRecente("atualizacao", 60)).toBe(true);
  });
});
