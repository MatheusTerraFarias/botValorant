import { type J, lista, num, obj, txt } from "./json";

export type Maestria = { agente: string; nivel: number; total: number; maestria: number | null; maestriaAto: number | null };
export type Contrato = { agente: string; total: number };

export function parseContratosAgente(contratos: J[]): Record<string, Contrato> {
  const saida: Record<string, Contrato> = {};
  for (const c of contratos) {
    const conteudo = obj(c, "content");
    const id = txt(c, "uuid")?.toLowerCase();
    const agente = txt(conteudo, "relationUuid")?.toLowerCase();
    if (txt(conteudo, "relationType") !== "Agent" || !id || !agente) continue;
    saida[id] = { agente, total: lista(conteudo, "chapters").reduce((n, ch) => n + lista(ch, "levels").length, 0) };
  }
  return saida;
}

/**
 * Maestria por agente: itens liberados (contracts/v1) e nível novo (bloomline/v0; formato da comunidade).
 * Agente com mais de um contrato fica com o de maior nível.
 */
export function montarMaestria(contratos: Record<string, Contrato>, progresso: J, bloomline: J): Maestria[] {
  const niveis = new Map(
    lista(progresso, "Contracts").map((c) => [txt(c, "ContractDefinitionID")?.toLowerCase(), num(c, "ProgressionLevelReached") ?? 0]),
  );
  const flor = new Map(lista(bloomline, "Bonsais").map((b) => [txt(b, "BonsaiID")?.toLowerCase(), obj(b, "Flourish")]));
  const porAgente = new Map<string, Maestria>();
  for (const [id, c] of Object.entries(contratos)) {
    const nivel = Math.min(Math.max(niveis.get(id) ?? 0, 0), c.total);
    const atual = porAgente.get(c.agente);
    if (atual && atual.nivel >= nivel) continue;
    const f = flor.get(c.agente);
    porAgente.set(c.agente, {
      agente: c.agente, nivel, total: c.total,
      maestria: num(f, "LongLevel"), maestriaAto: num(f, "ShortLevel"),
    });
  }
  return [...porAgente.values()].sort((a, b) => (b.maestria ?? 0) - (a.maestria ?? 0) || b.nivel - a.nivel);
}
