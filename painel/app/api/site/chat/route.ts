import { NextResponse } from "next/server";
import { chat } from "@/lib/chat";
import { artesDoChat, cartaoPronto, opcoesDoChat } from "@/lib/chat-site";
import { contaAtual } from "@/lib/exigir-conta";
import { LoginExpirado, ehVisita } from "@/lib/riot-cliente";

export const dynamic = "force-dynamic";
export const maxDuration = 60;

const erro = (msg: string, status: number) => NextResponse.json({ erro: msg }, { status });

/** O mesmo chat do app, para quem entrou no site. Na leitura, os cartões já saem com nomes e imagens. */
export async function POST(req: Request) {
  const conta = await contaAtual();
  if (!conta) return erro("entre de novo", 401);
  if (ehVisita(conta.id)) return erro("você não está nesta galera", 403);
  const p = (await req.json().catch(() => null)) as { acao?: unknown; tipo?: unknown } | null;
  try {
    if (p?.acao === "opcoes") {
      const opcoes = await opcoesDoChat(conta.id, p.tipo);
      return opcoes ? NextResponse.json({ opcoes }) : erro("dados inválidos", 400);
    }
    const { status, corpo } = await chat(conta.id, p);
    if (p?.acao !== "ler" || status !== 200) return NextResponse.json(corpo, { status });
    const lido = corpo as { mensagens: { tipo: string; cartao: unknown }[] };
    const artes = lido.mensagens.some((m) => m.cartao) ? await artesDoChat() : null;
    return NextResponse.json({ ...lido, mensagens: lido.mensagens.map((m) => ({ ...m, cartao: artes && cartaoPronto(m.tipo, m.cartao, artes) })) });
  } catch (e) {
    if (e instanceof LoginExpirado) return erro("Seu login da Riot expirou. Entre de novo para ver a maestria.", 409);
    console.error("site/chat:", e instanceof Error ? e.name : typeof e);
    return erro("Não deu certo agora. Tente de novo.", 502);
  }
}
