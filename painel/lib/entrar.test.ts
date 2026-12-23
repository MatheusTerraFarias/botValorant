import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { entrar, atualizar } from "./app-api";
import { hashChave } from "./chave-app";

// Rota POST /api/app/entrar ponta a ponta: fetch falso para a Riot e o Supabase.
const SSID = "s".repeat(40);
const COM_TOKEN = "https://playvalorant.com/opt_in#access_token=TOKEN123&id_token=x";
const fetchMock = vi.fn();

type Chamada = { url: string; method: string; body: Record<string, unknown> | null };
const chamadas: Chamada[] = [];

function riotOk(nome: string | null = "Zeus", puuid = "puuid-1") {
  return (url: string): Response | null => {
    if (url.startsWith("https://auth.riotgames.com/authorize"))
      return new Response(null, { status: 303, headers: { Location: COM_TOKEN } });
    if (url === "https://auth.riotgames.com/userinfo")
      return new Response(JSON.stringify({ sub: puuid, acct: nome ? { game_name: nome } : {} }), {
        status: 200,
      });
    return null;
  };
}

function montar(riot: (url: string) => Response | null, supabase: (c: Chamada) => Response) {
  fetchMock.mockImplementation(async (url: string, init: RequestInit = {}) => {
    const r = riot(url);
    if (r) return r;
    const c: Chamada = {
      url,
      method: init.method ?? "GET",
      body: init.body ? JSON.parse(init.body as string) : null,
    };
    chamadas.push(c);
    return supabase(c);
  });
}

const json = (v: unknown, status = 200) => new Response(JSON.stringify(v), { status });

