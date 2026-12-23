import { describe, it, expect, vi, beforeEach } from "vitest";

const m = vi.hoisted(() => ({
  usarConvite: vi.fn(),
  ligarConviteConta: vi.fn(),
  inserirContaApp: vi.fn(),
  assumirConta: vi.fn(),
  contaPorChave: vi.fn(),
  atualizarSsidPorChave: vi.fn(),
  historicoDaConta: vi.fn(),
  grupoDoBot: vi.fn(),
  partidasDoMembro: vi.fn(),
  registrarDispositivo: vi.fn(),
  criarPedidoPush: vi.fn(),
  pedidoPushRecente: vi.fn(),
  aprovar: vi.fn(),
  dentroDoLimite: vi.fn(async () => true),
  contasEsperando: vi.fn(),
  decidirConta: vi.fn(),
  pedirEntrada: vi.fn(),
  galerasDaConta: vi.fn(),
  daGalera: vi.fn(),
  criarGalera: vi.fn(),
  entrarNaGalera: vi.fn(),
  conviteDe: vi.fn(),
  removerDaGalera: vi.fn(),
  sairDaGalera: vi.fn(),
  apagarGalera: vi.fn(),
  trocarCodigo: vi.fn(),
  passarGalera: vi.fn(),
  chat: vi.fn(),
  resumoDosChats: vi.fn(),
}));
vi.mock("./galeras", async () => ({ ...(await vi.importActual<typeof import("./galeras")>("./galeras")), galerasDaConta: m.galerasDaConta, daGalera: m.daGalera, criarGalera: m.criarGalera, entrarNaGalera: m.entrarNaGalera, conviteDe: m.conviteDe, removerDaGalera: m.removerDaGalera, sairDaGalera: m.sairDaGalera, apagarGalera: m.apagarGalera, trocarCodigo: m.trocarCodigo, passarGalera: m.passarGalera }));
vi.mock("./chat", () => ({ chat: m.chat, resumoDosChats: m.resumoDosChats }));
vi.mock("./convites", async () => {
  const real = await vi.importActual<typeof import("./convites")>("./convites");
  return { ...real, usarConvite: m.usarConvite, ligarConviteConta: m.ligarConviteConta };
});
vi.mock("./contas", () => ({
  inserirContaApp: m.inserirContaApp,
  assumirConta: m.assumirConta,
  contaPorChave: m.contaPorChave,
  atualizarSsidDaMesmaConta: m.atualizarSsidPorChave,
  assumirContaPorPuuid: vi.fn(),
  inserirContaPuuid: vi.fn(),
  contasEsperando: m.contasEsperando,
  decidirConta: m.decidirConta,
  pedirEntrada: m.pedirEntrada,
}));
vi.mock("./push", () => ({
  registrarDispositivo: m.registrarDispositivo,
  criarPedidoPush: m.criarPedidoPush,
  pedidoPushRecente: m.pedidoPushRecente,
}));
vi.mock("./sessao-site", () => ({ aprovar: m.aprovar }));
vi.mock("./limite", () => ({ MUITAS: "calma", dentroDoLimite: m.dentroDoLimite }));
vi.mock("./historico", () => ({ historicoDaConta: m.historicoDaConta }));
vi.mock("./grupo", () => ({ grupoDoBot: m.grupoDoBot, partidasDoMembro: m.partidasDoMembro }));

import { chat, conectar, atualizar, estado, historico, grupo, partidasMembro, dispositivo, avisarAtualizacao, loginSite, decidirContaNova, pedirParaEntrar, galera } from "./app-api";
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
  it("chave curta ou sem ssid dá 400 (casos com Riot em entrar.test.ts)", async () => {
    expect((await atualizar({ chave: "curta", ssid })).status).toBe(400);
    expect((await atualizar({ chave: "k".repeat(43), ssid: " " })).status).toBe(400);
  });
});

