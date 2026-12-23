import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { apagarGalera, conviteDe, criarGalera, daGalera, entrarNaGalera, galerasDaConta, nomeDeGalera, nomeDoConvite, removerDaGalera, sairDaGalera, trocarCodigo } from "./galeras";

const fetchMock = vi.fn();
beforeEach(() => {
  process.env.SUPABASE_URL = "https://abc.supabase.co/";
  process.env.SUPABASE_KEY = "chave-secreta";
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => vi.unstubAllGlobals());
const json = (v: unknown) => new Response(JSON.stringify(v), { status: 200 });
const pedido = (i: number) => ({ url: decodeURIComponent(fetchMock.mock.calls[i][0] as string), metodo: fetchMock.mock.calls[i][1].method, corpo: fetchMock.mock.calls[i][1].body && JSON.parse(fetchMock.mock.calls[i][1].body) });

describe("nomeDeGalera", () => {
  it("apara e junta espaços", () => expect(nomeDeGalera("  Os   Brabos ")).toBe("Os Brabos"));
  it("recusa curto, longo, controle e texto invertido", () => {
    for (const n of ["ab", "x".repeat(25), "abc\u0000d", "abc\u202Edef", 7, null]) expect(nomeDeGalera(n)).toBeNull();
  });
});

describe("galerasDaConta", () => {
  it("só o dono recebe o código", async () => {
    fetchMock.mockResolvedValue(json([
      { galeras: { id: "g1", nome: "Minha", dona: "c1", codigo: "AAAA2222" } },
      { galeras: { id: "g2", nome: "Dele", dona: "c2", codigo: "BBBB3333" } },
    ]));
    expect(await galerasDaConta("c1")).toEqual([
      { id: "g1", nome: "Minha", minha: true, codigo: "AAAA2222" },
      { id: "g2", nome: "Dele", minha: false },
    ]);
    expect(pedido(0).url).toContain("galera_membros?conta_id=eq.c1");
  });
});

describe("criar e entrar", () => {
  it("devolvem o id ou o motivo da recusa", async () => {
    const id = "0b9c6f1e-3a2d-4c5b-9e8f-1a2b3c4d5e6f";
    fetchMock.mockResolvedValueOnce(json(id)).mockResolvedValueOnce(json("cheia")).mockResolvedValueOnce(json("limite_criar"));
    const nova = await criarGalera("c1", "Turma");
    expect(nova).toEqual({ id, nome: "Turma", minha: true, codigo: expect.stringMatching(/^[A-Z2-9]{8}$/) });
    expect(pedido(0).corpo).toMatchObject({ p_conta: "c1", p_nome: "Turma" });
    expect(await entrarNaGalera("c1", "AAAA2222")).toEqual({ recusa: "Essa galera já está cheia (10 pessoas)." });
    expect(await criarGalera("c1", "Turma")).toEqual({ recusa: "Você já criou 2 galeras, o máximo por pessoa." });
  });
});

describe("conviteDe", () => {
  it("mostra só nome, dono e quantidade", async () => {
    fetchMock.mockResolvedValueOnce(json([{ nome: "Turma", dona: "c2", contas: { nome: "Ana" }, galera_membros: [{ conta_id: "c2" }, { conta_id: "c3" }] }])).mockResolvedValueOnce(json([{ nick: "Aninha" }]));
    expect(await conviteDe("AAAA2222", "c3")).toEqual({ nome: "Turma", dono: "Aninha", pessoas: 2, jaEsta: true });
    fetchMock.mockResolvedValueOnce(json([]));
    expect(await conviteDe("AAAA2222", "c3")).toBeNull();
  });
});

describe("nomeDoConvite", () => {
  it("a página aberta não busca dono nem membros", async () => {
    fetchMock.mockResolvedValueOnce(json([{ nome: "Turma" }]));
    expect(await nomeDoConvite("AAAA2222")).toBe("Turma");
    expect(pedido(0).url).toMatch(/select=nome$/);
  });
});

describe("daGalera", () => {
  it("só devolve os membros para quem é membro", async () => {
    fetchMock.mockImplementation(async () => json([{ conta_id: "c1" }, { conta_id: "c2" }]));
    expect(await daGalera("g1", "c1")).toEqual(["c1", "c2"]);
    expect(await daGalera("g1", "c9")).toBeNull();
  });
});

describe("mudanças", () => {
  it("remover troca o código antes de tirar, e só o dono consegue", async () => {
    fetchMock.mockResolvedValueOnce(json([{ id: "g1" }])).mockResolvedValueOnce(new Response(null, { status: 204 }));
    expect(await removerDaGalera("g1", "dono", "c2")).toMatch(/^[A-Z2-9]{8}$/);
    expect(pedido(0)).toMatchObject({ metodo: "PATCH" });
    expect(pedido(0).url).toContain("galeras?id=eq.g1&dona=eq.dono");
    expect(pedido(1)).toMatchObject({ metodo: "DELETE" });
    expect(pedido(1).url).toContain("galera_id=eq.g1&conta_id=eq.c2");
    fetchMock.mockReset().mockResolvedValueOnce(json([]));
    expect(await removerDaGalera("g1", "intruso", "c2")).toBeNull();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
  it("trocar e apagar filtram pelo dono", async () => {
    fetchMock.mockImplementation(async () => json([]));
    expect(await trocarCodigo("g1", "intruso")).toBeNull();
    expect(await apagarGalera("g1", "intruso")).toBe(false);
    expect(pedido(1)).toMatchObject({ metodo: "DELETE" });
    expect(pedido(1).url).toContain("dona=eq.intruso");
  });
  it("o dono não sai da própria galera", async () => {
    fetchMock.mockResolvedValueOnce(json([{ id: "g1" }]));
    expect(await sairDaGalera("g1", "dono")).toBe(false);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    fetchMock.mockReset().mockResolvedValueOnce(json([])).mockResolvedValueOnce(new Response(null, { status: 204 }));
    expect(await sairDaGalera("g1", "c2")).toBe(true);
  });
});
