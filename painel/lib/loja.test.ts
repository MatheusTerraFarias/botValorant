import { describe, expect, it } from "vitest";
import { readFileSync } from "node:fs";
import { montarArmamento, type Skin } from "./catalogo";
import { montarColecao, montarLinhas, parseLoadout, parsePosse, porRaridade } from "./colecao";
import { maisApareceram, parseCarteira, parseLoja, precoEstimado, quantasCabem, reais, VP, jaVieram, quandoFoi, vezAnterior } from "./loja";

// Mesmos arquivos dos testes do app: a loja do site tem de bater com a de lá.
const fixture = (n: string) => JSON.parse(readFileSync(`../app-android/app/src/test/resources/${n}.json`, "utf8"));

const catalogo = montarArmamento([
  {
    uuid: "VANDAL", displayName: "Vandal", category: "EEquippableCategory::Rifle", displayIcon: "vandal.png", defaultSkinUuid: "S-PADRAO",
    skins: [
      { uuid: "S-PADRAO", displayName: "Vandal Padrão", levels: [{ uuid: "N-PADRAO" }], chromas: [] },
      { uuid: "S-ONI", displayName: "Vandal\n Oni", displayIcon: "oni.png", themeUuid: "T-ONI", contentTierUuid: "PREMIUM",
        levels: [{ uuid: "N-ONI1" }, { uuid: "N-ONI2", streamedVideo: "v.mp4" }], chromas: [{ uuid: "C1" }, { uuid: "C2", fullRender: "oni-azul.png" }] },
      { uuid: "S-PASSE", displayName: "Vandal Passe", themeUuid: "T-ONI", levels: [{ uuid: "N-PASSE" }], chromas: [] },
    ],
  },
  { uuid: "FACA", displayName: "Faca", category: "EEquippableCategory::Melee", displayIcon: "faca.png",
    skins: [{ uuid: "S-FACA", displayName: "Oni Katana", displayIcon: "k.png", themeUuid: "T-ONI", contentTierUuid: "PREMIUM", levels: [{ uuid: "N-FACA" }], chromas: [] }] },
]);
const premium = { premium: { dev: "Premium", icone: null, cor: "#d1548d" } };
const oni = catalogo.skins["n-oni1"];

