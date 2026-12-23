import "server-only";
import { type J, lista, num, obj, txt } from "./perfil/json";
import type { MiniMapa } from "./perfil/replay";
import { type Contrato, parseContratosAgente } from "./perfil/maestria";

export type MapaInfo = { nome: string; splash: string | null; faixa: string | null; mini?: MiniMapa | null };
/** [cores]: as do cartaz do agente, em #rrggbb. */
export type AgenteInfo = { nome: string; icone: string | null; classe: string | null; retrato?: string | null; cores?: string[] };
export type Imagem = { nome: string; imagem: string | null };
export type Variacao = { id: string; nome: string; imagem: string | null; video: string | null };
export type Skin = { id: string; skin: string; nome: string; imagem: string | null; arma: string; nomeArma: string; tema: string; tier: string; niveis: Variacao[]; cores: Variacao[] };
export type Arma = Imagem & { id: string; categoria: string; padrao: string | null };
export type Armamento = { armas: Record<string, Arma>; skins: Record<string, Skin> };
export type Raridade = { dev: string; icone: string | null; cor: string | null };
export type Ato = { nome: string; inicio: number | null; fim: number | null };

const DIA_MS = 86_400_000;
type Memo<T> = { ate: number; valor: Promise<T> };
const memo = new Map<string, Memo<unknown>>();

/**
 * Catálogo público (valorant-api.com, pt-BR), já resumido e guardado 24 h na memória: o JSON de armas passa
 * do limite do cache do Next. Falha não fica guardada e devolve [vazio] (a página sai sem as imagens).
 */
async function catalogo<T>(endpoint: string, vazio: T, montar: (dados: J[]) => T, chave = endpoint): Promise<T> {
  let m = memo.get(chave) as Memo<T> | undefined;
  if (!m || m.ate < Date.now()) {
    const valor = fetch(`https://valorant-api.com/v1/${endpoint}?language=pt-BR`, { cache: "no-store", signal: AbortSignal.timeout(15_000) })
      .then(async (r) => {
        if (!r.ok) throw new Error(`valorant-api ${r.status}`);
        return montar(lista((await r.json()) as J, "data"));
      });
    m = { ate: Date.now() + DIA_MS, valor };
    memo.set(chave, m);
  }
  try {
    return await m.valor;
  } catch {
    if (memo.get(chave) === m) memo.delete(chave);
    return vazio;
  }
}

const id = (o: J) => (txt(o, "uuid") ?? "").toLowerCase();
const nome = (o: J) => txt(o, "displayName") ?? "";
const data = (o: J, k: string) => {
  const t = Date.parse(txt(o, k) ?? "");
  return Number.isNaN(t) ? null : t;
};

/** Mapa sem desenho ou sem escala (treino, duelos, Mata-mata em equipe) não tem replay. */
const miniDe = (m: J): MiniMapa | null => {
  const imagem = txt(m, "displayIcon"), xm = num(m, "xMultiplier"), ym = num(m, "yMultiplier");
  return imagem && xm && ym ? { imagem, xm, ym, xs: num(m, "xScalarToAdd") ?? 0, ys: num(m, "yScalarToAdd") ?? 0 } : null;
};

export const mapas = () =>
  catalogo<Record<string, MapaInfo>>("maps", {}, (ds) =>
    Object.fromEntries(ds.map((m) => [(txt(m, "mapUrl") ?? "").toLowerCase(), { nome: nome(m), splash: txt(m, "splash"), faixa: txt(m, "listViewIcon"), mini: miniDe(m) }])));

export const agentes = () =>
  catalogo<Record<string, AgenteInfo>>("agents", {}, (ds) =>
    Object.fromEntries(ds.map((a) => [id(a), { nome: nome(a), icone: txt(a, "displayIcon"), classe: txt(obj(a, "role"), "displayName"), retrato: txt(a, "fullPortrait"),
      cores: Array.isArray(a.backgroundGradientColors) ? a.backgroundGradientColors.filter((c) => /^[0-9a-f]{8}$/i.test(String(c))).map((c) => `#${String(c).slice(0, 6)}`) : [] }])));

const limpo = (t: string) => t.replace(/\s+/g, " ").trim();

/** Armas e skins; a skin é achada pelo uuid do nível 1, o mesmo que a loja usa. */
export const armamento = () =>
  catalogo<Armamento>("weapons", { armas: {}, skins: {} }, montarArmamento);

