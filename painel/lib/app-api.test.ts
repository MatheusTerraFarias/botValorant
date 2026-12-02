import { describe, it, expect, vi, beforeEach } from "vitest";

const m = vi.hoisted(() => ({
  usarConvite: vi.fn(),
  ligarConviteConta: vi.fn(),
  inserirContaApp: vi.fn(),
  assumirConta: vi.fn(),
  contaPorChave: vi.fn(),
  atualizarSsidPorChave: vi.fn(),
  historicoDaConta: vi.fn(),
}));
vi.mock("./convites", async () => {
  const real = await vi.importActual<typeof import("./convites")>("./convites");
  return { ...real, usarConvite: m.usarConvite, ligarConviteConta: m.ligarConviteConta };
});
vi.mock("./contas", () => ({
  inserirContaApp: m.inserirContaApp,
  assumirConta: m.assumirConta,
  contaPorChave: m.contaPorChave,
  atualizarSsidPorChave: m.atualizarSsidPorChave,
}));
vi.mock("./historico", () => ({ historicoDaConta: m.historicoDaConta }));

import { conectar, atualizar, estado, historico } from "./app-api";
import { hashChave } from "./chave-app";

const ssid = "x".repeat(40);
const convite = (conta_id: string | null = null) => ({
  codigo: "K7P2QX9M",
  nome: "Ana",
  expira_em: "2099-01-01T00:00:00Z",
  conta_id,
});

beforeEach(() => {
  Object.values(m).forEach((f) => f.mockReset());
  vi.restoreAllMocks();
});

describe("conectar", () => {
  it("convite novo cria conta e liga o convite", async () => {
    m.usarConvite.mockResolvedValue(convite());
    m.inserirContaApp.mockResolvedValue("c9");
    const r = await conectar({ codigo: "k7p2-qx9m", ssid });
    expect(r.status).toBe(200);
    const [nome, s, hash] = m.inserirContaApp.mock.calls[0];
    expect(nome).toBe("Ana");
    expect(s).toBe(ssid);
    const corpo = r.corpo as { nome: string; chave: string };
    expect(corpo.nome).toBe("Ana");
    expect(hashChave(corpo.chave)).toBe(hash);
    expect(m.usarConvite).toHaveBeenCalledWith("K7P2QX9M");
    expect(m.ligarConviteConta).toHaveBeenCalledWith("K7P2QX9M", "c9");
  });
  it("convite com conta_id assume a conta", async () => {
    m.usarConvite.mockResolvedValue(convite("c1"));
    m.assumirConta.mockResolvedValue(true);
    const r = await conectar({ codigo: "K7P2QX9M", ssid });
    expect(r.status).toBe(200);
    expect(m.assumirConta.mock.calls[0][0]).toBe("c1");
    expect(m.inserirContaApp).not.toHaveBeenCalled();
  });
  it("convite inválido dá 403", async () => {
    m.usarConvite.mockResolvedValue(null);
    expect(await conectar({ codigo: "K7P2QX9M", ssid })).toEqual({
      status: 403,
      corpo: { erro: "convite inválido" },
    });
    expect(m.inserirContaApp).not.toHaveBeenCalled();
  });
  it("assumirConta false dá 403", async () => {
    m.usarConvite.mockResolvedValue(convite("c1"));
    m.assumirConta.mockResolvedValue(false);
    expect((await conectar({ codigo: "K7P2QX9M", ssid })).status).toBe(403);
  });
  it("entrada inválida dá 400", async () => {
    const ruim = { status: 400, corpo: { erro: "dados inválidos" } };
    expect(await conectar({ codigo: "abc", ssid })).toEqual(ruim);
    expect(await conectar({ codigo: "K7P2QX9M", ssid: "  " })).toEqual(ruim);
    expect(await conectar(null)).toEqual(ruim);
    expect(m.usarConvite).not.toHaveBeenCalled();
  });
  it("erro do Supabase dá 500 sem vazar ssid", async () => {
    const spy = vi.spyOn(console, "error").mockImplementation(() => {});
    m.usarConvite.mockRejectedValue(new Error(`falhou ${ssid}`));
    const r = await conectar({ codigo: "K7P2QX9M", ssid });
    expect(r).toEqual({ status: 500, corpo: { erro: "tente de novo" } });
    expect(spy).toHaveBeenCalled();
    expect(JSON.stringify(spy.mock.calls)).not.toContain(ssid);
  });
});

describe("atualizar", () => {
  const chave = "k".repeat(43);
  it("chave desconhecida dá 404", async () => {
    m.atualizarSsidPorChave.mockResolvedValue(null);
    expect(await atualizar({ chave, ssid })).toEqual({
      status: 404,
      corpo: { erro: "conta não encontrada" },
    });
  });
  it("chave conhecida dá 200", async () => {
    m.atualizarSsidPorChave.mockResolvedValue("Ana");
    expect(await atualizar({ chave, ssid })).toEqual({ status: 200, corpo: { nome: "Ana" } });
    expect(m.atualizarSsidPorChave).toHaveBeenCalledWith(hashChave(chave), ssid);
  });
  it("chave curta dá 400", async () => {
    expect((await atualizar({ chave: "curta", ssid })).status).toBe(400);
  });
});

describe("estado", () => {
  const chave = "k".repeat(43);
  it("repassa a conta", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "expirado", ativo: false });
    expect(await estado({ chave })).toEqual({
      status: 200,
      corpo: { nome: "Ana", status: "expirado", ativo: false },
    });
  });
  it("desconhecida dá 404", async () => {
    m.contaPorChave.mockResolvedValue(null);
    expect((await estado({ chave })).status).toBe(404);
  });
});

describe("historico", () => {
  const chave = "k".repeat(43);
  const dias = [
    { data: "2026-12-02", diaria: [{ id: "s1", preco: 875 }], mercado: null, acessorios: null },
    { data: "2026-12-01", diaria: [], mercado: [], acessorios: null },
  ];
  it("chave válida devolve os dias da conta", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true });
    m.historicoDaConta.mockResolvedValue(dias);
    expect(await historico({ chave })).toEqual({ status: 200, corpo: { dias } });
    expect(m.contaPorChave).toHaveBeenCalledWith(hashChave(chave));
    expect(m.historicoDaConta).toHaveBeenCalledWith("c1");
  });
  it("chave desconhecida dá 404", async () => {
    m.contaPorChave.mockResolvedValue(null);
    expect(await historico({ chave })).toEqual({ status: 404, corpo: { erro: "conta não encontrada" } });
    expect(m.historicoDaConta).not.toHaveBeenCalled();
  });
  it("chave inválida dá 400", async () => {
    expect((await historico({ chave: "curta" })).status).toBe(400);
    expect((await historico(null)).status).toBe(400);
    expect(m.contaPorChave).not.toHaveBeenCalled();
  });
  it("erro do Supabase dá 500 sem vazar a chave", async () => {
    const spy = vi.spyOn(console, "error").mockImplementation(() => {});
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true });
    m.historicoDaConta.mockRejectedValue(new Error(`falhou ${chave}`));
    expect(await historico({ chave })).toEqual({ status: 500, corpo: { erro: "tente de novo" } });
    expect(JSON.stringify(spy.mock.calls)).not.toContain(chave);
  });
});
