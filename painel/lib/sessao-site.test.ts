import { describe, it, expect, vi, beforeEach } from "vitest";
const chamar = vi.hoisted(() => vi.fn());
vi.mock("./supabase", () => ({ chamar }));
import { aprovar, contaDaSessao, criarPedido, criarSessao, encerrar, encerrarTodas } from "./sessao-site";
import { hashChave } from "./chave-app";

const json = (v: unknown) => new Response(JSON.stringify(v));
const conta = { id: "c1", nome: "Zeus", ativo: true, puuid: "p1" };
beforeEach(() => chamar.mockReset().mockImplementation(async () => json([])));

describe("criarPedido", () => {
  it("guarda só o hash do segredo, com código separado e 3 minutos", async () => {
    const antes = Date.now();
    const { segredo, codigo } = await criarPedido();
    expect(codigo).toMatch(/^[A-Z2-9]{8}$/);
    const post = chamar.mock.calls.find((c) => c[2]?.method === "POST")!;
    expect(post[2].body.hash).toBe(hashChave(segredo));
    expect(post[2].body.codigo).toBe(codigo);
    expect(JSON.stringify(chamar.mock.calls)).not.toContain(segredo);
    const vida = Date.parse(post[2].body.expira_em) - antes;
    expect(vida).toBeGreaterThan(170_000);
    expect(vida).toBeLessThan(190_000);
  });
  it("apaga antes os pedidos vencidos", async () => {
    await criarPedido();
    expect(chamar.mock.calls[0][1]).toContain("expira_em=lt.");
    expect(chamar.mock.calls[0][2].method).toBe("DELETE");
  });
});

describe("aprovar", () => {
  it("só pega pedido vivo e ainda sem conta, e queima o código", async () => {
    chamar.mockResolvedValue(json([{ hash: "h" }]));
    expect(await aprovar("ABCD2345", "c1")).toBe(true);
    const [tabela, query, init] = chamar.mock.calls[0];
    expect(tabela).toBe("sessoes_site");
    expect(query).toContain("codigo=eq.ABCD2345");
    expect(query).toContain("conta_id=is.null");
    expect(query).toContain("expira_em=gt.");
    expect(init.body).toMatchObject({ conta_id: "c1", codigo: null });
    expect(Date.parse(init.body.expira_em) - Date.now()).toBeGreaterThan(29 * 86_400_000);
  });
  it("código vencido ou já usado: false", async () => {
    expect(await aprovar("ABCD2345", "c1")).toBe(false);
  });
});

describe("contaDaSessao", () => {
  it("devolve a conta ativa, buscando pelo hash e só se não venceu", async () => {
    chamar.mockResolvedValue(json([{ contas: { ...conta, galera_membros: [] } }]));
    expect(await contaDaSessao("x".repeat(43))).toEqual(conta);
    expect(chamar.mock.calls[0][1]).toContain(`hash=eq.${hashChave("x".repeat(43))}`);
    expect(chamar.mock.calls[0][1]).toContain("expira_em=gt.");
  });
  it("quem só está numa galera própria também entra", async () => {
    chamar.mockResolvedValue(json([{ contas: { ...conta, ativo: false, galera_membros: [{ galera_id: "g" }] } }]));
    expect(await contaDaSessao("x".repeat(43))).toEqual({ ...conta, ativo: false });
  });
  it("pedido não aprovado, conta fora de tudo, segredo ausente ou torto: null", async () => {
    chamar.mockResolvedValueOnce(json([{ contas: null }]));
    expect(await contaDaSessao("x".repeat(43))).toBeNull();
    chamar.mockResolvedValueOnce(json([{ contas: { ...conta, ativo: false, galera_membros: [] } }]));
    expect(await contaDaSessao("x".repeat(43))).toBeNull();
    chamar.mockClear();
    expect(await contaDaSessao(undefined)).toBeNull();
    expect(await contaDaSessao("curto")).toBeNull();
    expect(chamar).not.toHaveBeenCalled();
  });
});

it("encerrarTodas apaga só as sessões daquela conta", async () => {
  await encerrarTodas("c1");
  expect(chamar.mock.calls[0].slice(0, 2)).toEqual(["sessoes_site", "?conta_id=eq.c1"]);
  expect(chamar.mock.calls[0][2].method).toBe("DELETE");
});

it("encerrar apaga a linha", async () => {
  await encerrar("x".repeat(43));
  expect(chamar.mock.calls[0][1]).toBe(`?hash=eq.${hashChave("x".repeat(43))}`);
  expect(chamar.mock.calls[0][2].method).toBe("DELETE");
});

it("criarSessao liga à conta sem código e não guarda o segredo", async () => {
  const segredo = await criarSessao("c1");
  const body = chamar.mock.calls[0][2].body;
  expect(body).toMatchObject({ hash: hashChave(segredo), conta_id: "c1" });
  expect(body.codigo).toBeUndefined();
  expect(JSON.stringify(body)).not.toContain(segredo);
});
