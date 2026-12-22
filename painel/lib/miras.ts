/* Regras de Miras.kt. O código de mira não é documentado pela Riot: a prévia é aproximada e chave desconhecida é ignorada. */

const CORES = ["FFFFFF", "00FF00", "7FFF00", "DFFF00", "FFFF00", "00FFFF", "FF00FF", "FF0000"];

export type LinhasMira = { mostrar: boolean; opacidade: number; comprimento: number; vertical: number; espessura: number; distancia: number };
export type SecaoMira = {
  /** RRGGBBAA */
  cor: string;
  contorno: boolean; espessuraContorno: number; opacidadeContorno: number;
  ponto: boolean; tamanhoPonto: number; opacidadePonto: number;
  internas: LinhasMira; externas: LinhasMira;
};
export type Mira = { principal: SecaoMira; ads: SecaoMira | null };

const NUMERICAS = new Set(["t", "o", "z", "a", "0a", "0l", "0v", "0t", "0o", "0s", "0e", "1a", "1l", "1v", "1t", "1o", "1s", "1e"]);
const NUMERO = /^-?(\d+\.?\d*|\.\d+)$/;
const HEX = /^[0-9a-f]{6}([0-9a-f]{2})?$/i;

/** null se o código estiver malformado (o jogo também recusaria). */
export function lerMira(codigo: string): Mira | null {
  const texto = codigo.trim();
  if (!texto || texto.length > 1000 || /\s/.test(texto)) return null;
  const atomos = texto.split(";");
  if (atomos.length < 3 || atomos[0] !== "0") return null;
  const secoes = new Map<string, Map<string, string>>();
  let atual: Map<string, string> | null = null;
  for (let i = 1; i < atomos.length; ) {
    const a = atomos[i];
    if (a === "P" || a === "A" || a === "S") {
      atual = secoes.get(a) ?? new Map();
      secoes.set(a, atual);
      i++;
      continue;
    }
    if (i + 1 >= atomos.length || !a) return null;
    atual?.set(a, atomos[i + 1]);
    i += 2;
  }
  const p = secoes.get("P"), a = secoes.get("A");
  const principal = p ? secaoDe(p) : null, ads = a ? secaoDe(a) : null;
  return !principal || (a && !ads) ? null : { principal, ads };
}

function secaoDe(m: Map<string, string>): SecaoMira | null {
  for (const [k, v] of m) {
    if (NUMERICAS.has(k) && !NUMERO.test(v)) return null;
    if (k === "u" && !HEX.test(v)) return null;
  }
  const num = (k: string, padrao: number) => (m.has(k) ? Number(m.get(k)) : padrao);
  const bool = (k: string, padrao: boolean) => (m.has(k) ? m.get(k) === "1" : padrao);
  const indice = Number(m.get("c") ?? 0);
  const cor = (indice === 8 ? (m.get("u") ?? "FFFFFF") : (CORES[indice] ?? CORES[0])).toUpperCase();
  const linhas = (p: string, opacidade: number, comprimento: number, distancia: number): LinhasMira => {
    const h = num(`${p}l`, comprimento);
    return {
      mostrar: bool(`${p}b`, true), opacidade: num(`${p}a`, opacidade), comprimento: h,
      vertical: bool(`${p}g`, false) ? num(`${p}v`, h) : h, // g = 1: a altura é separada da largura
      espessura: num(`${p}t`, 2), distancia: num(`${p}o`, distancia),
    };
  };
  return {
    cor: cor.length === 6 ? `${cor}FF` : cor,
    contorno: bool("h", true), espessuraContorno: num("t", 1), opacidadeContorno: num("o", 0.5),
    ponto: bool("d", false), tamanhoPonto: num("z", 2), opacidadePonto: num("a", 1),
    internas: linhas("0", 0.8, 6, 3), externas: linhas("1", 0.35, 2, 10),
  };
}

export const codigoValido = (texto: string): string | null => (lerMira(texto) ? texto.trim() : null);

export type Retangulo = { x: number; y: number; l: number; a: number; opacidade: number };

/** Os retângulos da mira com o centro em (0, 0), de baixo para cima; 1 = um pixel do jogo. */
export function desenho(s: SecaoMira): Retangulo[] {
  const saida: Retangulo[] = [];
  for (const { mostrar, opacidade, comprimento: h, vertical: v, espessura: t, distancia: o } of [s.externas, s.internas]) {
    if (!mostrar || opacidade <= 0 || t <= 0) continue;
    if (h > 0) saida.push({ x: -o - h, y: -t / 2, l: h, a: t, opacidade }, { x: o, y: -t / 2, l: h, a: t, opacidade });
    if (v > 0) saida.push({ x: -t / 2, y: -o - v, l: t, a: v, opacidade }, { x: -t / 2, y: o, l: t, a: v, opacidade });
  }
  const z = s.tamanhoPonto;
  if (s.ponto && z > 0) saida.push({ x: -z / 2, y: -z / 2, l: z, a: z, opacidade: s.opacidadePonto });
  return saida;
}

export type MiraPro = { jogador: string; time: string; regiao: string; codigo: string; fonte: string };
export type MiraNomeada = { nome: string; codigo: string };

const FONTES: Record<string, string> = { d: "Dexerto, set/2024", p: "PCGamesN, jul/2026" };
const linhasDe = (texto: string) => texto.split(/\r?\n/).filter((l) => l.trim() && !l.startsWith("#")).map((l) => l.split("|").map((c) => c.trim()));

const REGIOES = ["Americas", "EMEA", "Pacific", "China", "Outros"];
const lugar = (r: string) => (REGIOES.includes(r) ? REGIOES.indexOf(r) : REGIOES.length);

/** "jogador|time|regiao|codigo|fonte", por região, time (sem time por último) e nome. */
export const lerPros = (texto: string): MiraPro[] =>
  linhasDe(texto)
    .flatMap(([jogador, time, regiao, bruto, fonte]) => {
      const codigo = codigoValido(bruto ?? "");
      return codigo && fonte !== undefined ? [{ jogador, time, regiao: regiao || "Outros", codigo, fonte: FONTES[fonte] ?? "" }] : [];
    })
    .sort((a, b) => lugar(a.regiao) - lugar(b.regiao) || Number(!a.time) - Number(!b.time) || a.time.localeCompare(b.time) || a.jogador.localeCompare(b.jogador));

/** "nome|codigo" */
export const lerPopulares = (texto: string): MiraNomeada[] =>
  linhasDe(texto).flatMap(([nome, bruto]) => {
    const codigo = codigoValido(bruto ?? "");
    return codigo ? [{ nome, codigo }] : [];
  });

/** O que veio do navegador pode ter sido mexido: só passa o que é mira de verdade. */
export const salvasDe = (v: unknown): MiraNomeada[] =>
  Array.isArray(v) ? v.flatMap((m) => (typeof m?.nome === "string" && typeof m?.codigo === "string" && codigoValido(m.codigo) ? [{ nome: m.nome.slice(0, 40), codigo: codigoValido(m.codigo)! }] : [])) : [];
