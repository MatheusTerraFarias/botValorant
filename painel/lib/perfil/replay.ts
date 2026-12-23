import { type J, lista, num, obj, txt } from "./json";

/** Desenho do mapa visto de cima e a escala que leva a posição do jogo para ele. */
export type MiniMapa = { imagem: string; xm: number; ym: number; xs: number; ys: number };
/** Posição em % do desenho do mapa. */
export type Ponto = { x: number; y: number };
export type Posicao = Ponto & { puuid: string };
/** Um acontecimento do round; [com] = o que matou quando não há [arma], ou o local do plantio. */
export type Momento = Ponto & {
  ms: number;
  tipo: "abate" | "plantou" | "desarmou";
  quem: string | null;
  vitima: string | null;
  arma: string | null;
  com: string;
  vivos: Posicao[];
};

const COM: Record<string, string> = { Ability: "Habilidade", Bomb: "Spike", Fall: "Queda", Melee: "Faca" };

/** Os momentos de cada round, em ordem; só entra o que a Riot mandou com posição. */
export function parseReplay(json: J, m: MiniMapa): Momento[][] {
  const pct = (n: number) => Math.round(n * 1000) / 10;
  const ponto = (o: J | null): Ponto | null => {
    const x = num(o, "x"), y = num(o, "y");
    return x === null || y === null ? null : { x: pct(y * m.xm + m.xs), y: pct(x * m.ym + m.ys) }; // eixos trocados no jogo
  };
  const quem = (o: J, k: string) => txt(o, k)?.toLowerCase() ?? null;
  const vivos = (o: J, k: string): Posicao[] =>
    lista(o, k).flatMap((p) => {
      const onde = ponto(obj(p, "location")), puuid = quem(p, "subject");
      return onde && puuid ? [{ puuid, ...onde }] : [];
    });
  const raiz = lista(json, "kills");
  return lista(json, "roundResults").map((r, i) => {
    const n = num(r, "roundNum") ?? i;
    const abates = raiz.length ? raiz.filter((k) => num(k, "round") === n) : lista(r, "playerStats").flatMap((s) => lista(s, "kills"));
    const saida = abates.flatMap((k): Momento[] => {
      const onde = ponto(obj(k, "victimLocation")), fim = obj(k, "finishingDamage"), vitima = quem(k, "victim");
      if (!onde || !vitima) return [];
      const tipo = txt(fim, "damageType") ?? "", matador = quem(k, "killer");
      const arma = tipo === "Weapon" ? quem(fim ?? {}, "damageItem") : null;
      return [{ ms: num(k, "roundTime") ?? 0, tipo: "abate", quem: matador === vitima ? null : matador, vitima, arma, com: arma ? "" : (COM[tipo] ?? ""), ...onde, vivos: vivos(k, "playerLocations") }];
    });
    for (const [tipo, autor, acao] of [["plantou", "bombPlanter", "plant"], ["desarmou", "bombDefuser", "defuse"]] as const) {
      const onde = ponto(obj(r, `${acao}Location`)), q = quem(r, autor);
      if (onde && q) saida.push({ ms: num(r, `${acao}RoundTime`) ?? 0, tipo, quem: q, vitima: null, arma: null, com: tipo === "plantou" ? (txt(r, "plantSite") ?? "") : "", ...onde, vivos: vivos(r, `${acao}PlayerLocations`) });
    }
    return saida.sort((a, b) => a.ms - b.ms);
  });
}

/** O que aparece no mapa no momento [i]. */
export function cena(ms: Momento[], i: number): { vivos: Posicao[]; mortos: Posicao[]; spike: Ponto | null } {
  const ate = ms.slice(0, i + 1);
  const vivos = ate.findLast((m) => m.tipo === "abate" || m.vivos.length > 0)?.vivos ?? [];
  const mortos = new Map(ate.flatMap((m) => (m.vitima ? [[m.vitima, { puuid: m.vitima, x: m.x, y: m.y }] as const] : [])));
  vivos.forEach((v) => mortos.delete(v.puuid));
  const planta = ate.find((m) => m.tipo === "plantou");
  return { vivos, mortos: [...mortos.values()], spike: planta ? { x: planta.x, y: planta.y } : null };
}

export const relogio = (ms: number) => `${Math.floor(ms / 60_000)}:${String(Math.floor(ms / 1000) % 60).padStart(2, "0")}`;
