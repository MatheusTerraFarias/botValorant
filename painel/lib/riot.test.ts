import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import { entrarNaRiot } from "./riot";

const fetchMock = vi.fn();
const SSID = "s".repeat(40);

function redirecionar(location: string | null, ssidNovo?: string): Response {
  const headers = new Headers();
  if (location) headers.set("Location", location);
  if (ssidNovo) headers.append("Set-Cookie", `ssid=${ssidNovo}; Path=/; HttpOnly; Secure`);
  headers.append("Set-Cookie", "tdid=abc; Path=/");
  return new Response(null, { status: 303, headers });
}
const COM_TOKEN =
  "https://playvalorant.com/opt_in#access_token=TOKEN123&scope=openid&id_token=x&token_type=Bearer";
const userinfo = (corpo: object, status = 200) =>
  new Response(JSON.stringify(corpo), { status, headers: { "Content-Type": "application/json" } });

beforeEach(() => {
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

describe("entrarNaRiot", () => {
  it("troca o ssid por puuid e nick, mandando cookie e UA de navegador", async () => {
    fetchMock
      .mockResolvedValueOnce(redirecionar(COM_TOKEN))
      .mockResolvedValueOnce(userinfo({ sub: "puuid-1", acct: { game_name: "Zeus", tag_line: "BR1" } }));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "ok", puuid: "puuid-1", nome: "Zeus", ssid: SSID });
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toContain("https://auth.riotgames.com/authorize?");
    expect(url).toContain("client_id=play-valorant-web-prod");
    expect(init.redirect).toBe("manual");
    expect(init.headers.Cookie).toBe(`ssid=${SSID}`);
    expect(init.headers["User-Agent"]).toContain("Chrome/");
    const [url2, init2] = fetchMock.mock.calls[1];
    expect(url2).toBe("https://auth.riotgames.com/userinfo");
    expect(init2.headers.Authorization).toBe("Bearer TOKEN123");
  });
  it("guarda o ssid renovado pela Riot", async () => {
    fetchMock
      .mockResolvedValueOnce(redirecionar(COM_TOKEN, "ssid-novo"))
      .mockResolvedValueOnce(userinfo({ sub: "puuid-1", acct: {} }));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "ok", puuid: "puuid-1", nome: null, ssid: "ssid-novo" });
  });
  it("redirecionamento sem token é login inválido", async () => {
    fetchMock.mockResolvedValueOnce(redirecionar("https://authenticate.riotgames.com/?client_id=x"));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "invalido" });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
  it("resposta sem Location é login inválido", async () => {
    fetchMock.mockResolvedValueOnce(new Response("<html>", { status: 200 }));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "invalido" });
  });
  it("userinfo 401 ou sem sub é login inválido", async () => {
    fetchMock
      .mockResolvedValueOnce(redirecionar(COM_TOKEN))
      .mockResolvedValueOnce(userinfo({}, 401));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "invalido" });
    fetchMock
      .mockResolvedValueOnce(redirecionar(COM_TOKEN))
      .mockResolvedValueOnce(userinfo({ acct: { game_name: "x" } }));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "invalido" });
  });
  it("Riot fora (rede, 5xx, 429) é tente de novo", async () => {
    fetchMock.mockRejectedValueOnce(new TypeError("fetch failed"));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "fora" });
    fetchMock.mockResolvedValueOnce(new Response("", { status: 502 }));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "fora" });
    fetchMock.mockResolvedValueOnce(new Response("", { status: 429 }));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "fora" });
    fetchMock
      .mockResolvedValueOnce(redirecionar(COM_TOKEN))
      .mockResolvedValueOnce(new Response("", { status: 503 }));
    expect(await entrarNaRiot(SSID)).toEqual({ tipo: "fora" });
  });
});
