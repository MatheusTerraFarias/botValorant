import type { Arma, Armamento, Imagem, Raridade, Skin } from "./catalogo";
import { type J, lista, txt } from "./perfil/json";

/* Mesmas regras de `colecao/*.kt` e `desejos/Pacotes.kt` do app. */

export const TIPO_SKIN = "e7c63390-eda7-46e0-bb7a-a6abdacd2433";

export const simples = (s: string) => s.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().trim();
const porNome = (a: { nome: string }, b: { nome: string }) => a.nome.localeCompare(b.nome, "pt-BR");

/** `Entitlements[].ItemID`: tudo o que a pessoa tem de um tipo. */
export const parsePosse = (json: J) => new Set(lista(json, "Entitlements").flatMap((e) => txt(e, "ItemID")?.toLowerCase() ?? []));

/** Arma → skin e cor equipadas. */
export type Loadout = Record<string, { skin: string; cor: string | null }>;
export const parseLoadout = (json: J): Loadout =>
  Object.fromEntries(lista(json, "Guns").flatMap((g) => {
    const arma = txt(g, "ID")?.toLowerCase(), skin = txt(g, "SkinID")?.toLowerCase();
    return arma && skin ? [[arma, { skin, cor: txt(g, "ChromaID")?.toLowerCase() ?? null }]] : [];
  }));

/** Skin melhorada aparece pelo nível 2 em diante: qualquer nível conta. */
export const temSkin = (posse: Set<string>, s: Skin) => s.niveis.some((n) => posse.has(n.id));

const CATEGORIAS: [string, string][] = [
  ["rifle", "Rifles"], ["smg", "SMGs"], ["shotgun", "Escopetas"], ["heavy", "Pesadas"], ["sniper", "Snipers"], ["sidearm", "Pistolas"], ["melee", "Corpo a corpo"],
];

/** [skins]: as que a pessoa tem, sem a padrão. [equipada] null = padrão. */
export type ArmaColecao = { arma: Arma; imagem: string | null; equipada: Skin | null; skins: Skin[] };

export function montarColecao(posse: Set<string>, { armas, skins }: Armamento, loadout: Loadout): { categoria: string; armas: ArmaColecao[] }[] {
  const todas = Object.values(skins);
  const lidas = Object.values(armas).map((arma): ArmaColecao => {
    const eq = loadout[arma.id];
    const equipada = todas.find((s) => s.arma === arma.id && s.skin === eq?.skin && s.skin !== arma.padrao) ?? null;
    const cor = equipada?.cores.findIndex((c) => c.id === eq.cor) ?? 0;
    return {
      arma, equipada,
      imagem: equipada ? ((cor > 0 && equipada.cores[cor].imagem) || equipada.imagem || arma.imagem) : arma.imagem,
      skins: todas.filter((s) => s.arma === arma.id && s.skin !== arma.padrao && (s === equipada || temSkin(posse, s))).sort(porNome),
    };
  });
  const conhecidas = new Set(CATEGORIAS.map(([c]) => c));
  return [...CATEGORIAS, ["", "Outras"]]
    .map(([c, categoria]) => ({ categoria, armas: lidas.filter((a) => (c ? a.arma.categoria === c : !conhecidas.has(a.arma.categoria))).sort((a, b) => porNome(a.arma, b.arma)) }))
    .filter((g) => g.armas.length);
}

export const NOMES_TIER: [string, string][] = [["Ultra", "Ultra"], ["Exclusive", "Exclusiva"], ["Premium", "Premium"], ["Deluxe", "Deluxe"], ["Select", "Select"]];

/** Da mais rara à mais comum; sem raridade conhecida vai para "Outras". */
export function porRaridade(skins: Skin[], raridades: Record<string, Raridade>) {
  const dev = (s: Skin) => NOMES_TIER.find(([d]) => d === raridades[s.tier]?.dev)?.[0] ?? null;
  return [...NOMES_TIER, [null, "Outras"] as const]
    .map(([d, nome]) => ({ nome, raridade: Object.values(raridades).find((r) => r.dev === d) ?? null, skins: skins.filter((s) => dev(s) === d) }))
    .filter((g) => g.skins.length);
}

/** [imagem] é a arte do pacote ou, sem ela ([banner] false), a da primeira skin. */
export type Linha = { nome: string; imagem: string | null; banner: boolean; tenho: Skin[]; faltam: Skin[] };

/**
 * Linhas (Reaver, Oni…) em que a pessoa tem alguma skin; as mais perto de completar primeiro, completas no fim.
 * Padrão, prêmio de passe e Champions ficam de fora: não voltam à loja.
 */
export function montarLinhas(posse: Set<string>, skins: Record<string, Skin>, temas: Record<string, string>, pacotes: Record<string, string | null>, passe: Iterable<string>): Linha[] {
  const dePasse = new Set(passe);
  const grupos = new Map<string, { nome: string; skins: Skin[] }>();
  for (const s of Object.values(skins)) {
    const tema = temas[s.tema]?.trim();
    if (!tema || /^(padrão|standard|champions.*)$/i.test(tema) || /(padrão|standard)$/i.test(s.nome) || s.niveis.some((n) => dePasse.has(n.id))) continue;
    const chave = tema.toLowerCase();
    if (!grupos.has(chave)) grupos.set(chave, { nome: tema, skins: [] });
    grupos.get(chave)!.skins.push(s);
  }
  const fracao = (l: Linha) => l.tenho.length / (l.tenho.length + l.faltam.length);
  const total = (l: Linha) => l.tenho.length + l.faltam.length;
  return [...grupos].map(([chave, g]): Linha => {
    const todas = g.skins.sort(porNome);
    return {
      nome: g.nome, imagem: pacotes[chave] ?? todas.find((s) => s.imagem)?.imagem ?? null, banner: !!pacotes[chave],
      tenho: todas.filter((s) => temSkin(posse, s)), faltam: todas.filter((s) => !temSkin(posse, s)),
    };
  }).filter((l) => l.tenho.length)
    .sort((a, b) => Number(!a.faltam.length) - Number(!b.faltam.length) || fracao(b) - fracao(a) || total(b) - total(a) || porNome(a, b));
}

/** Itens de um tipo que a pessoa tem, por nome; sem nome no catálogo fica de fora. */
export const itensDoTipo = <T extends Pick<Imagem, "nome">>(posse: Set<string>, catalogo: Record<string, T>) =>
  [...posse].flatMap((id) => (catalogo[id]?.nome ? [{ ...catalogo[id], id }] : [])).sort(porNome);
