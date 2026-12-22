import "server-only";
import { type J, lista, num, obj, txt } from "./perfil/json";
import { type Contrato, parseContratosAgente } from "./perfil/maestria";

export type MapaInfo = { nome: string; splash: string | null; faixa: string | null };
export type AgenteInfo = { nome: string; icone: string | null; classe: string | null };
export type Imagem = { nome: string; imagem: string | null };
export type Ato = { nome: string; inicio: number | null; fim: number | null };

const DIA_MS = 86_400_000;
type Memo<T> = { ate: number; valor: Promise<T> };
const memo = new Map<string, Memo<unknown>>();

/**
 * Catálogo público (valorant-api.com, pt-BR), já resumido e guardado 24 h na memória: o JSON de armas passa
 * do limite do cache do Next. Falha não fica guardada e devolve [vazio] (a página sai sem as imagens).
 */
async function catalogo<T>(endpoint: string, vazio: T, montar: (dados: J[]) => T): Promise<T> {
  let m = memo.get(endpoint) as Memo<T> | undefined;
  if (!m || m.ate < Date.now()) {
    const valor = fetch(`https://valorant-api.com/v1/${endpoint}?language=pt-BR`, { cache: "no-store", signal: AbortSignal.timeout(15_000) })
      .then(async (r) => {
        if (!r.ok) throw new Error(`valorant-api ${r.status}`);
        return montar(lista((await r.json()) as J, "data"));
      });
    m = { ate: Date.now() + DIA_MS, valor };
    memo.set(endpoint, m);
  }
  try {
    return await m.valor;
  } catch {
    if (memo.get(endpoint) === m) memo.delete(endpoint);
    return vazio;
  }
}

const id = (o: J) => (txt(o, "uuid") ?? "").toLowerCase();
const nome = (o: J) => txt(o, "displayName") ?? "";
const data = (o: J, k: string) => {
  const t = Date.parse(txt(o, k) ?? "");
  return Number.isNaN(t) ? null : t;
};

export const mapas = () =>
  catalogo<Record<string, MapaInfo>>("maps", {}, (ds) =>
    Object.fromEntries(ds.map((m) => [(txt(m, "mapUrl") ?? "").toLowerCase(), { nome: nome(m), splash: txt(m, "splash"), faixa: txt(m, "listViewIcon") }])));

export const agentes = () =>
  catalogo<Record<string, AgenteInfo>>("agents", {}, (ds) =>
    Object.fromEntries(ds.map((a) => [id(a), { nome: nome(a), icone: txt(a, "displayIcon"), classe: txt(obj(a, "role"), "displayName") }])));

export const armas = () =>
  catalogo<Record<string, Imagem>>("weapons", {}, (ds) =>
    Object.fromEntries(ds.map((a) => [id(a), { nome: nome(a), imagem: txt(a, "displayIcon") }])));

export const cards = () =>
  catalogo<Record<string, { pequeno: string | null; largo: string | null }>>("playercards", {}, (ds) =>
    Object.fromEntries(ds.map((c) => [id(c), { pequeno: txt(c, "smallArt"), largo: txt(c, "wideArt") }])));

/** Tiers do episódio mais novo (o último da lista). */
export const tiers = () =>
  catalogo<Record<number, Imagem>>("competitivetiers", {}, (ds) =>
    Object.fromEntries(lista(ds.at(-1), "tiers").map((t) => [
      num(t, "tier") ?? -1,
      {
        nome: (txt(t, "tierName") ?? "").toLowerCase().replace(/(^|\s)\S/g, (c) => c.toUpperCase()),
        imagem: txt(t, "largeIcon") ?? txt(t, "smallIcon"),
      },
    ])));

const ROMANOS: Record<string, number> = { i: 1, ii: 2, iii: 3, iv: 4, v: 5, vi: 6 };

/** "EPISÓDIO 9" + "ATO III" → "E9, Ato 3"; nome fora do padrão fica como vem. */
export function nomeAto(episodio: string | undefined, ato: string): string {
  const a = /^\s*ato\s+([ivx]+|\d+)\s*$/i.exec(ato)?.[1];
  const e = /^\s*epis[oó]dio\s*(\d+)\s*$/i.exec(episodio ?? "")?.[1];
  const nomeA = a ? `Ato ${ROMANOS[a.toLowerCase()] ?? a}` : ato.trim();
  const nomeE = e ? `E${e}` : (episodio ?? "").trim();
  return nomeE ? `${nomeE}, ${nomeA}` : nomeA;
}

export const atos = () =>
  catalogo<Record<string, Ato>>("seasons", {}, (ds) => {
    const episodios = new Map(ds.filter((s) => !txt(s, "parentUuid")).map((s) => [id(s), nome(s)]));
    return Object.fromEntries(ds.flatMap((s) => {
      const pai = txt(s, "parentUuid")?.toLowerCase();
      return pai ? [[id(s), { nome: nomeAto(episodios.get(pai), nome(s)), inicio: data(s, "startTime"), fim: data(s, "endTime") }]] : [];
    }));
  });

export async function atoAtual(agora = Date.now()): Promise<string | null> {
  return Object.entries(await atos()).find(([, a]) => a.inicio !== null && a.fim !== null && a.inicio <= agora && agora < a.fim)?.[0] ?? null;
}

export const contratosAgente = () => catalogo<Record<string, Contrato>>("contracts", {}, parseContratosAgente);
