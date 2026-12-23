import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { chat, textoDaMensagem } from "./chat";

const { chamar, limite, agentes } = vi.hoisted(() => ({ chamar: vi.fn(), limite: vi.fn(), agentes: vi.fn() }));
vi.mock("./supabase", () => ({ chamar }));
vi.mock("./limite", () => ({ MUITAS: "calma", dentroDoLimite: limite }));
vi.mock("./catalogo", () => ({ agentes }));

const EU = "0b9c6f1e-3a2d-4c5b-9e8f-1a2b3c4d5e6f", G = "1b9c6f1e-3a2d-4c5b-9e8f-1a2b3c4d5e6f", ENVIO = "2b9c6f1e-3a2d-4c5b-9e8f-1a2b3c4d5e6f", X = "3b9c6f1e-3a2d-4c5b-9e8f-1a2b3c4d5e6f";
/** Responde por tabela ou função, e guarda o que foi pedido. */
let banco: Record<string, unknown>;
beforeEach(() => {
  banco = {};
  chamar.mockReset().mockImplementation(async (t: string) => new Response(JSON.stringify(banco[t] ?? null)));
  limite.mockReset().mockResolvedValue(true);
  agentes.mockReset().mockResolvedValue({ [X]: { nome: "Jett" } });
});
afterEach(() => vi.restoreAllMocks());
const pedido = (t: string) => chamar.mock.calls.find((c) => c[0] === t);
const enviado = () => pedido("rpc/enviar_mensagem")?.[2].body;

describe("textoDaMensagem", () => {
  it("apara e aceita quebra de linha, acento e emoji composto", () => {
    expect(textoDaMensagem("  bora\r\njogar?  ")).toBe("bora\njogar?");
    expect(textoDaMensagem("a\n\n\n\n\nb")).toBe("a\n\nb");
    for (const t of ["ção", "👨‍👩‍👧 ❤️‍🔥 👍🏽 👩🏽‍💻", "<b>oi</b> https://x.com"]) expect(textoDaMensagem(t)).toBe(t);
  });
  it("conta letras, não bytes", () => {
    expect(textoDaMensagem("😀".repeat(300))).not.toBeNull();
    expect(textoDaMensagem("a".repeat(301))).toBeNull();
  });
  it("recusa vazia, invisível e texto invertido", () => {
    for (const t of ["", "   ", "\n", "a\u202Eb", "a\u200Bb", "a\u200Db", "a\u0000b", "\uFEFF", 7, null]) expect(textoDaMensagem(t)).toBeNull();
  });
});

describe("ler", () => {
  it("repassa o que o banco devolve, na galera pedida", async () => {
    banco["rpc/ler_chat"] = { mensagens: [], apagadas: [], modera: false, silenciada: false };
    expect(await chat(EU, { acao: "ler", galera: G, depois: 7 })).toEqual({ status: 200, corpo: banco["rpc/ler_chat"] });
    expect(pedido("rpc/ler_chat")![2].body).toEqual({ p_conta: EU, p_galera: G, p_depois: 7, p_antes: null });
  });
  it("sem galera é a principal; quem não está nela recebe 403", async () => {
    expect((await chat(EU, { acao: "ler" })).status).toBe(403);
    expect(pedido("rpc/ler_chat")![2].body.p_galera).toBeNull();
  });
  it("número ou galera tortos dão 400", async () => {
    for (const c of [{ depois: -1 }, { depois: 1.5 }, { antes: "7" }, { galera: "x" }, { galera: null }]) expect((await chat(EU, { acao: "ler", ...c })).status).toBe(400);
    expect(chamar).not.toHaveBeenCalled();
  });
});