describe("estado", () => {
  const chave = "k".repeat(43);
  it("repassa a conta", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "expirado", ativo: false, esperando: true, pode_notificar: false });
    m.galerasDaConta.mockResolvedValue([]);
    m.resumoDosChats.mockResolvedValue([{ galera: "g", naoLidas: 2, silenciada: false }]);
    expect(await estado({ chave })).toEqual({
      status: 200,
      corpo: { nome: "Ana", status: "expirado", ativo: false, pediu: true, podeNotificar: false, galeras: [], chats: [{ galera: "g", naoLidas: 2, silenciada: false }] },
    });
  });
  it("quem administra sabe que pode avisar e quem está esperando", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true, pode_notificar: true });
    m.contasEsperando.mockResolvedValue([{ id: "c9", nome: "Zeus" }]);
    expect((await estado({ chave })).corpo).toMatchObject({ podeNotificar: true, esperando: [{ id: "c9", nome: "Zeus" }] });
  });
  it("os outros não recebem a lista de espera, nem quem administra e foi pausado", async () => {
    m.contaPorChave.mockResolvedValueOnce({ id: "c1", nome: "Ana", status: "ok", ativo: true, pode_notificar: false });
    m.contaPorChave.mockResolvedValueOnce({ id: "c1", nome: "Ana", status: "ok", ativo: false, pode_notificar: true });
    for (let i = 0; i < 2; i++) expect((await estado({ chave })).corpo).not.toHaveProperty("esperando");
    expect(m.contasEsperando).not.toHaveBeenCalled();
  });
  it("desconhecida dá 404", async () => {
    m.contaPorChave.mockResolvedValue(null);
    expect((await estado({ chave })).status).toBe(404);
  });
});

describe("chat", () => {
  const chave = "k".repeat(43);
  it("a conta é a da chave, nunca a que vem no pedido", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true });
    m.chat.mockResolvedValue({ status: 200, corpo: { id: 1 } });
    const pedido = { chave, acao: "ler", conta: "c2" };
    expect(await chat(pedido)).toEqual({ status: 200, corpo: { id: 1 } });
    expect(m.chat).toHaveBeenCalledWith("c1", pedido);
  });
  it("chave ruim ou desconhecida não chega ao chat; o erro não leva o texto para o registro", async () => {
    expect((await chat({ chave: "curta", acao: "ler" })).status).toBe(400);
    m.contaPorChave.mockResolvedValueOnce(null);
    expect((await chat({ chave, acao: "ler" })).status).toBe(404);
    expect(m.chat).not.toHaveBeenCalled();
    const spy = vi.spyOn(console, "error").mockImplementation(() => {});
    m.contaPorChave.mockResolvedValue({ id: "c1" });
    m.chat.mockRejectedValue(new Error("segredo"));
    expect((await chat({ chave, acao: "enviar", texto: "segredo" })).status).toBe(500);
    expect(JSON.stringify(spy.mock.calls)).not.toContain("segredo");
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

describe("grupo", () => {
  const chave = "k".repeat(43);
  const membros = [{ id: "c1", nome: "Ana" }, { id: "c2", nome: "Bia" }];
  it("chave válida devolve os membros, marcando quem pede", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true });
    m.grupoDoBot.mockResolvedValue(membros);
    expect(await grupo({ chave })).toEqual({
      status: 200,
      corpo: {
        membros: [
          { id: "c1", nome: "Ana", voce: true },
          { id: "c2", nome: "Bia", voce: false },
        ],
      },
    });
    expect(m.contaPorChave).toHaveBeenCalledWith(hashChave(chave));
  });
  it("conta inativa dá 403", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: false });
    expect(await grupo({ chave })).toEqual({ status: 403, corpo: { erro: "conta inativa" } });
    expect(m.grupoDoBot).not.toHaveBeenCalled();
  });
  it("chave desconhecida dá 404", async () => {
    m.contaPorChave.mockResolvedValue(null);
    expect(await grupo({ chave })).toEqual({ status: 404, corpo: { erro: "conta não encontrada" } });
    expect(m.grupoDoBot).not.toHaveBeenCalled();
  });
  it("chave inválida dá 400", async () => {
    expect((await grupo({ chave: "curta" })).status).toBe(400);
    expect(m.contaPorChave).not.toHaveBeenCalled();
  });
  it("erro dá 500 sem vazar a chave", async () => {
    const spy = vi.spyOn(console, "error").mockImplementation(() => {});
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true });
    m.grupoDoBot.mockRejectedValue(new Error(`falhou ${chave}`));
    expect(await grupo({ chave })).toEqual({ status: 500, corpo: { erro: "tente de novo" } });
    expect(JSON.stringify(spy.mock.calls)).not.toContain(chave);
  });
});

