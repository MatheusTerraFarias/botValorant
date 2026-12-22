"use server";

import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { COOKIE_RIOT, COOKIE_SITE, contaDaSessao, encerrar, encerrarTodas } from "@/lib/sessao-site";

export async function sairDoSite(formData: FormData) {
  const jarra = await cookies();
  const segredo = jarra.get(COOKIE_SITE)?.value;
  const conta = formData.get("todos") ? await contaDaSessao(segredo) : null;
  if (conta) await encerrarTodas(conta.id);
  else if (segredo) await encerrar(segredo);
  jarra.delete(COOKIE_SITE);
  jarra.delete(COOKIE_RIOT);
  redirect("/entrar");
}
