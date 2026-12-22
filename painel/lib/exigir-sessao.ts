import "server-only";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { NOME_COOKIE, configuracaoOk, tokenValido } from "./sessao";

export async function temSessao(): Promise<boolean> {
  const segredo = process.env.PAINEL_SEGREDO;
  if (!configuracaoOk(process.env.PAINEL_SENHA, segredo)) return false;
  const jar = await cookies();
  return tokenValido(jar.get(NOME_COOKIE)?.value, segredo as string);
}

export async function exigirSessao(): Promise<void> {
  if (!(await temSessao())) redirect("/admin/login");
}
