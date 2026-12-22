import { beforeEach, expect, it, vi } from "vitest";

const jarra = { set: vi.fn(), delete: vi.fn() };
const abrirVisita = vi.fn();
const idPorPuuid = vi.fn();
const criarSessao = vi.fn();
vi.mock("next/headers", () => ({ cookies: async () => jarra }));
vi.mock("@/lib/riot-cliente", () => ({ abrirVisita: (...a: unknown[]) => abrirVisita(...a) }));
vi.mock("@/lib/contas", () => ({ idPorPuuid: (...a: unknown[]) => idPorPuuid(...a) }));
vi.mock("@/lib/sessao-site", () => ({ COOKIE_RIOT: "visita", COOKIE_SITE: "conta", VALIDADE_SESSAO_MS: 2000, VALIDADE_VISITA_MS: 1000, criarSessao: (...a: unknown[]) => criarSessao(...a) }));
import { POST } from "@/app/api/site/riot/route";

const T = "t".repeat(40);
const pedir = (origem: string | null) =>
  POST(new Request("https://x.test/api/site/riot", {
    method: "POST",
    headers: origem ? { "sec-fetch-site": origem } : {},
    body: JSON.stringify({ link: `https://playvalorant.com/#access_token=${T}` }),
  }));
beforeEach(() => vi.resetAllMocks());

it("recusa pedido de outro site ou sem origem, sem falar com a Riot", async () => {
  for (const o of ["cross-site", "same-site", "none", null]) expect((await pedir(o)).status).toBe(403);
  expect(abrirVisita).not.toHaveBeenCalled();
});

it("com conta: cookie de sessão, nunca o token; sem conta: token só em cookie httpOnly", async () => {
  abrirVisita.mockResolvedValue({ id: "riot:p", nome: "Z", puuid: "p" });
  idPorPuuid.mockResolvedValueOnce("c1").mockResolvedValueOnce(null);
  criarSessao.mockResolvedValue("segredo");
  expect((await pedir("same-origin")).status).toBe(200);
  expect(jarra.set).toHaveBeenLastCalledWith("conta", "segredo", expect.objectContaining({ httpOnly: true }));
  const r = await pedir("same-origin");
  expect(jarra.set).toHaveBeenLastCalledWith("visita", T, expect.objectContaining({ httpOnly: true, maxAge: 1 }));
  expect(await r.text()).not.toContain(T);
});

it("Riot fora do ar: 502 e nenhum cookie", async () => {
  abrirVisita.mockRejectedValue(new Error("x"));
  expect((await pedir("same-origin")).status).toBe(502);
  expect(jarra.set).not.toHaveBeenCalled();
});
