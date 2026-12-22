import { type J, num, obj, txt } from "./json";

export type Elo = { tier: number; rr: number; maiorTier: number };
const PRIMEIRO_TIER = 3; // 0–2 são "sem classificação"

/** `mmr/v1/players/{puuid}` → elo do ato, com as mesmas regras de Elo.kt. */
export function parseElo(json: J, temporadaAtual: string | null): Elo | null {
  const ultima = obj(json, "LatestCompetitiveUpdate");
  const daUltimaTemp = txt(ultima, "SeasonID")?.toLowerCase() ?? null;
  const temporada = temporadaAtual?.toLowerCase() ?? daUltimaTemp;
  const atos = obj(obj(obj(json, "QueueSkills"), "competitive"), "SeasonalInfoBySeasonID");
  if (!temporada || !atos) return null;
  const ato = Object.entries(atos).find(([k]) => k.toLowerCase() === temporada)?.[1] as J | undefined;
  if (!ato) return null;
  const depois = num(ultima, "TierAfterUpdate") ?? 0;
  const usaUltima = daUltimaTemp === temporada && depois >= PRIMEIRO_TIER;
  const tier = usaUltima ? depois : (num(ato, "CompetitiveTier") ?? 0);
  if (tier < PRIMEIRO_TIER) return null;
  const rr = (usaUltima ? num(ultima, "RankedRatingAfterUpdate") : num(ato, "RankedRating")) ?? 0;
  const comVitoria = Object.keys(obj(ato, "WinsByTier") ?? {}).map(Number).filter(Number.isInteger);
  return { tier, rr, maiorTier: Math.max(...comVitoria, num(ato, "CompetitiveTier") ?? 0, tier) };
}