describe("loja", () => {
  it("lê o storefront como o app", () => {
    const l = parseLoja(fixture("storefront_completo"), 1000);
    expect(l.diaria.fim).toBe(1000 + 43_200_000);
    expect(l.mercado!.fim).toBe(1000 + 500_000_000);
    expect(l.acessorios!.fim).toBe(1000 + 200_000_000);
    expect(l.diaria.itens.every((o) => o.preco > 0 && o.id === o.id.toLowerCase())).toBe(true);
    expect(l.mercado!.itens.every((o) => o.preco < o.original && o.desconto > 0)).toBe(true);
  });
  it("sem mercado nem acessórios", () => {
    const l = parseLoja(fixture("storefront_minimo"), 0);
    expect(l.diaria.itens).toHaveLength(1);
    expect(l.mercado).toBeNull();
    expect(l.acessorios).toBeNull();
  });
  it("resposta sem o painel é falha, não loja vazia", () => expect(() => parseLoja({}, 0)).toThrow());
  it("saldo: moeda ausente vale 0", () => expect(parseCarteira({ Balances: { [VP]: 260 } })).toEqual({ vp: 260, radianita: 0, kc: 0 }));
  it("quantas cabem, das mais baratas", () => {
    expect(quantasCabem(3000, [2175, 875, 1775, 1275])).toBe(2);
    expect(quantasCabem(0, [875])).toBe(0);
  });
  it("reais e preço estimado; faca em dobro; padrão sem preço", () => {
    expect(reais(1775)).toMatch(/≈ R\$\s66,32/);
    expect(precoEstimado(oni, premium, "rifle")).toBe(1775);
    expect(precoEstimado(catalogo.skins["n-faca"], premium, "melee")).toBe(3550);
    expect(precoEstimado(catalogo.skins["n-padrao"], premium, "rifle")).toBeNull();
  });
  it("mercado repetido no dia seguinte conta uma vez", () => {
    const m = [{ id: "x", preco: 1, preco_original: 2, desconto: 50 }];
    const dia = (data: string, d: string) => ({ data, diaria: [{ id: d, preco: 1 }], mercado: m, acessorios: null });
    expect(maisApareceram([dia("2", "a"), dia("1", "a")])).toEqual([["a", 2], ["x", 1]]);
  });
  it("última vez que veio: a loja aberta agora não conta como a vez anterior", () => {
    const m = [{ id: "x", preco: 1, preco_original: 2, desconto: 50 }];
    const dia = (data: string, d: string, mercado: typeof m | null = null) => ({ data, diaria: [{ id: d, preco: 1 }], mercado, acessorios: null });
    const dias = [dia("2026-12-23", "a", m), dia("2026-12-22", "b", m), dia("2026-12-02", "a"), dia("2026-11-30", "b", m)];
    const diz = (id: string, ds = dias) => vezAnterior(ds, id, "2026-12-23");
    expect(diz("a")).toBe("Última vez há 21 dias");
    expect(diz("x")).toBe("Última vez há 23 dias");
    expect(diz("b")).toBe("Última vez ontem"); // a loja nova ainda não foi guardada
    expect(diz("z")).toBe("Primeira vez desde 30/11");
    expect(diz("z", [])).toBeNull();
  });
  it("tudo o que já veio, com a última data, da mais recente para a mais antiga", () => {
    const dia = (data: string, d: string) => ({ data, diaria: [{ id: d, preco: 1 }], mercado: null, acessorios: null });
    expect(jaVieram([dia("2026-12-03", "a"), dia("2026-12-02", "b"), dia("2026-12-01", "a")])).toEqual([
      { id: "a", vezes: 2, ultima: "2026-12-03" }, { id: "b", vezes: 1, ultima: "2026-12-02" },
    ]);
    expect(quandoFoi("2026-12-01", "2026-12-23")).toBe("01/12, há 22 dias");
    expect(quandoFoi("2026-12-23", "2026-12-23")).toBe("23/12, hoje");
  });
});

describe("coleção", () => {
  const posse = parsePosse({ Entitlements: [{ ItemID: "N-ONI2" }, { ItemID: "desconhecida" }] });
  const loadout = parseLoadout({ Guns: [{ ID: "VANDAL", SkinID: "S-ONI", ChromaID: "C2" }] });
  it("arma com a skin e a cor equipadas; nível 2 conta como a skin", () => {
    const [rifles, facas] = montarColecao(posse, catalogo, loadout);
    expect(rifles).toMatchObject({ categoria: "Rifles", armas: [{ imagem: "oni-azul.png", equipada: { nome: "Vandal Oni" } }] });
    expect(rifles.armas[0].skins.map((s) => s.id)).toEqual(["n-oni1"]);
    expect(facas.armas[0]).toMatchObject({ imagem: "faca.png", equipada: null, skins: [] });
  });
  it("sem loadout, mostra a padrão", () => {
    expect(montarColecao(posse, catalogo, {})[0].armas[0]).toMatchObject({ imagem: "vandal.png", equipada: null });
  });
  it("linha: o que tenho e o que falta, sem prêmio de passe", () => {
    const linhas = montarLinhas(posse, catalogo.skins, { "t-oni": "Oni" }, { oni: "pacote.png" }, ["n-passe"]);
    expect(linhas).toHaveLength(1);
    expect(linhas[0]).toMatchObject({ nome: "Oni", imagem: "pacote.png", banner: true });
    expect([linhas[0].tenho, linhas[0].faltam].map((l) => l.map((s: Skin) => s.nome))).toEqual([["Vandal Oni"], ["Oni Katana"]]);
    expect(montarLinhas(new Set(), catalogo.skins, { "t-oni": "Oni" }, {}, [])).toEqual([]);
  });
  it("por raridade, sem raridade no fim", () => {
    expect(porRaridade([catalogo.skins["n-passe"], oni], premium).map((g) => g.nome)).toEqual(["Premium", "Outras"]);
  });
});