describe("partidasMembro", () => {
  const chave = "k".repeat(43);
  const conta = "0b9c6f1e-3a2d-4c5b-9e8f-1a2b3c4d5e6f";
  const partidas = [{ match_id: "m1" }];
  it("membro ativo devolve as partidas", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true });
    m.partidasDoMembro.mockResolvedValue(partidas);
    expect(await partidasMembro({ chave, conta })).toEqual({ status: 200, corpo: { partidas } });
    expect(m.partidasDoMembro).toHaveBeenCalledWith(conta, "c1", 30);
  });
  it("dias opcional, limitado a 1..120", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true });
    m.partidasDoMembro.mockResolvedValue(partidas);
    await partidasMembro({ chave, conta, dias: 90 });
    await partidasMembro({ chave, conta, dias: 500 });
    await partidasMembro({ chave, conta, dias: 0 });
    await partidasMembro({ chave, conta, dias: "90" });
    expect(m.partidasDoMembro.mock.calls.map((c) => c[2])).toEqual([90, 120, 1, 30]);
  });
  it("conta inativa dá 403", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: false });
    expect(await partidasMembro({ chave, conta })).toEqual({ status: 403, corpo: { erro: "conta inativa" } });
    expect(m.partidasDoMembro).not.toHaveBeenCalled();
  });
  it("membro inativo/inexistente dá 404", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true });
    m.partidasDoMembro.mockResolvedValue(null);
    expect(await partidasMembro({ chave, conta })).toEqual({
      status: 404,
      corpo: { erro: "conta não encontrada" },
    });
  });
  it("chave desconhecida dá 404", async () => {
    m.contaPorChave.mockResolvedValue(null);
    expect((await partidasMembro({ chave, conta })).status).toBe(404);
    expect(m.partidasDoMembro).not.toHaveBeenCalled();
  });
  it("chave ou conta inválida dá 400", async () => {
    expect((await partidasMembro({ chave: "curta", conta })).status).toBe(400);
    expect((await partidasMembro({ chave, conta: "c2&ativo=eq.false" })).status).toBe(400);
    expect((await partidasMembro({ chave })).status).toBe(400);
    expect(m.contaPorChave).not.toHaveBeenCalled();
  });
  it("erro dá 500", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true });
    m.partidasDoMembro.mockRejectedValue(new Error("x"));
    expect((await partidasMembro({ chave, conta })).status).toBe(500);
  });
});

describe("dispositivo", () => {
  const chave = "k".repeat(43);
  const token = "fcm:" + "a".repeat(60);
  it("registra o token da conta", async () => {
    m.contaPorChave.mockResolvedValue({ id: "c1", nome: "Ana", status: "ok", ativo: true, pode_notificar: false });
    expect((await dispositivo({ chave, token })).status).toBe(200);
    expect(m.registrarDispositivo).toHaveBeenCalledWith(token, "c1");
  });
  it("token inválido ou chave desconhecida", async () => {
    expect((await dispositivo({ chave, token: "curto" })).status).toBe(400);
    expect((await dispositivo({ chave: "x", token })).status).toBe(400);
    m.contaPorChave.mockResolvedValue(null);
    expect((await dispositivo({ chave, token })).status).toBe(404);
    expect(m.registrarDispositivo).not.toHaveBeenCalled();
  });
});

