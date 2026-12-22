import { NextResponse } from "next/server";
import { cookies } from "next/headers";
import { idPorPuuid } from "@/lib/contas";
import { MUITAS, ipDentroDoLimite } from "@/lib/limite";
import { tokenDoLink } from "@/lib/riot";
import { abrirVisita } from "@/lib/riot-cliente";
import { COOKIE_RIOT, COOKIE_SITE, VALIDADE_SESSAO_MS, VALIDADE_VISITA_MS, criarSessao } from "@/lib/sessao-site";

export const dynamic = "force-dynamic";

const erro = (msg: string, status: number) => NextResponse.json({ erro: msg }, { status });

/** Entrar sem o app: a pessoa cola o endereço final do login da Riot. */
export async function POST(req: Request) {
  // Só a própria página: outro site não pode entrar com a conta dele no navegador de ninguém.
  if (req.headers.get("sec-fetch-site") !== "same-origin") return erro("origem inválida", 403);
  if (!(await ipDentroDoLimite(req.headers, "site-riot", 10))) return erro(MUITAS, 429);
  const corpo = (await req.json().catch(() => null)) as { link?: unknown } | null;
  const token = tokenDoLink(corpo?.link);
  if (!token) return erro("Esse não é o endereço certo. Copie o endereço inteiro da página que abre depois do login.", 400);
  try {
    const visita = await abrirVisita(token);
    if (!visita) return erro("A Riot não aceitou esse endereço. Ele vale por 1 hora: faça o login de novo e copie o novo.", 401);
    const conta = await idPorPuuid(visita.puuid);
    const jarra = await cookies();
    const base = { httpOnly: true, secure: process.env.NODE_ENV === "production", sameSite: "lax", path: "/" } as const;
    if (conta) {
      jarra.set(COOKIE_SITE, await criarSessao(conta), { ...base, maxAge: VALIDADE_SESSAO_MS / 1000 });
      jarra.delete(COOKIE_RIOT);
    } else {
      jarra.set(COOKIE_RIOT, token, { ...base, maxAge: VALIDADE_VISITA_MS / 1000 });
      jarra.delete(COOKIE_SITE);
    }
    return NextResponse.json({ ok: true });
  } catch (e) {
    console.error("site/riot:", e instanceof Error ? e.name : typeof e);
    return erro("Não deu para falar com a Riot agora. Tente de novo.", 502);
  }
}
