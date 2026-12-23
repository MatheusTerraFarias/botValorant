import "server-only";
import { gerarCodigo } from "./convites";
import { ultimoElo } from "./grupo";
import { chamar } from "./supabase";

/** Galeras que as pessoas criam. A principal (a do WhatsApp) não está aqui: é `contas.ativo`. */
export type Galera = { id: string; nome: string; minha: boolean; codigo?: string };
export type Recusa = { recusa: string };

const RECUSAS: Record<string, string> = {
  limite_criar: "Você já criou 2 galeras, o máximo por pessoa.",
  limite_participar: "Você já está em 5 galeras, o máximo por pessoa.",
  cheia: "Essa galera já está cheia (10 pessoas).",
  nao_existe: "Esse convite não vale mais. Peça outro a quem te chamou.",
};
export const CONVITE_INVALIDO = RECUSAS.nao_existe;

const e = encodeURIComponent;
const doDono = (galera: string, conta: string) => `?id=eq.${e(galera)}&dona=eq.${e(conta)}&select=id`;
const achou = async (r: Response) => ((await r.json()) as unknown[]).length > 0;

/** O nome limpo (3 a 24 letras) ou null; caracteres invisíveis e de direção de texto não passam. */
export function nomeDeGalera(v: unknown): string | null {
  if (typeof v !== "string" || /\p{C}/u.test(v)) return null;
  const nome = v.trim().replace(/\s+/g, " ");
  const letras = [...nome].length;
  return letras >= 3 && letras <= 24 ? nome : null;
}

/** As galeras em que a conta está; o código vai só para quem criou. */
export async function galerasDaConta(conta: string): Promise<Galera[]> {
  const res = await chamar("galera_membros", `?conta_id=eq.${e(conta)}&select=galeras(id,nome,dona,codigo)&order=entrou_em.asc`);
  const linhas = (await res.json()) as { galeras: { id: string; nome: string; dona: string; codigo: string } }[];
  return linhas.map(({ galeras: g }) => ({ id: g.id, nome: g.nome, minha: g.dona === conta, ...(g.dona === conta && { codigo: g.codigo }) }));
}

/** Ids de quem está na galera; null se quem pede não está nela. */
export async function daGalera(galera: string, quemPede: string): Promise<string[] | null> {
  const res = await chamar("galera_membros", `?galera_id=eq.${e(galera)}&select=conta_id`);
  const ids = ((await res.json()) as { conta_id: string }[]).map((l) => l.conta_id);
  return ids.includes(quemPede) ? ids : null;
}

async function pelaFuncao(funcao: string, body: unknown): Promise<{ id: string } | Recusa> {
  const r = (await (await chamar(`rpc/${funcao}`, "", { method: "POST", body })).json()) as string;
  return RECUSAS[r] ? { recusa: RECUSAS[r] } : { id: r };
}

export async function criarGalera(conta: string, nome: string): Promise<Galera | Recusa> {
  const codigo = gerarCodigo();
  const r = await pelaFuncao("criar_galera", { p_conta: conta, p_nome: nome, p_codigo: codigo });
  return "recusa" in r ? r : { id: r.id, nome, minha: true, codigo };
}

export const entrarNaGalera = (conta: string, codigo: string) => pelaFuncao("entrar_galera", { p_conta: conta, p_codigo: codigo });

/** O que se vê antes de aceitar; null se o código não vale. Nunca diz quem são os membros. */
export async function conviteDe(codigo: string, quemPede: string): Promise<{ nome: string; dono: string; pessoas: number; jaEsta: boolean } | null> {
  const res = await chamar("galeras", `?codigo=eq.${e(codigo)}&select=nome,dona,contas!galeras_dona_fkey(nome),galera_membros(conta_id)`);
  const g = ((await res.json()) as { nome: string; dona: string; contas: { nome: string }; galera_membros: { conta_id: string }[] }[])[0];
  if (!g) return null;
  const nick = (await ultimoElo(g.dona))?.nick;
  return { nome: g.nome, dono: nick ?? g.contas.nome, pessoas: g.galera_membros.length, jaEsta: g.galera_membros.some((m) => m.conta_id === quemPede) };
}

/** Só o nome da galera, para a página aberta do convite; null se o código não vale. */
export async function nomeDoConvite(codigo: string): Promise<string | null> {
  const res = await chamar("galeras", `?codigo=eq.${e(codigo)}&select=nome`);
  return ((await res.json()) as { nome: string }[])[0]?.nome ?? null;
}

/** Troca o código (o antigo para de valer) e devolve o novo; null se a conta não é dona da galera. */
export async function trocarCodigo(galera: string, conta: string): Promise<string | null> {
  const codigo = gerarCodigo();
  const res = await chamar("galeras", doDono(galera, conta), { method: "PATCH", body: { codigo }, representation: true });
  return (await achou(res)) ? codigo : null;
}

const tirar = (galera: string, conta: string) =>
  chamar("galera_membros", `?galera_id=eq.${e(galera)}&conta_id=eq.${e(conta)}`, { method: "DELETE", minimal: true });

/** Tira [alvo] e troca o código antes, para a pessoa não voltar com o convite antigo. Devolve o código novo; null se não é a dona. */
export async function removerDaGalera(galera: string, dona: string, alvo: string): Promise<string | null> {
  const codigo = await trocarCodigo(galera, dona);
  if (codigo) await tirar(galera, alvo);
  return codigo;
}

/** false para quem criou: a galera ficaria sem dono (ela pode apagar). */
export async function sairDaGalera(galera: string, conta: string): Promise<boolean> {
  if (await achou(await chamar("galeras", doDono(galera, conta)))) return false;
  await tirar(galera, conta);
  return true;
}

/** Passa a galera para outro membro. null = passou; "nao_e_dona" = sem permissão; senão, o texto da recusa. */
export async function passarGalera(galera: string, dona: string, nova: string): Promise<string | null> {
  const r = (await (await chamar("rpc/passar_galera", "", { method: "POST", body: { p_galera: galera, p_dona: dona, p_nova: nova } })).json()) as string;
  if (r === "ok") return null;
  return r === "limite_passar" ? "Essa pessoa já tem 2 galeras, o máximo por pessoa." : r === "nao_membro" ? "Essa pessoa não está mais na galera." : r;
}

export async function apagarGalera(galera: string, conta: string): Promise<boolean> {
  return achou(await chamar("galeras", doDono(galera, conta), { method: "DELETE", representation: true }));
}
