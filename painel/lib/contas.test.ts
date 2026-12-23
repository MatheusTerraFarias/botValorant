import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import {
  listarContas,
  trocarCookie,
  removerConta,
  contaPorChave,
  assumirConta,
  atualizarSsidDaMesmaConta,
  inserirContaApp,
  alternarAtivo,
  contasEsperando,
  decidirConta,
  pedirEntrada,
} from "./contas";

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

const DONA = { id: "c1", nome: "Ana", status: "ok", ativo: true };

describe("aprovação de conta nova", () => {
  it("lista só quem espera, sem dados do login", async () => {
    fetchMock.mockResolvedValue(new Response('[{"id":"c9","nome":"Zeus"}]', { status: 200 }));
    expect(await contasEsperando()).toEqual([{ id: "c9", nome: "Zeus" }]);
    expect(fetchMock.mock.calls[0][0]).toContain("?esperando=eq.true&select=id,nome&");
  });
  it("pedir para entrar só vale para quem está fora e ainda não pediu", async () => {
    fetchMock.mockResolvedValueOnce(new Response('[{"id":"c9"}]', { status: 200 }));
    expect(await pedirEntrada("c9")).toBe(true);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toContain("id=eq.c9&ativo=eq.false&esperando=eq.false");
    expect(JSON.parse(init.body)).toEqual({ esperando: true });
    fetchMock.mockResolvedValueOnce(new Response("[]", { status: 200 }));
    expect(await pedirEntrada("c9")).toBe(false);
  });
  it("decidir só pega conta que ainda espera", async () => {
    fetchMock.mockResolvedValueOnce(new Response('[{"id":"c9"}]', { status: 200 }));
    expect(await decidirConta("c9", true)).toBe(true);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toContain("id=eq.c9&esperando=eq.true");
    expect(JSON.parse(init.body)).toEqual({ ativo: true, esperando: false });
    fetchMock.mockResolvedValueOnce(new Response("[]", { status: 200 }));
    expect(await decidirConta("c9", false)).toBe(false);
  });
  it("ativar ou pausar no painel também tira da espera", async () => {
    await alternarAtivo("c9", false);
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ ativo: false, esperando: false });
  });
});

describe("contas do app", () => {
  it("contaPorChave filtra pelo hash e devolve null sem linhas", async () => {
    expect(await contaPorChave("h123")).toBeNull();
    expect(fetchMock.mock.calls[0][0]).toContain("/chaves_app?hash=eq.h123");
  });
  it("contaPorChave devolve a linha", async () => {
    const l = { id: "1", nome: "Ana", status: "ok", ativo: true };
    fetchMock.mockResolvedValue(new Response(JSON.stringify([{ contas: l }]), { status: 200 }));
    expect(await contaPorChave("h123")).toEqual(l);
  });
  it("assumirConta devolve false com [] e true com linha", async () => {
    expect(await assumirConta("id-1", "ssid", "h")).toBe(false);
    const init = fetchMock.mock.calls[0][1];
    expect(init.method).toBe("PATCH");
    expect(JSON.parse(init.body)).toEqual({
      ssid: "ssid",
      status: "novo",
      status_msg: null,
      chave_app_hash: "h",
    });
    fetchMock.mockResolvedValue(new Response('[{"id":"id-1"}]', { status: 200 }));
    expect(await assumirConta("id-1", "ssid", "h")).toBe(true);
  });
  it("atualizarSsidDaMesmaConta filtra por chave e puuid (vazio ou igual) e grava o puuid", async () => {
    expect(await atualizarSsidDaMesmaConta("h", "p-1", "s")).toEqual({ tipo: "nenhuma" });
    fetchMock.mockReset();
    fetchMock
      .mockResolvedValueOnce(new Response(JSON.stringify([{ contas: DONA }]), { status: 200 }))
      .mockResolvedValue(new Response("[]", { status: 200 }));
    expect(await atualizarSsidDaMesmaConta("h", "p-1", "s")).toEqual({ tipo: "nenhuma" });
    const [url, init] = fetchMock.mock.calls[1];
    expect(url).toContain("id=eq.c1");
    expect(url).toContain("or=(puuid.is.null,puuid.eq.p-1)");
    expect(init.method).toBe("PATCH");
    expect(init.headers.Prefer).toBe("return=representation");
    expect(JSON.parse(init.body)).toEqual({ ssid: "s", status: "novo", status_msg: null, puuid: "p-1" });
    fetchMock.mockReset();
    fetchMock
      .mockResolvedValueOnce(new Response(JSON.stringify([{ contas: DONA }]), { status: 200 }))
      .mockResolvedValue(new Response('[{"nome":"Ana"}]', { status: 200 }));
    expect(await atualizarSsidDaMesmaConta("h", "p-1", "s")).toEqual({ tipo: "ok", nome: "Ana" });
  });
  it("atualizarSsidDaMesmaConta: puuid já em outra linha (409) é conflito", async () => {
    fetchMock
      .mockResolvedValueOnce(new Response(JSON.stringify([{ contas: DONA }]), { status: 200 }))
      .mockResolvedValue(new Response('{"code":"23505"}', { status: 409 }));
    expect(await atualizarSsidDaMesmaConta("h", "p-1", "s")).toEqual({ tipo: "conflito" });
  });
  it("inserirContaApp devolve o id", async () => {
    fetchMock.mockResolvedValue(new Response('[{"id":"novo-id"}]', { status: 201 }));
    expect(await inserirContaApp("Ana", "ssid", "h")).toBe("novo-id");
    expect(fetchMock.mock.calls[0][1].headers.Prefer).toBe("return=representation");
  });
});