describe("enviar texto", () => {
  const texto = { acao: "enviar", envio: ENVIO, texto: " oi " };
  it("manda com a chave do aparelho e devolve o id", async () => {
    banco["rpc/enviar_mensagem"] = 12;
    expect(await chat(EU, { ...texto, galera: G })).toEqual({ status: 200, corpo: { id: 12 } });
    expect(enviado()).toEqual({ p_conta: EU, p_galera: G, p_chave: ENVIO, p_tipo: "texto", p_texto: "oi", p_cartao: null, p_responde: null });
  });
  it("diz qual mensagem está respondendo; número torto dá 400", async () => {
    banco["rpc/enviar_mensagem"] = 12;
    await chat(EU, { ...texto, responde: 7 });
    expect(enviado().p_responde).toBe(7);
    chamar.mockClear();
    for (const responde of ["7", -1, 1.5, null]) expect((await chat(EU, { ...texto, responde })).status).toBe(400);
    expect(chamar).not.toHaveBeenCalled();
  });
  it("fora da galera dá 403", async () => expect((await chat(EU, texto)).status).toBe(403));
  it("passou de 10 em 30 segundos: 429 e nada é gravado", async () => {
    limite.mockResolvedValue(false);
    expect((await chat(EU, texto)).status).toBe(429);
    expect(limite).toHaveBeenCalledWith(`chat:${EU}`, 10, 30);
    expect(chamar).not.toHaveBeenCalled();
  });
  it("sem chave do aparelho dá 400; texto ruim, 409 com a explicação", async () => {
    expect((await chat(EU, { ...texto, envio: "x" })).status).toBe(400);
    expect((await chat(EU, { ...texto, texto: "" })).status).toBe(409);
  });
  it("ninguém se passa pelas linhas automáticas nem manda cartão pronto", async () => {
    banco["rpc/enviar_mensagem"] = 1;
    expect((await chat(EU, { ...texto, tipo: "sistema" })).status).toBe(400);
    await chat(EU, { ...texto, cartao: { k: 40 } });
    expect(enviado().p_cartao).toBeNull();
  });
});

describe("cartões", () => {
  const cartao = (c: object) => chat(EU, { acao: "enviar", envio: ENVIO, ...c });
  beforeEach(() => { banco["rpc/enviar_mensagem"] = 1; });
  it("partida: os números vêm do banco, só da própria conta", async () => {
    banco.partida_conta = [{ match_id: X, fila: "competitive", mapa: "/m", agente: X, venceu: true, k: 20, d: 10, a: 3, rr: 18, hs_cabeca: 1, hs_total: 4 }];
    expect((await cartao({ tipo: "partida", partida: X, k: 99 })).status).toBe(200);
    expect(pedido("partida_conta")![1]).toContain(`conta_id=eq.${EU}&match_id=eq.${X}`);
    expect(enviado()).toMatchObject({ p_tipo: "partida", p_texto: null, p_cartao: { partida: X, fila: "competitive", mapa: "/m", agente: X, venceu: true, k: 20, d: 10, a: 3, rr: 18, hs: 25 } });
  });
  it("partida que o bot ainda não buscou: explica e não manda", async () => {
    banco.partida_conta = [];
    const r = await cartao({ tipo: "partida", partida: X });
    expect(r.status).toBe(409);
    expect(enviado()).toBeUndefined();
  });
  it("números da semana; sem partida na semana, explica", async () => {
    banco.partida_conta = [{ k: 20, d: 10, hs_cabeca: 1, hs_total: 4, venceu: true, rr: 18, fila: "competitive", inicio: new Date().toISOString() }];
    banco.elo_conta = [{ tier: 15, rr: 40 }];
    await cartao({ tipo: "numeros" });
    expect(enviado().p_cartao).toEqual({ kd: 2, hs: 25, vitorias: 100, partidas: 1, rrSemana: 18, tier: 15, rr: 40 });
    banco.partida_conta = [];
    expect((await cartao({ tipo: "numeros" })).status).toBe(409);
  });
  it("loja: só skin da loja de hoje, com o preço do banco", async () => {
    banco.historico_loja = [{ diaria: [{ id: X, preco: 1775 }] }];
    await cartao({ tipo: "loja", skin: X.toUpperCase(), preco: 1 });
    expect(enviado().p_cartao).toEqual({ skin: X, preco: 1775 });
    expect((await cartao({ tipo: "loja", skin: G })).status).toBe(409);
  });
  it("maestria: agente que existe e nível possível", async () => {
    await cartao({ tipo: "maestria", agente: X, nivel: 16 });
    expect(enviado().p_cartao).toEqual({ agente: X, nivel: 16 });
    for (const c of [{ agente: G, nivel: 5 }, { agente: X, nivel: 0 }, { agente: X, nivel: 1e6 }, { agente: X, nivel: 2.5 }]) expect((await cartao({ tipo: "maestria", ...c })).status).toBe(400);
  });
});

