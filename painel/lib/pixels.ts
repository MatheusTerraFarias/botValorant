import type { MapaInfo } from "./catalogo";

/* Regras de Pixels.kt: vídeos escolhidos a dedo por mapa, agente e lado. */

export type Lado = "ataque" | "defesa";
/** [mapa] "*" vale para todos; [lado] null vale para os dois; [curto] é um Short (vídeo em pé). */
export type VideoPixel = { mapa: string; agente: string; lado: Lado | null; id: string; curto: boolean; titulo: string; canal: string };
export type PixelSalvo = { mapa: string; agente: string; lado: Lado; titulo: string; link: string };

const LADOS: Record<string, Lado | null> = { ataque: "ataque", defesa: "defesa", ambos: null };

/** "mapa|agente|lado|id|tipo|titulo|canal"; comentário e linha ruim saem. */
export const lerVideos = (texto: string): VideoPixel[] =>
  texto.split(/\r?\n/).flatMap((l) => {
    if (!l.trim() || l.startsWith("#")) return [];
    const [mapa, agente, lado, id, tipo, titulo, canal] = l.split("|").map((c) => c.trim());
    if (canal === undefined || !/^[\w-]{11}$/.test(id) || !titulo || !(lado.toLowerCase() in LADOS)) return [];
    return [{ mapa, agente, lado: LADOS[lado.toLowerCase()], id, curto: tipo === "s", titulo, canal }];
  });

const igual = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

/** Os do mapa primeiro, depois os que servem em todos. */
export function videosDe(todos: VideoPixel[], mapa: string, agente: string, lado: Lado): VideoPixel[] {
  const dele = todos.filter((v) => igual(v.agente, agente) && (v.lado === null || v.lado === lado));
  return [...dele.filter((v) => igual(v.mapa, mapa)), ...dele.filter((v) => v.mapa === "*")];
}

/** Nome do agente em minúsculas → quantos vídeos ele tem no mapa. */
export function videosPorAgente(todos: VideoPixel[], mapa: string): Map<string, number> {
  const n = new Map<string, number>();
  for (const v of todos) if (v.mapa === "*" || igual(v.mapa, mapa)) n.set(v.agente.toLowerCase(), (n.get(v.agente.toLowerCase()) ?? 0) + 1);
  return n;
}

const FORA = new Set(["piazza", "kasbah", "drift", "glitch", "district", "contenda", "treinamento básico", "the range"]);

/** Só os mapas com ataque e defesa; os de modos especiais saem. */
export const mapasDePixel = (mapas: Record<string, MapaInfo>): MapaInfo[] =>
  Object.values(mapas)
    .filter((m) => { const n = m.nome.trim().toLowerCase(); return n && m.splash && !n.startsWith("duelo") && !FORA.has(n); })
    .sort((a, b) => a.nome.localeCompare(b.nome));

export const buscaNoYoutube = (agente: string, mapa: string, lado: Lado) =>
  `https://www.youtube.com/results?${new URLSearchParams({ search_query: `valorant lineups ${agente} ${mapa} ${lado === "ataque" ? "attack" : "defense"}` })}`;

/** Link http(s) limpo, "" se vazio, null se não for link (barra javascript: e afins). */
export function linkDePixel(texto: string): string | null {
  const t = texto.trim();
  if (!t) return "";
  if (!/^https?:\/\/\S+$/i.test(t) || !URL.canParse(t)) return null;
  return t;
}

/** O que veio do navegador pode ter sido mexido: só passa pixel completo e com link seguro. */
export const pixelsDe = (v: unknown): PixelSalvo[] =>
  Array.isArray(v) ? v.flatMap((p) => {
    const link = typeof p?.link === "string" ? linkDePixel(p.link) : null;
    const ok = [p?.mapa, p?.agente, p?.titulo].every((t) => typeof t === "string" && t) && (p.lado === "ataque" || p.lado === "defesa");
    return ok && link !== null ? [{ mapa: p.mapa, agente: p.agente, lado: p.lado, titulo: p.titulo.slice(0, 60), link }] : [];
  }) : [];
