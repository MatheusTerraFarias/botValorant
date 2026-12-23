import type { Raridade, Skin } from "./catalogo";
import type { DiaHistorico } from "./historico";
import { type J, lista, num, obj, txt } from "./perfil/json";

/* Mesmas contas de `loja/*.kt` do app. */

export const VP = "85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741";
export const KC = "85ca954a-41f2-ce94-9b45-8ca3dd39a00d";
export const RADIANITA = "e59aa87c-4cbf-517a-5983-6e81511be9b7";
/** O pacote de R$ 199,90 dá 5.350 VP. */
const REAIS_POR_VP = 199.9 / 5350;

export const TIPOS: Record<string, string> = {
  "dd3bf334-87f3-40bd-b043-682a57a8dc3a": "Chaveiro",
  "d5f120f8-ff8c-4aac-92ea-f2b5acbe9475": "Spray",
  "3f296c07-64c3-494c-923b-fe692a4fa1bd": "Card",
  "de7caa6b-adf7-4588-bbd1-143831e786c6": "Título",
};

export type Oferta = { id: string; preco: number };
export type OfertaNoturna = Oferta & { original: number; desconto: number };
export type OfertaAcessorio = Oferta & { tipo: string };
/** [fim] em ms: quando a oferta troca. */
type Parte<T> = { itens: T[]; fim: number };
export type Loja = { diaria: Parte<Oferta>; mercado: Parte<OfertaNoturna> | null; acessorios: Parte<OfertaAcessorio> | null };

const premio = (oferta: J | null) => lista(oferta, "Rewards")[0] ?? null;
const custo = (o: J | null, k: string, moeda: string) => num(obj(o, k), moeda) ?? 0;

/** Storefront v3 da Riot; sem o painel da loja diária é resposta estranha, e lança. */
export function parseLoja(json: J, agora: number): Loja {
  const painel = obj(json, "SkinsPanelLayout");
  if (!painel) throw new Error("loja sem painel");
  const fim = (o: J | null, k: string) => agora + (num(o, k) ?? 0) * 1000;
  const item = (o: J | null) => txt(premio(o), "ItemID")?.toLowerCase();
  const bonus = obj(json, "BonusStore"), aces = obj(json, "AccessoryStore");
  const mercado = lista(bonus, "BonusStoreOffers").flatMap((o) => {
    const id = item(obj(o, "Offer"));
    return id ? [{ id, preco: custo(o, "DiscountCosts", VP), original: custo(obj(o, "Offer"), "Cost", VP), desconto: Math.round(num(o, "DiscountPercent") ?? 0) }] : [];
  });
  const acessorios = lista(aces, "AccessoryStoreOffers").flatMap((o) => {
    const oferta = obj(o, "Offer"), id = item(oferta);
    return id ? [{ id, tipo: txt(premio(oferta), "ItemTypeID")?.toLowerCase() ?? "", preco: custo(oferta, "Cost", KC) }] : [];
  });
  return {
    diaria: {
      itens: lista(painel, "SingleItemStoreOffers").flatMap((o) => (item(o) ? [{ id: item(o)!, preco: custo(o, "Cost", VP) }] : [])),
      fim: fim(painel, "SingleItemOffersRemainingDurationInSeconds"),
    },
    mercado: mercado.length ? { itens: mercado, fim: fim(bonus, "BonusStoreRemainingDurationInSeconds") } : null,
    acessorios: acessorios.length ? { itens: acessorios, fim: fim(aces, "AccessoryStoreRemainingDurationInSeconds") } : null,
  };
}

export type Carteira = { vp: number; radianita: number; kc: number };
export const parseCarteira = (json: J): Carteira => ({
  vp: custo(json, "Balances", VP), radianita: custo(json, "Balances", RADIANITA), kc: custo(json, "Balances", KC),
});

/** Quantas skins cabem no saldo, das mais baratas para as mais caras. */
export function quantasCabem(vp: number, precos: number[]): number {
  let n = 0;
  for (const p of [...precos].sort((a, b) => a - b)) {
    if (p > vp) break;
    vp -= p;
    n++;
  }
  return n;
}

export const milhar = (n: number) => n.toLocaleString("pt-BR");
export const reais = (vp: number) => `≈ ${(vp * REAIS_POR_VP).toLocaleString("pt-BR", { style: "currency", currency: "BRL" })}`;

const PRECOS: Record<string, number> = { Select: 875, Deluxe: 1275, Premium: 1775, Exclusive: 2175, Ultra: 2475 };

/** Preço estimado pela raridade (faca custa o dobro); a Riot não publica. Skin padrão não tem. */
export function precoEstimado(s: Skin, raridades: Record<string, Raridade>, categoria: string | undefined): number | null {
  const base = PRECOS[raridades[s.tier]?.dev ?? ""];
  return base ? base * (categoria === "melee" ? 2 : 1) : null;
}

/** As que mais apareceram; o mercado noturno repetido de um dia para o outro conta uma vez. */
export function maisApareceram(dias: DiaHistorico[], n = 5): [string, number][] {
  const vezes = new Map<string, number>();
  dias.forEach((d, i) => {
    const ontem = new Set(dias[i + 1]?.mercado?.map((m) => m.id));
    for (const id of [...d.diaria.map((o) => o.id), ...(d.mercado ?? []).map((m) => m.id).filter((m) => !ontem.has(m))]) vezes.set(id, (vezes.get(id) ?? 0) + 1);
  });
  return [...vezes].sort(([a, x], [b, y]) => y - x || (a < b ? -1 : 1)).slice(0, n);
}

/** "02/12" */
export const dataCurta = (d: string) => d.split("-").reverse().slice(0, 2).join("/");
const haQuanto = (data: string, hoje: string) => {
  const n = Math.round((Date.parse(hoje) - Date.parse(data)) / 86_400_000);
  return n <= 0 ? "hoje" : n === 1 ? "ontem" : `há ${n} dias`;
};
export const quandoFoi = (data: string, hoje: string) => `${dataCurta(data)}, ${haQuanto(data, hoje)}`;

const veio = (d: DiaHistorico, id: string) => d.diaria.some((o) => o.id === id) || !!d.mercado?.some((o) => o.id === id);

/** A vez anterior de uma skin que está na loja agora: os dias seguidos até hoje com ela são esta mesma vez. */
export function vezAnterior(dias: DiaHistorico[], id: string, hoje: string): string | null {
  if (!dias.length) return null;
  const semEla = dias.findIndex((d) => !veio(d, id));
  const antes = dias.find((d, i) => semEla >= 0 && i > semEla && veio(d, id));
  return antes ? `Última vez ${haQuanto(antes.data, hoje)}` : `Primeira vez desde ${dataCurta(dias.at(-1)!.data)}`;
}

/** Toda skin que já veio, da vista mais recentemente à mais antiga. */
export const jaVieram = (dias: DiaHistorico[]) =>
  maisApareceram(dias, Infinity).map(([id, vezes]) => ({ id, vezes, ultima: dias.find((d) => veio(d, id))!.data }))
    .sort((a, b) => (a.ultima < b.ultima ? 1 : a.ultima > b.ultima ? -1 : 0));