beforeEach(() => {
  process.env.SUPABASE_URL = "https://abc.supabase.co";
  process.env.SUPABASE_KEY = "chave-secreta";
  fetchMock.mockReset();
  chamadas.length = 0;
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("entrar", () => {
  it("puuid novo cria conta com o nick da Riot", async () => {
    montar(riotOk("Zeus"), (c) => (c.method === "PATCH" ? json([]) : json([{ id: "c9" }], 201)));
    const r = await entrar({ ssid: ` ssid=${SSID}; ` });
    expect(r.status).toBe(200);
    const corpo = r.corpo as { nome: string; chave: string };
    expect(corpo.nome).toBe("Zeus");
    const post = chamadas.find((c) => c.method === "POST")!;
    expect(post.url).toContain("/rest/v1/contas");
    expect(post.body).toEqual({
      nome: "Zeus",
      puuid: "puuid-1",
      ssid: SSID,
      status: "novo",
      ativo: false, // conta nova espera aprovação
      esperando: true,
      chave_app_hash: hashChave(corpo.chave),
    });
  });
  it("conta nova avisa quem administra; se o aviso falhar, o login segue", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    montar(riotOk("Zeus"), (c) =>
      c.url.includes("/pedidos_push") ? json({}, 500) : c.method === "PATCH" ? json([]) : json([], 201),
    );
    expect((await entrar({ ssid: SSID })).status).toBe(200);
    expect(chamadas.at(-1)).toMatchObject({ method: "POST", body: { tipo: "conta_nova", conta_id: null } });
  });
  it("sem nick usa Jogador", async () => {
    montar(riotOk(null), (c) => (c.method === "PATCH" ? json([]) : json([{ id: "c9" }], 201)));
    const r = await entrar({ ssid: SSID });
    expect(r.corpo).toMatchObject({ nome: "Jogador" });
  });
  it("puuid existente assume a conta sem mexer em ativo", async () => {
    montar(riotOk("Zeus"), () => json([{ nome: "Matheus" }]));
    const r = await entrar({ ssid: SSID });
    expect(r.status).toBe(200);
    const corpo = r.corpo as { nome: string; chave: string };
    expect(corpo.nome).toBe("Matheus");
    expect(chamadas).toHaveLength(1);
    const patch = chamadas[0];
    expect(patch.method).toBe("PATCH");
    expect(patch.url).toContain("puuid=eq.puuid-1");
    expect(patch.body).toEqual({
      ssid: SSID,
      status: "novo",
      status_msg: null,
      chave_app_hash: hashChave(corpo.chave),
    });
    expect(patch.body).not.toHaveProperty("ativo");
  });
  it("corrida: insert em conflito relê e assume a conta", async () => {
    let patches = 0;
    montar(riotOk("Zeus"), (c) => {
      if (c.method === "POST") return json({ code: "23505" }, 409);
      patches += 1;
      return patches === 1 ? json([]) : json([{ nome: "Zeus" }]);
    });
    const r = await entrar({ ssid: SSID });
    expect(r.status).toBe(200);
    expect(r.corpo).toMatchObject({ nome: "Zeus" });
    expect(chamadas.map((c) => c.method)).toEqual(["PATCH", "POST", "PATCH"]);
  });
  it("ssid inválido dá 403 e não toca no Supabase", async () => {
    montar(
      (url) =>
        url.startsWith("https://auth.riotgames.com/authorize")
          ? new Response(null, { status: 303, headers: { Location: "https://authenticate.riotgames.com/" } })
          : null,
      () => json([]),
    );
    expect(await entrar({ ssid: SSID })).toEqual({ status: 403, corpo: { erro: "login inválido" } });
    expect(chamadas).toHaveLength(0);
  });
  it("Riot fora dá 503", async () => {
    montar(
      (url) => (url.startsWith("https://auth.riotgames.com") ? new Response("", { status: 500 }) : null),
      () => json([]),
    );
    expect(await entrar({ ssid: SSID })).toEqual({ status: 503, corpo: { erro: "tente de novo" } });
    expect(chamadas).toHaveLength(0);
  });
  it("ssid vazio dá 400", async () => {
    expect((await entrar({ ssid: "  " })).status).toBe(400);
    expect((await entrar(null)).status).toBe(400);
    expect(fetchMock).not.toHaveBeenCalled();
  });
  it("erro do Supabase dá 500 sem vazar ssid", async () => {
    const spy = vi.spyOn(console, "error").mockImplementation(() => {});
    montar(riotOk(), () => new Response("x", { status: 500 }));
    expect(await entrar({ ssid: SSID })).toEqual({ status: 500, corpo: { erro: "tente de novo" } });
    expect(JSON.stringify(spy.mock.calls)).not.toContain(SSID);
  });
});

const DONA = { id: "c1", nome: "Ana", status: "ok", ativo: true };

describe("atualizar (reconectar)", () => {
  const chave = "k".repeat(43);
  const hash = hashChave(chave);

  it("mesma conta Riot (ou puuid vazio) troca o ssid e grava o puuid num PATCH só", async () => {
    montar(riotOk("Zeus", "puuid-1"), (c) =>
      c.url.includes("/chaves_app") ? json([{ contas: DONA }]) : json([{ nome: "Ana" }]),
    );
    expect(await atualizar({ chave, ssid: SSID })).toEqual({ status: 200, corpo: { nome: "Ana" } });
    expect(chamadas.map((c) => c.method)).toEqual(["GET", "PATCH"]);
    expect(chamadas[0].url).toContain(`/chaves_app?hash=eq.${hash}`);
    const patch = chamadas[1];
    expect(patch.method).toBe("PATCH");
    expect(patch.url).toContain("id=eq.c1");
    expect(decodeURIComponent(patch.url)).toContain("or=(puuid.is.null,puuid.eq.puuid-1)");
    expect(patch.body).toEqual({ ssid: SSID, status: "novo", status_msg: null, puuid: "puuid-1" });
    expect(patch.body).not.toHaveProperty("ativo");
  });
  it("outra conta Riot dá 403 com o nome da conta da chave, sem mexer na linha", async () => {
    montar(riotOk("Outro", "puuid-2"), (c) =>
      c.method === "PATCH" ? json([]) : json([{ contas: DONA }]),
    );
    expect(await atualizar({ chave, ssid: SSID })).toEqual({
      status: 403,
      corpo: { erro: "outra conta Riot", nome: "Ana" },
    });
    expect(chamadas.map((c) => c.method)).toEqual(["GET", "PATCH", "GET"]);
  });
  it("puuid já ligado a outra linha (409) também é outra conta", async () => {
    montar(riotOk("Outro", "puuid-2"), (c) =>
      c.method === "PATCH"
        ? json({ code: "23505" }, 409)
        : json([{ contas: DONA }]),
    );
    expect((await atualizar({ chave, ssid: SSID })).status).toBe(403);
  });
  it("chave desconhecida dá 404", async () => {
    montar(riotOk(), () => json([]));
    expect(await atualizar({ chave, ssid: SSID })).toEqual({
      status: 404,
      corpo: { erro: "conta não encontrada" },
    });
  });
  it("ssid inválido dá 403 login inválido e não toca no Supabase", async () => {
    montar(
      (url) =>
        url.startsWith("https://auth.riotgames.com/authorize") ? new Response("", { status: 200 }) : null,
      () => json([]),
    );
    expect(await atualizar({ chave, ssid: SSID })).toEqual({ status: 403, corpo: { erro: "login inválido" } });
    expect(chamadas).toHaveLength(0);
  });
  it("Riot fora dá 503", async () => {
    montar(
      (url) => (url.startsWith("https://auth.riotgames.com") ? new Response("", { status: 502 }) : null),
      () => json([]),
    );
    expect((await atualizar({ chave, ssid: SSID })).status).toBe(503);
  });
});
