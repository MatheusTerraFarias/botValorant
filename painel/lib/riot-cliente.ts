import "server-only";
import { lerSsid } from "./contas";
import { hashChave } from "./chave-app";
import { TIMEOUT_MS, USERINFO_URL, USER_AGENT, tokenDoSsid } from "./riot";
import type { J } from "./perfil/json";

export type SessaoRiot = { token: string; entitlements: string; puuid: string; nick: string; versao: string; aberta: number };

/** O login guardado não vale mais: a pessoa precisa entrar de novo no app. */
export class LoginExpirado extends Error {
  constructor() {
    super("Login da Riot expirado");
  }
}
/** Status de erro da Riot; a mensagem leva só o código. */
export class RiotHttp extends Error {
  constructor(readonly codigo: number) {
    super(`Riot respondeu HTTP ${codigo}`);
  }
}

const PD = "https://pd.na.a.pvp.net";
const VALIDADE_MS = 45 * 60_000; // o token da Riot dura 1 h
const NOVA_MS = 60_000;
// Mesmo valor do app e do bot.
const PLATAFORMA = Buffer.from(
  '{\r\n\t"platformType": "PC",\r\n\t"platformOS": "Windows",\r\n\t"platformOSVersion": "10.0.19042.1.256.64bit",\r\n\t"platformChipset": "Unknown"\r\n}',
).toString("base64");

/** Sessões só na memória do servidor, por conta. */
const sessoes = new Map<string, { ate: number; sessao: Promise<SessaoRiot> }>();
export const esquecerSessoes = () => sessoes.clear();

async function pedir(url: string, headers: Record<string, string>, init: RequestInit = {}): Promise<unknown> {
  const res = await fetch(url, { ...init, headers, cache: "no-store", signal: AbortSignal.timeout(TIMEOUT_MS) });
  if (!res.ok) throw new RiotHttp(res.status);
  return res.json();
}

/** Visitante não tem conta no banco: o id é este prefixo + puuid. */
const VISITA = "riot:";
export const ehVisita = (contaId: string) => contaId.startsWith(VISITA);

async function abrir(contaId: string): Promise<SessaoRiot> {
  if (ehVisita(contaId)) throw new LoginExpirado(); // sem ssid não há como renovar
  const ssid = await lerSsid(contaId);
  if (!ssid) throw new LoginExpirado();
  const auth = await tokenDoSsid(ssid);
  if (auth.tipo === "invalido") throw new LoginExpirado();
  if (auth.tipo === "fora") throw new RiotHttp(503);
  return comToken(auth.token);
}

async function comToken(token: string): Promise<SessaoRiot> {
  const h = { Authorization: `Bearer ${token}`, "User-Agent": USER_AGENT };
  const ent = (await pedir("https://entitlements.auth.riotgames.com/api/token/v1", { ...h, "Content-Type": "application/json" }, { method: "POST", body: "{}" })) as { entitlements_token: string };
  const info = (await pedir(USERINFO_URL, h)) as { sub: string; acct?: { game_name?: string } };
  const versao = (await pedir("https://valorant-api.com/v1/version", {})) as { data: { riotClientVersion: string } };
  return { nick: info.acct?.game_name?.trim().slice(0, 40) || "Visitante", token, entitlements: ent.entitlements_token, puuid: info.sub.toLowerCase(), versao: versao.data.riotClientVersion, aberta: Date.now() };
}

/** Abre a visita com o token do cookie; null se a Riot não o aceita mais. Fora do ar sobe como RiotHttp. */
export async function abrirVisita(token: string): Promise<{ id: string; nome: string; puuid: string } | null> {
  const chave = `token:${hashChave(token)}`;
  let m = sessoes.get(chave);
  if (!m || m.ate < Date.now()) {
    m = { ate: Date.now() + VALIDADE_MS, sessao: comToken(token) };
    sessoes.set(chave, m);
  }
  try {
    const s = await m.sessao;
    sessoes.set(VISITA + s.puuid, m);
    return { id: VISITA + s.puuid, nome: s.nick, puuid: s.puuid };
  } catch (e) {
    sessoes.delete(chave);
    if (e instanceof RiotHttp && e.codigo >= 400 && e.codigo < 500 && e.codigo !== 429) return null;
    throw e;
  }
}

function sessaoDe(contaId: string): Promise<SessaoRiot> {
  const atual = sessoes.get(contaId);
  if (atual && atual.ate > Date.now()) return atual.sessao;
  const sessao = abrir(contaId);
  const entrada = { ate: Date.now() + VALIDADE_MS, sessao };
  sessoes.set(contaId, entrada);
  sessao.catch(() => {
    if (sessoes.get(contaId) === entrada) sessoes.delete(contaId);
  });
  return sessao;
}

/** Roda [f] com a sessão da conta; se um token antigo levou 400/401, reabre uma vez. */
export async function comSessao<T>(contaId: string, f: (s: SessaoRiot) => Promise<T>): Promise<T> {
  const s = await sessaoDe(contaId);
  try {
    return await f(s);
  } catch (e) {
    const vencida = e instanceof RiotHttp && (e.codigo === 400 || e.codigo === 401) && Date.now() - s.aberta > NOVA_MS;
    if (!vencida) throw e;
    if ((await sessoes.get(contaId)?.sessao.catch(() => null)) === s) sessoes.delete(contaId);
    return f(await sessaoDe(contaId));
  }
}

const cabecalhos = (s: SessaoRiot) => ({
  Authorization: `Bearer ${s.token}`,
  "X-Riot-Entitlements-JWT": s.entitlements,
  "X-Riot-ClientVersion": s.versao,
  "X-Riot-ClientPlatform": PLATAFORMA,
});

export const riotGet = (s: SessaoRiot, caminho: string) => pedir(`${PD}/${caminho}`, cabecalhos(s)) as Promise<J>;

/** A loja é lida com POST e corpo vazio; não compra nada. */
export const riotLoja = (s: SessaoRiot) =>
  pedir(`${PD}/store/v3/storefront/${s.puuid}`, { ...cabecalhos(s), "Content-Type": "application/json" }, { method: "POST", body: "{}" }) as Promise<J>;

/** name-service: puuid → nome e tag. */
export async function riotNomes(s: SessaoRiot, puuids: string[]): Promise<Map<string, { nome: string; tag: string }>> {
  if (!puuids.length) return new Map();
  const r = (await pedir(`${PD}/name-service/v2/players`, { ...cabecalhos(s), "Content-Type": "application/json" }, {
    method: "PUT",
    body: JSON.stringify(puuids),
  })) as { Subject: string; GameName: string; TagLine: string }[];
  return new Map(r.map((n) => [n.Subject.toLowerCase(), { nome: n.GameName, tag: n.TagLine }]));
}

export const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

/** Ids de partida vindos do navegador: só uuid, sem repetir, no máximo [max]. */
export function ids(entrada: unknown, max: number): string[] {
  if (!Array.isArray(entrada)) return [];
  const bons = entrada.filter((x) => typeof x === "string").map((x: string) => x.toLowerCase()).filter((x) => UUID.test(x));
  return [...new Set(bons)].slice(0, max);
}
