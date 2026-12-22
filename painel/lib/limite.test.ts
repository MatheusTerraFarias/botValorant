import { beforeEach, expect, it, vi } from "vitest";
const chamar = vi.hoisted(() => vi.fn());
vi.mock("./supabase", () => ({ chamar }));
import { dentroDoLimite, ipDentroDoLimite } from "./limite";

const total = (n: number) => chamar.mockResolvedValueOnce(new Response(String(n)));
const chaveDe = async (ip: string) => {
  total(1);
  await ipDentroDoLimite(new Headers({ "x-real-ip": ip }), "admin", 5);
  return chamar.mock.lastCall![2].body.p_chave as string;
};
beforeEach(() => chamar.mockReset());

it("deixa até o limite e barra a partir do seguinte", async () => {
  total(5);
  expect(await dentroDoLimite("a", 5, 60)).toBe(true);
  total(6);
  expect(await dentroDoLimite("a", 5, 60)).toBe(false);
});

it("banco fora do ar não tranca ninguém", async () => {
  vi.spyOn(console, "error").mockImplementation(() => {});
  chamar.mockRejectedValueOnce(new Error("Supabase respondeu 404"));
  expect(await dentroDoLimite("a", 5, 60)).toBe(true);
});

it("conta por conexão sem guardar o IP; no IPv6 vale o bloco /64", async () => {
  expect(await chaveDe("203.0.113.7")).not.toContain("203.0.113.7");
  expect(await chaveDe("203.0.113.7")).not.toBe(await chaveDe("203.0.113.8"));
  expect(await chaveDe("2804:14d:1:2:aaaa::1")).toBe(await chaveDe("2804:14d:1:2:bbbb:1:2:3"));
  expect(await chaveDe("2804:14d:1:2::1")).not.toBe(await chaveDe("2804:14d:1:3::1"));
});
