import "server-only";

// Mesmo fluxo do bot (valorant_bot/riot.py): ssid → access_token → userinfo.
export const AUTHORIZE_URL =
  "https://auth.riotgames.com/authorize" +
  "?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in" +
  "&client_id=play-valorant-web-prod" +
  "&response_type=token%20id_token&nonce=1&scope=account%20openid";
export const USERINFO_URL = "https://auth.riotgames.com/userinfo";
export const USER_AGENT =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
  "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
export const TIMEOUT_MS = 15000;

export type ResultadoRiot =
  | { tipo: "ok"; puuid: string; nome: string | null; ssid: string }
  | { tipo: "invalido" }
  | { tipo: "fora" };

const INVALIDO = { tipo: "invalido" } as const;
const FORA = { tipo: "fora" } as const;

/** Riot fora do ar ou limitando: o app deve tentar de novo. */
const riotFora = (status: number) => status >= 500 || status === 429;

function ssidRenovado(res: Response): string | null {
  const cookies =
    typeof res.headers.getSetCookie === "function"
      ? res.headers.getSetCookie()
      : (res.headers.get("set-cookie") ?? "").split(/,(?=\s*[^;,=\s]+=)/);
  for (const c of cookies) {
    const m = /^\s*ssid=([^;]*)/.exec(c);
    if (m && m[1]) return m[1];
  }
  return null;
}

function tokenDoLocation(location: string): string | null {
  const i = location.indexOf("#");
  if (i < 0) return null;
  return new URLSearchParams(location.slice(i + 1)).get("access_token");
}

/** Endereço final do login da Riot, colado pela pessoa → access_token. null se não for ele. */
export function tokenDoLink(texto: unknown): string | null {
  if (typeof texto !== "string" || texto.length > 8000) return null;
  let url: URL;
  try {
    url = new URL(texto.trim());
  } catch {
    return null;
  }
  if (url.protocol !== "https:" || !/(^|\.)playvalorant\.com$/.test(url.hostname)) return null;
  const token = tokenDoLocation(url.href);
  return token && /^[A-Za-z0-9._-]{20,3800}$/.test(token) ? token : null; // 3800: cabe num cookie
}

/** ssid → access_token (e o ssid renovado, se a Riot mandar outro). Falha de rede sobe como exceção. */
export async function tokenDoSsid(
  ssid: string,
): Promise<{ tipo: "ok"; token: string; ssid: string } | typeof INVALIDO | typeof FORA> {
  const auth = await fetch(AUTHORIZE_URL, {
    headers: { Cookie: `ssid=${ssid}`, "User-Agent": USER_AGENT },
    redirect: "manual",
    cache: "no-store",
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  if (riotFora(auth.status)) return FORA;
  const location = auth.headers.get("location");
  const token = location ? tokenDoLocation(location) : null;
  return token ? { tipo: "ok", token, ssid: ssidRenovado(auth) ?? ssid } : INVALIDO;
}

/** Valida o ssid na Riot. Nunca loga ssid nem token. */
export async function entrarNaRiot(ssid: string): Promise<ResultadoRiot> {
  try {
    const auth = await tokenDoSsid(ssid);
    if (auth.tipo !== "ok") return auth;
    const { token, ssid: atual } = auth;

    const info = await fetch(USERINFO_URL, {
      headers: { Authorization: `Bearer ${token}`, "User-Agent": USER_AGENT },
      cache: "no-store",
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
    if (riotFora(info.status)) return FORA;
    if (!info.ok) return INVALIDO;
    const corpo = (await info.json()) as { sub?: unknown; acct?: { game_name?: unknown } };
    if (typeof corpo.sub !== "string" || !corpo.sub) return INVALIDO;
    const nick = corpo.acct?.game_name;
    return {
      tipo: "ok",
      puuid: corpo.sub,
      nome: typeof nick === "string" && nick.trim() ? nick.trim().slice(0, 40) : null,
      ssid: atual,
    };
  } catch {
    return FORA;
  }
}
