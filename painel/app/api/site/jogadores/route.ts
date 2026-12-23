import { NextResponse } from "next/server";
import { contaAtual } from "@/lib/exigir-conta";
import { visuaisDe } from "@/lib/perfil/dados";
import { LoginExpirado, RiotHttp, ids } from "@/lib/riot-cliente";

export const dynamic = "force-dynamic";
export const maxDuration = 60;

const erro = (msg: string, status: number) => NextResponse.json({ erro: msg }, { status });

/** Banner e elo de quem jogou em até 3 partidas; a lista de Jogadores pede aos poucos, só do que está na tela. */
export async function POST(req: Request) {
  const conta = await contaAtual();
  if (!conta) return erro("entre de novo", 401);
  const corpo = (await req.json().catch(() => null)) as { ids?: unknown } | null;
  const lote = ids(corpo?.ids, 3);
  if (!lote.length) return erro("dados inválidos", 400);
  try {
    return NextResponse.json(await visuaisDe(conta.id, lote));
  } catch (e) {
    if (e instanceof LoginExpirado) return erro("Seu login da Riot expirou. Entre de novo.", 409);
    if (e instanceof RiotHttp && e.codigo === 429) return erro("A Riot limitou os pedidos. Tente mais tarde.", 429);
    console.error("site/jogadores:", e instanceof Error ? e.name : typeof e);
    return erro("Não deu para carregar os banners.", 502);
  }
}
