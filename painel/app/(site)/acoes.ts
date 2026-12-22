"use server";

import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { COOKIE_RIOT, COOKIE_SITE, encerrar } from "@/lib/sessao-site";

export async function sairDoSite() {
  const jarra = await cookies();
  const segredo = jarra.get(COOKIE_SITE)?.value;
  if (segredo) await encerrar(segredo);
  jarra.delete(COOKIE_SITE);
  jarra.delete(COOKIE_RIOT);
  redirect("/entrar");
}