describe("avisarAtualizacao", () => {
  const chave = "k".repeat(43);
  const conta = (pode: boolean) => ({ id: "c1", nome: "Ana", status: "ok", ativo: true, pode_notificar: pode });
  it("conta com permissão cria o pedido", async () => {
    m.contaPorChave.mockResolvedValue(conta(true));
    m.pedidoPushRecente.mockResolvedValue(false);
    expect((await avisarAtualizacao({ chave })).status).toBe(200);
    expect(m.criarPedidoPush).toHaveBeenCalledWith("atualizacao", "c1");
  });
  it("sem permissão dá 403 e não cria nada", async () => {
    m.contaPorChave.mockResolvedValue(conta(false));
    expect((await avisarAtualizacao({ chave })).status).toBe(403);
    expect(m.criarPedidoPush).not.toHaveBeenCalled();
  });
  it("segundo pedido no mesmo minuto dá 429", async () => {
    m.contaPorChave.mockResolvedValue(conta(true));
    m.pedidoPushRecente.mockResolvedValue(true);
    expect((await avisarAtualizacao({ chave })).status).toBe(429);
    expect(m.criarPedidoPush).not.toHaveBeenCalled();
  });
  it("chave desconhecida dá 404", async () => {
    m.contaPorChave.mockResolvedValue(null);
    expect((await avisarAtualizacao({ chave })).status).toBe(404);
  });
});

describe("pedirParaEntrar", () => {
  const chave = "k".repeat(43);
  const fora = { id: "c9", nome: "Zeus", status: "ok", ativo: false, esperando: false, pode_notificar: false };
  it("marca o pedido e avisa quem administra; sem o aviso, o pedido vale igual", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    m.contaPorChave.mockResolvedValue(fora);
    m.dentroDoLimite.mockResolvedValue(true);
    m.pedirEntrada.mockResolvedValue(true);
    m.criarPedidoPush.mockResolvedValueOnce(undefined).mockRejectedValueOnce(new Error("fora"));
    for (let i = 0; i < 2; i++) expect(await pedirParaEntrar({ chave })).toEqual({ status: 200, corpo: { ok: true } });
    expect(m.dentroDoLimite).toHaveBeenCalledWith("pedir-galera:c9", 2, 86400);
    expect(m.criarPedidoPush).toHaveBeenCalledWith("conta_nova", "c9");
  });
  it("quem já pediu ou já entrou não avisa de novo; pedidos demais no mesmo dia: 429", async () => {
    m.contaPorChave.mockResolvedValueOnce({ ...fora, esperando: true }).mockResolvedValueOnce({ ...fora, ativo: true });
    for (let i = 0; i < 2; i++) expect((await pedirParaEntrar({ chave })).status).toBe(200);
    m.contaPorChave.mockResolvedValue(fora);
    m.dentroDoLimite.mockResolvedValue(false);
    expect((await pedirParaEntrar({ chave })).status).toBe(429);
    expect(m.pedirEntrada).not.toHaveBeenCalled();
    expect(m.criarPedidoPush).not.toHaveBeenCalled();
  });
  it("chave torta 400, desconhecida 404", async () => {
    expect((await pedirParaEntrar({ chave: "x" })).status).toBe(400);
    m.contaPorChave.mockResolvedValue(null);
    expect((await pedirParaEntrar({ chave })).status).toBe(404);
  });
});

describe("decidirContaNova", () => {
  const chave = "k".repeat(43);
  const conta = "11111111-2222-4333-8444-555555555555";
  const quem = (pode_notificar: boolean, ativo = true) => ({ id: "c1", nome: "Ana", status: "ok", ativo, pode_notificar });
  it("aprova ou recusa; ok false se já tinham decidido", async () => {
    m.contaPorChave.mockResolvedValue(quem(true));
    m.decidirConta.mockResolvedValueOnce(true).mockResolvedValueOnce(false);
    expect(await decidirContaNova({ chave, conta, decisao: "aprovar" })).toEqual({ status: 200, corpo: { ok: true } });
    expect(await decidirContaNova({ chave, conta, decisao: "recusar" })).toEqual({ status: 200, corpo: { ok: false } });
    expect(m.decidirConta.mock.calls).toEqual([[conta, true], [conta, false]]);
  });
  it("sem permissão, pausada, chave desconhecida ou entrada torta: não decide nada", async () => {
    const pedido = { chave, conta, decisao: "aprovar" };
    m.contaPorChave.mockResolvedValue(quem(false));
    expect((await decidirContaNova(pedido)).status).toBe(403);
    m.contaPorChave.mockResolvedValue(quem(true, false));
    expect((await decidirContaNova(pedido)).status).toBe(403);
    m.contaPorChave.mockResolvedValue(null);
    expect((await decidirContaNova(pedido)).status).toBe(404);
    m.contaPorChave.mockResolvedValue(quem(true));
    for (const torta of [{ conta: "x" }, { decisao: "talvez" }, { chave: "curta" }])
      expect((await decidirContaNova({ ...pedido, ...torta })).status).toBe(400);
    expect(m.decidirConta).not.toHaveBeenCalled();
  });
});

