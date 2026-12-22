import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
const lerSsid = vi.hoisted(() => vi.fn());
vi.mock("./contas", () => ({ lerSsid }));
import { tokenDoLink } from "./riot";
import { abrirVisita, comSessao, LoginExpirado, RiotHttp, esquecerSessoes, riotGet, ids } from "./riot-cliente";

const f = vi.fn();
const login = () => {
  f.mockResolvedValueOnce(new Response(null, { status: 303, headers: { Location: "https://x/#access_token=TOK" } }))
    .mockResolvedValueOnce(Response.json({ entitlements_token: "ENT" }))
    .mockResolvedValueOnce(Response.json({ sub: "PUUID" }))
    .mockResolvedValueOnce(Response.json({ data: { riotClientVersion: "v1" } }));
};
beforeEach(() => { f.mockReset(); vi.stubGlobal("fetch", f); lerSsid.mockReset().mockResolvedValue("s".repeat(40)); esquecerSessoes(); });
afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers(); });

describe("comSessao", () => {
  it("abre uma vez, reaproveita e manda os cabeçalhos", async () => {
    login();
    f.mockResolvedValueOnce(Response.json({ a: 1 })).mockResolvedValueOnce(Response.json({ a: 2 }));
    expect(await comSessao("c1", (s) => riotGet(s, `x/${s.puuid}`))).toEqual({ a: 1 });
    expect(await comSessao("c1", (s) => riotGet(s, "y"))).toEqual({ a: 2 });
    expect(lerSsid).toHaveBeenCalledTimes(1);
    const [url, init] = f.mock.calls[4];
    expect(url).toBe("https://pd.na.a.pvp.net/x/puuid");
    expect(init.headers["X-Riot-Entitlements-JWT"]).toBe("ENT");
  });
  it("duas partes da página ao mesmo tempo fazem um login só", async () => {
    login();
    f.mockImplementation(async () => Response.json({}));
    await Promise.all([comSessao("c1", (s) => riotGet(s, "a")), comSessao("c1", (s) => riotGet(s, "b"))]);
    expect(lerSsid).toHaveBeenCalledTimes(1);
  });
  it("token vencido reabre uma vez; 400 com sessão nova sobe direto", async () => {
    vi.useFakeTimers();
    login();
    f.mockResolvedValueOnce(Response.json({}));
    await comSessao("c1", (s) => riotGet(s, "a"));
    vi.advanceTimersByTime(120_000);
    f.mockResolvedValueOnce(new Response("", { status: 400 }));
    login();
    f.mockResolvedValueOnce(Response.json({ ok: 1 }));
    expect(await comSessao("c1", (s) => riotGet(s, "a"))).toEqual({ ok: 1 });
    f.mockResolvedValueOnce(new Response("", { status: 400 }));
    await expect(comSessao("c1", (s) => riotGet(s, "a"))).rejects.toBeInstanceOf(RiotHttp);
  });
  it("ssid vencido: LoginExpirado, sem o ssid na mensagem, e a próxima tenta de novo", async () => {
    f.mockResolvedValue(new Response(null, { status: 303, headers: { Location: "https://x/login" } }));
    const e = await comSessao("c1", async () => 1).catch((x) => x);
    expect(e).toBeInstanceOf(LoginExpirado);
    expect(String(e)).not.toContain("ssss");
    await comSessao("c1", async () => 1).catch(() => 0);
    expect(lerSsid).toHaveBeenCalledTimes(2);
  });
});

it("ids: só uuid, minúsculo, sem repetir e com teto", () => {
  const u = "AAAAAAAA-0000-4000-8000-000000000001";
  expect(ids([u, u.toLowerCase(), "../x", 3, null], 8)).toEqual([u.toLowerCase()]);
  expect(ids("x", 8)).toEqual([]);
  expect(ids(Array.from({ length: 20 }, (_, i) => u.slice(0, -2) + String(i + 10)), 8)).toHaveLength(8);
});

describe("visita (sem o app)", () => {
  const T = "t".repeat(40);
  const abrir = () => f.mockResolvedValueOnce(Response.json({ entitlements_token: "E" }))
    .mockResolvedValueOnce(Response.json({ sub: "PUUID", acct: { game_name: "Zeus" } }))
    .mockResolvedValueOnce(Response.json({ data: { riotClientVersion: "v1" } }));
  it("o link certo dá o token; outro site, http e texto solto não", () => {
    expect(tokenDoLink(` https://playvalorant.com/pt-br/opt_in/#access_token=${T}&expires_in=3600 `)).toBe(T);
    for (const x of [`https://playvalorant.com.mal.com/#access_token=${T}`, `http://playvalorant.com/#access_token=${T}`, "oi", "https://playvalorant.com/opt_in", null, `https://playvalorant.com/#access_token=a%0d%0a${T}`])
      expect(tokenDoLink(x)).toBeNull();
  });
  it("abre com o token, sem ler ssid, e a mesma sessão serve às páginas", async () => {
    abrir();
    const v = (await abrirVisita(T))!;
    expect(v).toEqual({ id: "riot:puuid", nome: "Zeus", puuid: "puuid" });
    await abrirVisita(T);
    f.mockResolvedValueOnce(Response.json({ a: 1 }));
    expect(await comSessao(v.id, (s) => riotGet(s, "x"))).toEqual({ a: 1 });
    expect(f).toHaveBeenCalledTimes(4);
    expect(lerSsid).not.toHaveBeenCalled();
  });
  it("token recusado: null; Riot fora: erro; sem sessão na memória: login expirado", async () => {
    f.mockResolvedValueOnce(new Response("", { status: 401 }));
    expect(await abrirVisita(T)).toBeNull();
    f.mockResolvedValueOnce(new Response("", { status: 503 }));
    await expect(abrirVisita(T)).rejects.toBeInstanceOf(RiotHttp);
    await expect(comSessao("riot:x", async () => 1)).rejects.toBeInstanceOf(LoginExpirado);
  });
});
