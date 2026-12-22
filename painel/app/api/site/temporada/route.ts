import { NextResponse } from "next/server";
import { contaAtual } from "@/lib/exigir-conta";
import { lerPartidas, planoDoAto } from "@/lib/perfil/dados";
import { LoginExpirado, RiotHttp, UUID, ids } from "@/lib/riot-cliente";

export const dynamic = "force-dynamic";
export const maxDuration = 60;

const erro = (msg: string, status: number) => NextResponse.json({ erro: msg }, { status });

function falha(e: unknown) {
  if (e instanceof LoginExpirado) return erro("Seu login da Riot expirou. Entre de novo.", 409);
  if (e instanceof RiotHttp && e.codigo === 429) return erro("A Riot limitou os pedidos. Tente mais tarde.", 429);
  console.error("site/temporada:", e instanceof Error ? e.name : typeof e);
  return erro("Não deu para carregar as partidas do ato.", 502);
}

export async function GET(req: Request) {
  const conta = await contaAtual();
  if (!conta) return erro("entre de novo", 401);
  const ato = new URL(req.url).searchParams.get("ato") ?? "";
  if (!UUID.test(ato)) return erro("dados inválidos", 400);
  try {
    const plano = await planoDoAto(conta.id, ato);
    return plano ? NextResponse.json(plano) : erro("ato desconhecido", 404);
  } catch (e) {
    return falha(e);
  }
}

export async function POST(req: Request) {
  const conta = await contaAtual();
  if (!conta) return erro("entre de novo", 401);
  const corpo = (await req.json().catch(() => null)) as { ids?: unknown } | null;
  const lote = ids(corpo?.ids, 6);
  if (!lote.length) return erro("dados inválidos", 400);
  try {
    return NextResponse.json({ partidas: await lerPartidas(conta.id, lote) });
  } catch (e) {
    return falha(e);
  }
}
