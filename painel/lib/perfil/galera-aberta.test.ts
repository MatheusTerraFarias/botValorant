import { beforeEach, expect, it, vi } from "vitest";

const m = vi.hoisted(() => ({ daGalera: vi.fn(), galerasDaConta: vi.fn(), grupoDoBot: vi.fn() }));
vi.mock("server-only", () => ({}));
vi.mock("../galeras", () => ({ daGalera: m.daGalera, galerasDaConta: m.galerasDaConta }));
vi.mock("../grupo", () => ({ grupoDoBot: m.grupoDoBot, partidasDoMembro: vi.fn() }));
import { conhecidos, grupo } from "./dados";

const conta = (ativo: boolean) => ({ id: "eu", nome: "Eu", ativo, puuid: null });
beforeEach(() => {
  vi.resetAllMocks();
  m.grupoDoBot.mockImplementation(async (_a, _p, ids?: string[]) => (ids ?? ["eu", "principal"]).map((id) => ({ id })));
});

it("quem não está na principal não a vê, nem pedindo", async () => {
  expect(await grupo(conta(false), null)).toEqual([]);
  expect(m.grupoDoBot).not.toHaveBeenCalled();
});
it("galera própria: só para quem está nela, e só os membros dela", async () => {
  m.daGalera.mockResolvedValueOnce(null);
  expect(await grupo(conta(true), "g")).toEqual([]);
  expect(m.grupoDoBot).not.toHaveBeenCalled();
  m.daGalera.mockResolvedValueOnce(["eu", "b"]);
  expect((await grupo(conta(true), "g")).map((x) => x.id)).toEqual(["eu", "b"]);
  expect(m.daGalera).toHaveBeenCalledWith("g", "eu");
});
it("aliados: junta as galeras sem repetir e sem a principal para quem está fora", async () => {
  m.galerasDaConta.mockResolvedValue([{ id: "g" }, { id: "h" }]);
  m.daGalera.mockImplementation(async (g) => (g === "g" ? ["eu", "b"] : ["eu", "c"]));
  expect((await conhecidos(conta(false))).map((x) => x.id)).toEqual(["eu", "b", "c"]);
  expect((await conhecidos(conta(true))).map((x) => x.id)).toEqual(["eu", "principal", "b", "c"]);
});
