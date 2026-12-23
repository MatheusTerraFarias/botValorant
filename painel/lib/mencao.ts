/** Onde está o "@" do nome sendo escrito logo antes do cursor; -1 = nenhum. */
function arroba(texto: string, cursor: number) {
  const i = texto.slice(0, cursor).lastIndexOf("@");
  return i > 0 && /[\p{L}\p{N}]$/u.test(texto.slice(0, i)) ? -1 : i;
}

/** Quem pode ser marcado com o que já foi escrito depois do "@". */
export function sugestoes(texto: string, cursor: number, nomes: string[]): string[] {
  const i = arroba(texto, cursor), parte = texto.slice(i + 1, cursor).toLowerCase();
  return i < 0 ? [] : nomes.filter((n) => n.toLowerCase().startsWith(parte));
}

/** Troca o pedaço escrito pelo nome inteiro; devolve o texto e a posição nova do cursor. */
export function marcar(texto: string, cursor: number, nome: string): [string, number] {
  const antes = `${texto.slice(0, arroba(texto, cursor))}@${nome} `;
  return [antes + texto.slice(cursor).replace(/^ /, ""), antes.length];
}

/** O texto em pedaços: os de posição ímpar são os "@Nome" de quem é da galera. */
export function pedacos(texto: string, nomes: string[]): string[] {
  if (!nomes.length) return [texto];
  const opcoes = [...nomes].sort((a, b) => b.length - a.length).map((n) => n.replace(/[.*+?^${}()|[\]\\/]/g, "\\$&"));
  return texto.split(new RegExp(`(@(?:${opcoes.join("|")})(?![\\p{L}\\p{N}_]))`, "iu"));
}