describe("loginSite", () => {
  const chave = "k".repeat(43);
  const conta = { id: "c1", nome: "Zeus", status: "ok", ativo: true, pode_notificar: false };
  it("aprova o código (com traço e minúsculas) para a conta da chave", async () => {
    m.contaPorChave.mockResolvedValue(conta);
    m.aprovar.mockResolvedValue(true);
    expect(await loginSite({ chave, codigo: "abcd-2345" })).toEqual({ status: 200, corpo: { ok: true } });
    expect(m.aprovar).toHaveBeenCalledWith("ABCD2345", "c1");
  });
  it("código vencido: 410", async () => {
    m.contaPorChave.mockResolvedValue(conta);
    m.aprovar.mockResolvedValue(false);
    expect((await loginSite({ chave, codigo: "ABCD2345" })).status).toBe(410);
  });
  it("passou do limite de tentativas: 429, sem nem olhar o código", async () => {
    m.contaPorChave.mockResolvedValue(conta);
    m.dentroDoLimite.mockResolvedValueOnce(false);
    expect((await loginSite({ chave, codigo: "ABCD2345" })).status).toBe(429);
    expect(m.dentroDoLimite).toHaveBeenCalledWith("codigo-site:c1", 10, 600);
    expect(m.aprovar).not.toHaveBeenCalled();
  });
  it("entrada torta 400, chave desconhecida 404, conta inativa 403, sem aprovar nada", async () => {
    expect((await loginSite({ chave, codigo: "x" })).status).toBe(400);
    m.contaPorChave.mockResolvedValue(null);
    expect((await loginSite({ chave, codigo: "ABCD2345" })).status).toBe(404);
    m.contaPorChave.mockResolvedValue({ ...conta, ativo: false });
    m.galerasDaConta.mockResolvedValue([]);
    expect((await loginSite({ chave, codigo: "ABCD2345" })).status).toBe(403);
    expect(m.aprovar).not.toHaveBeenCalled();
    m.galerasDaConta.mockResolvedValue([{ id: "g" }]);
    m.aprovar.mockResolvedValue(true);
    expect((await loginSite({ chave, codigo: "ABCD2345" })).status).toBe(200);
  });
});

