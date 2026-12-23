import { type J, lista, num, obj, txt } from "./json";

/** [kc]: preço em Créditos do Reino; null = não se compra. */
export type Premio = { tipo: string; uuid: string; quantidade: number; kc: number | null };
export type Maestria<P = Premio & { tem: boolean }> = { agente: string; premios: P[]; faltaKc: number; maestria: number | null; maestriaAto: number | null };
export type Contrato = { agente: string; premios: Premio[] };

export function parseContratosAgente(contratos: J[]): Record<string, Contrato> {
  const saida: Record<string, Contrato> = {};
  for (const c of contratos) {
    const conteudo = obj(c, "content");
    const id = txt(c, "uuid")?.toLowerCase();
    const agente = txt(conteudo, "relationUuid")?.toLowerCase();
    if (txt(conteudo, "relationType") !== "Agent" || !id || !agente) continue;
    saida[id] = { agente, premios: lista(conteudo, "chapters").flatMap((ch) => lista(ch, "levels")).map((n) => {
      const r = obj(n, "reward");
      return { tipo: txt(r, "type") ?? "", uuid: txt(r, "uuid")?.toLowerCase() ?? "", quantidade: num(r, "amount") ?? 1, kc: n.isPurchasableWithDough === true ? num(n, "doughCost") : null };
    }) };
  }
  return saida;
}

/**
 * Maestria por agente: prêmios liberados (contracts/v1, ou já na [posse]: dá para comprar fora da ordem) e nível novo (bloomline/v0; formato da comunidade).
 * Agente com mais de um contrato fica com o de maior nível.
 */
export function montarMaestria(contratos: Record<string, Contrato>, progresso: J, bloomline: J, posse: Set<string> = new Set()): Maestria[] {
  const niveis = new Map(
    lista(progresso, "Contracts").map((c) => [txt(c, "ContractDefinitionID")?.toLowerCase(), num(c, "ProgressionLevelReached") ?? 0]),
  );
  const flor = new Map(lista(bloomline, "Bonsais").map((b) => [txt(b, "BonsaiID")?.toLowerCase(), obj(b, "Flourish")]));
  const porAgente = new Map<string, Maestria & { nivel: number }>();
  for (const [id, c] of Object.entries(contratos)) {
    const nivel = niveis.get(id) ?? 0;
    const atual = porAgente.get(c.agente);
    if (atual && atual.nivel >= nivel) continue;
    const f = flor.get(c.agente);
    const premios = c.premios.map((p, i) => ({ ...p, tem: i < nivel || posse.has(p.uuid) }));
    porAgente.set(c.agente, {
      agente: c.agente, nivel, premios, faltaKc: premios.reduce((n, p) => n + (p.tem ? 0 : p.kc ?? 0), 0),
      maestria: num(f, "LongLevel"), maestriaAto: num(f, "ShortLevel"),
    });
  }
  const liberados = (m: Maestria) => m.premios.filter((p) => p.tem).length;
  return [...porAgente.values()].map(({ nivel: _, ...m }) => m).sort((a, b) => (b.maestria ?? 0) - (a.maestria ?? 0) || liberados(b) - liberados(a));
}