describe("apagar e silenciar", () => {
  it("apagar diz se valeu", async () => {
    banco["rpc/apagar_mensagem"] = false;
    expect(await chat(EU, { acao: "apagar", galera: G, id: 5 })).toEqual({ status: 200, corpo: { ok: false } });
    expect(pedido("rpc/apagar_mensagem")![2].body).toEqual({ p_conta: EU, p_galera: G, p_id: 5 });
    expect((await chat(EU, { acao: "apagar" })).status).toBe(400);
  });
  it("silenciar e voltar a avisar", async () => {
    banco["rpc/silenciar_chat"] = true;
    await chat(EU, { acao: "silenciar" });
    await chat(EU, { acao: "ouvir" });
    expect(chamar.mock.calls.map((c) => c[2].body.p_sim)).toEqual([true, false]);
    banco["rpc/silenciar_chat"] = false;
    expect((await chat(EU, { acao: "silenciar" })).status).toBe(403);
  });
  it("avisos: as não lidas de todas as galeras, sem marcar como lidas", async () => {
    banco["rpc/avisos_chat"] = [{ galera: null, nome: null, mensagens: [] }];
    expect(await chat(EU, { acao: "avisos" })).toEqual({ status: 200, corpo: { galeras: banco["rpc/avisos_chat"] } });
    expect(pedido("rpc/avisos_chat")![2].body).toEqual({ p_conta: EU });
    expect(pedido("rpc/ler_chat")).toBeUndefined();
  });
  it("avisos: cada mensagem leva o agente que a pessoa mais joga no último ato dela", async () => {
    banco["rpc/avisos_chat"] = [{ galera: null, nome: null, mensagens: [{ id: 1, conta: X }, { id: 2, conta: X }] }];
    banco.partida_conta = [["sova", "t2"], ["jett", "t2"], ["jett", "t2"], ["sova", "t1"], ["sova", "t1"]].map(([agente, temporada]) => ({ agente, temporada }));
    const { corpo } = await chat(EU, { acao: "avisos" }) as { corpo: { galeras: { mensagens: unknown[] }[] } };
    expect(corpo.galeras[0].mensagens).toEqual([{ id: 1, conta: X, agente: "jett" }, { id: 2, conta: X, agente: "jett" }]);
    expect(chamar.mock.calls.filter((c) => c[0] === "partida_conta")).toHaveLength(1);
    expect(pedido("partida_conta")![1]).toContain(`conta_id=eq.${X}&`);
  });
  it("avisos: sem partidas, ou com a consulta falhando, a mensagem chega sem agente", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    const galeras = [{ galera: null, nome: null, mensagens: [{ id: 1, conta: X }] }];
    banco["rpc/avisos_chat"] = galeras;
    banco.partida_conta = [];
    expect((await chat(EU, { acao: "avisos" })).corpo).toEqual({ galeras: [{ ...galeras[0], mensagens: [{ id: 1, conta: X, agente: null }] }] });
    chamar.mockImplementation(async (t: string) => { if (t === "partida_conta") throw new Error("fora"); return new Response(JSON.stringify(banco[t])); });
    expect((await chat(EU, { acao: "avisos" })).corpo).toEqual({ galeras: [{ ...galeras[0], mensagens: [{ id: 1, conta: X, agente: null }] }] });
  });
  it("ação desconhecida dá 400", async () => expect((await chat(EU, { acao: "x" })).status).toBe(400));
});
