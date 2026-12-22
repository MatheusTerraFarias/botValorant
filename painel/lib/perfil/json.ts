/** Leitura tolerante do JSON da Riot: tipo errado ou ausente vira null, nunca exceção. */
export type J = Record<string, unknown>;

const ehObj = (v: unknown): v is J => typeof v === "object" && v !== null && !Array.isArray(v);

export function obj(o: J | null | undefined, k: string): J | null {
  const v = o?.[k];
  return ehObj(v) ? v : null;
}
export function lista(o: J | null | undefined, k: string): J[] {
  const v = o?.[k];
  return Array.isArray(v) ? v.filter(ehObj) : [];
}
export function txt(o: J | null | undefined, k: string): string | null {
  const v = o?.[k];
  return typeof v === "string" && v ? v : null;
}
export function num(o: J | null | undefined, k: string): number | null {
  const v = o?.[k];
  return typeof v === "number" && Number.isFinite(v) ? v : null;
}
