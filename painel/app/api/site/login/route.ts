import { NextResponse } from "next/server";
import { cookies } from "next/headers";
import QRCode from "qrcode";
import { MUITAS, ipDentroDoLimite } from "@/lib/limite";
import { COOKIE_SITE, VALIDADE_PEDIDO_MS, VALIDADE_SESSAO_MS, contaDaSessao, criarPedido } from "@/lib/sessao-site";

export const dynamic = "force-dynamic";

/** Cria o pedido de entrada: o segredo vai no cookie, o código vai no QR. */
export async function POST(req: Request) {
  const origem = new URL(req.url).origin;
  // Só a própria página pede: outro site não pode trocar a sessão de ninguém.
  if (req.headers.get("sec-fetch-site") !== "same-origin") return NextResponse.json({ erro: "origem inválida" }, { status: 403 });
  if (!(await ipDentroDoLimite(req.headers, "site-codigo", 40))) return NextResponse.json({ erro: MUITAS }, { status: 429 });
  try {
    const { segredo, codigo } = await criarPedido();
    (await cookies()).set(COOKIE_SITE, segredo, {
      httpOnly: true, secure: process.env.NODE_ENV === "production", sameSite: "lax", path: "/", maxAge: VALIDADE_SESSAO_MS / 1000,
    });
    const { size, data } = QRCode.create(`${origem}/entrar#${codigo}`, { errorCorrectionLevel: "M" }).modules;
    let desenho = "";
    for (let i = 0; i < data.length; i++) if (data[i]) desenho += `M${i % size} ${Math.floor(i / size)}h1v1h-1z`;
    return NextResponse.json({ codigo, qr: { size, desenho }, validadeMs: VALIDADE_PEDIDO_MS });
  } catch (e) {
    console.error("site/login: falha ao criar pedido", e instanceof Error ? e.name : typeof e);
    return NextResponse.json({ erro: "tente de novo" }, { status: 500 });
  }
}

/** A página pergunta se o app já aprovou. */
export async function GET() {
  try {
    const conta = await contaDaSessao((await cookies()).get(COOKIE_SITE)?.value);
    return NextResponse.json({ entrou: conta !== null });
  } catch {
    return NextResponse.json({ entrou: false }, { status: 503 });
  }
}