describe("galeras próprias", () => {
  const chave = "k".repeat(43);
  const g = "0b9c6f1e-3a2d-4c5b-9e8f-1a2b3c4d5e6f", alvo = "1b9c6f1e-3a2d-4c5b-9e8f-1a2b3c4d5e6f";
  const eu = "2b9c6f1e-3a2d-4c5b-9e8f-1a2b3c4d5e6f";
  beforeEach(() => {
    m.contaPorChave.mockResolvedValue({ id: eu, nome: "Ana", status: "ok", ativo: false });
    m.dentroDoLimite.mockResolvedValue(true);
  });
  it("quem não está na principal vê a galera dele, e só com os membros dela", async () => {
    m.daGalera.mockResolvedValue([eu, alvo]);
    m.grupoDoBot.mockResolvedValue([{ id: eu }, { id: alvo }]);
    expect(await grupo({ chave, galera: g })).toEqual({ status: 200, corpo: { membros: [{ id: eu, voce: true }, { id: alvo, voce: false }] } });
    expect(m.grupoDoBot).toHaveBeenCalledWith(undefined, undefined, [eu, alvo]);
  });
  it("galera alheia ou torta não mostra nada, nem para quem está na principal", async () => {
    m.contaPorChave.mockResolvedValue({ id: eu, nome: "Ana", status: "ok", ativo: true });
    m.daGalera.mockResolvedValue(null);
    expect((await grupo({ chave, galera: g })).status).toBe(403);
    expect((await partidasMembro({ chave, galera: g, conta: alvo })).status).toBe(403);
    for (const torta of ["x", "", null, 1]) expect((await grupo({ chave, galera: torta })).status).toBe(400);
    expect(m.grupoDoBot).not.toHaveBeenCalled();
    expect(m.partidasDoMembro).not.toHaveBeenCalled();
  });
  it("partidas: só de quem está na mesma galera, e as próprias sempre", async () => {
    m.daGalera.mockResolvedValue([eu, alvo]);
    m.partidasDoMembro.mockResolvedValue([]);
    expect((await partidasMembro({ chave, galera: g, conta: alvo })).status).toBe(200);
    expect((await partidasMembro({ chave, galera: g, conta: g })).status).toBe(404);
    expect((await partidasMembro({ chave, conta: eu })).status).toBe(200);
    expect((await partidasMembro({ chave, conta: alvo })).status).toBe(403);
    expect(m.partidasDoMembro).toHaveBeenCalledTimes(2);
  });
  it("criar confere o nome e repassa a recusa do limite", async () => {
    expect((await galera({ chave, acao: "criar", nome: "ab" })).status).toBe(409);
    m.criarGalera.mockResolvedValueOnce({ id: g, nome: "Turma", minha: true, codigo: "AAAA2222" }).mockResolvedValueOnce({ recusa: "chega" });
    expect(await galera({ chave, acao: "criar", nome: " Turma " })).toEqual({ status: 200, corpo: { id: g, nome: "Turma", minha: true, codigo: "AAAA2222" } });
    expect(await galera({ chave, acao: "criar", nome: "Turma" })).toEqual({ status: 409, corpo: { erro: "chega" } });
  });
  it("código: aceita com traço, limita as tentativas e avisa quando não vale", async () => {
    m.conviteDe.mockResolvedValueOnce(null);
    expect((await galera({ chave, acao: "ver", codigo: "aaaa-2222" })).status).toBe(409);
    expect(m.conviteDe).toHaveBeenCalledWith("AAAA2222", eu);
    m.dentroDoLimite.mockResolvedValue(false);
    expect((await galera({ chave, acao: "entrar", codigo: "AAAA2222" })).status).toBe(429);
    expect(m.entrarNaGalera).not.toHaveBeenCalled();
  });
  it("quem não é dono não remove, não troca o código e não apaga", async () => {
    m.removerDaGalera.mockResolvedValue(null);
    m.trocarCodigo.mockResolvedValue(null);
    m.apagarGalera.mockResolvedValue(false);
    for (const acao of ["remover", "trocar", "apagar"]) expect((await galera({ chave, acao, galera: g, conta: alvo })).status).toBe(403);
  });
  it("passar: 200, recusa com texto, ou 403 para quem não é dono", async () => {
    m.passarGalera.mockResolvedValueOnce(null).mockResolvedValueOnce("Essa pessoa já tem 2").mockResolvedValueOnce("nao_e_dona");
    const pedir = () => galera({ chave, acao: "passar", galera: g, conta: alvo });
    expect((await pedir()).status).toBe(200);
    expect(m.passarGalera).toHaveBeenCalledWith(g, eu, alvo);
    expect(await pedir()).toEqual({ status: 409, corpo: { erro: "Essa pessoa já tem 2" } });
    expect((await pedir()).status).toBe(403);
    expect((await galera({ chave, acao: "passar", galera: g, conta: eu })).status).toBe(400);
  });
  it("o dono não remove a si mesmo, e ação desconhecida é recusada", async () => {
    expect((await galera({ chave, acao: "remover", galera: g, conta: eu })).status).toBe(400);
    expect((await galera({ chave, acao: "outra", galera: g })).status).toBe(400);
    expect(m.removerDaGalera).not.toHaveBeenCalled();
  });
});