export function montarArmamento(ds: J[]): Armamento {
  const saida: Armamento = { armas: {}, skins: {} };
  for (const a of ds) {
    const arma = id(a);
    const skins = lista(a, "skins");
    const padrao = txt(a, "defaultSkinUuid") ?? txt(skins.find((s) => /(padrão|standard)$/i.test(limpo(nome(s)))), "uuid");
    saida.armas[arma] = { id: arma, nome: nome(a), imagem: txt(a, "displayIcon"), categoria: txt(a, "category")?.split("::").pop()?.toLowerCase() ?? "", padrao: padrao?.toLowerCase() ?? null };
    for (const s of skins) {
      const niveis = lista(s, "levels"), cores = lista(s, "chromas");
      if (!niveis.length || !id(niveis[0])) continue;
      const nomeSkin = limpo(nome(s));
      const imagem = txt(s, "displayIcon") ?? txt(niveis[0], "displayIcon") ?? txt(cores[0], "fullRender") ?? txt(cores[0], "displayIcon");
      const variacao = (v: J, img: string | null): Variacao => ({ id: id(v), nome: limpo(nome(v)) || nomeSkin, imagem: img ?? imagem, video: txt(v, "streamedVideo") });
      saida.skins[id(niveis[0])] = {
        id: id(niveis[0]), skin: id(s), nome: nomeSkin, imagem, arma, nomeArma: nome(a),
        tema: txt(s, "themeUuid")?.toLowerCase() ?? "", tier: txt(s, "contentTierUuid")?.toLowerCase() ?? "",
        niveis: niveis.map((n) => variacao(n, txt(n, "displayIcon"))),
        cores: cores.map((c) => variacao(c, txt(c, "fullRender") ?? txt(c, "displayIcon"))),
      };
    }
  }
  return saida;
}

export const armas = async (): Promise<Record<string, Imagem>> => (await armamento()).armas;

export const cards = () =>
  catalogo<Record<string, { nome: string; pequeno: string | null; largo: string | null; alto: string | null }>>("playercards", {}, (ds) =>
    Object.fromEntries(ds.map((c) => [id(c), { nome: nome(c), pequeno: txt(c, "smallArt"), largo: txt(c, "wideArt"), alto: txt(c, "largeArt") }])));

export const chaveiros = () =>
  catalogo<Record<string, Imagem>>("buddies/levels", {}, (ds) => Object.fromEntries(ds.map((b) => [id(b), { nome: nome(b), imagem: txt(b, "displayIcon") }])));

export const sprays = () =>
  catalogo<Record<string, Imagem & { animacao: string | null }>>("sprays", {}, (ds) =>
    Object.fromEntries(ds.map((s) => [id(s), { nome: nome(s), imagem: txt(s, "fullTransparentIcon") ?? txt(s, "displayIcon"), animacao: txt(s, "animationGif") }])));

export const titulos = () =>
  catalogo<Record<string, Imagem>>("playertitles", {}, (ds) => Object.fromEntries(ds.map((t) => [id(t), { nome: txt(t, "titleText") ?? nome(t), imagem: null }])));

/** Raridade das skins; a cor vem como RRGGBBAA. */
export const raridades = () =>
  catalogo<Record<string, Raridade>>("contenttiers", {}, (ds) =>
    Object.fromEntries(ds.map((t) => [id(t), { dev: txt(t, "devName") ?? "", icone: txt(t, "displayIcon"), cor: /^[0-9a-f]{8}$/i.test(txt(t, "highlightColor") ?? "") ? `#${txt(t, "highlightColor")!.slice(0, 6)}` : null }])));

export const temas = () => catalogo<Record<string, string>>("themes", {}, (ds) => Object.fromEntries(ds.map((t) => [id(t), limpo(nome(t))])));

/** Nome do pacote em minúsculas → imagem; nome repetido fica com o primeiro. */
export const pacotes = () =>
  catalogo<Record<string, string | null>>("bundles", {}, (ds) =>
    Object.fromEntries(ds.map((b) => [limpo(nome(b)).toLowerCase(), txt(b, "displayIcon2") ?? txt(b, "displayIcon")]).reverse()));

/** Níveis de skin que são prêmio de contrato (passe, evento, agente): não voltam à loja. */
export const niveisDePasse = () =>
  catalogo<string[]>("contracts", [], (ds) =>
    ds.flatMap((c) => lista(obj(c, "content"), "chapters"))
      .flatMap((c) => [...lista(c, "levels").map((n) => obj(n, "reward")), ...lista(c, "freeRewards")])
      .flatMap((p) => (txt(p, "type") === "EquippableSkinLevel" && txt(p, "uuid") ? [txt(p, "uuid")!.toLowerCase()] : [])), "contracts:passe");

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
