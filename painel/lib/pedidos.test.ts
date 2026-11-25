import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { criarPedido, pedidoEmAndamento, ultimoPedido, type Pedido } from "./pedidos";

const fetchMock = vi.fn();
beforeEach(() => {
  process.env.SUPABASE_URL = "https://abc.supabase.co/";
  process.env.SUPABASE_KEY = "chave-secreta";
  fetchMock.mockReset();
  fetchMock.mockResolvedValue(new Response("[]", { status: 200 }));
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

const agora = Date.parse("2026-11-25T12:00:00Z");
const ped = (status: Pedido["status"], minAtras: number): Pedido => ({
  id: 1,
  criado_em: new Date(agora - minAtras * 60_000).toISOString(),
  status,
  terminado_em: null,
  msg: null,
});

describe("pedidoEmAndamento", () => {
  it("pendente recente é true", () => expect(pedidoEmAndamento(ped("pendente", 2), agora)).toBe(true));
  it("rodando recente é true", () => expect(pedidoEmAndamento(ped("rodando", 5), agora)).toBe(true));
  it("pendente velho é false", () => expect(pedidoEmAndamento(ped("pendente", 10), agora)).toBe(false));
  it("rodando velho é false", () => expect(pedidoEmAndamento(ped("rodando", 30), agora)).toBe(false));
  it("feito é false", () => expect(pedidoEmAndamento(ped("feito", 1), agora)).toBe(false));
  it("null é false", () => expect(pedidoEmAndamento(null, agora)).toBe(false));
});

describe("pedidos", () => {
  it("criarPedido faz POST em pedidos_envio", async () => {
    await criarPedido();
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe("https://abc.supabase.co/rest/v1/pedidos_envio");
    expect(init.method).toBe("POST");
    expect(init.headers.Prefer).toBe("return=minimal");
    expect(JSON.parse(init.body)).toEqual({});
  });
  it("ultimoPedido ordena por criado_em desc limit 1", async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify([ped("feito", 1)]), { status: 200 }));
    const p = await ultimoPedido();
    expect(fetchMock.mock.calls[0][0]).toContain("order=criado_em.desc&limit=1");
    expect(p?.status).toBe("feito");
  });
  it("ultimoPedido sem linhas devolve null", async () => {
    expect(await ultimoPedido()).toBeNull();
  });
});
