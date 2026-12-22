import { NextResponse } from "next/server";
import { entrar } from "@/lib/app-api";
import { MUITAS, ipDentroDoLimite } from "@/lib/limite";

export const dynamic = "force-dynamic";

export async function POST(req: Request) {
  if (!(await ipDentroDoLimite(req.headers, "app-entrar", 20))) return NextResponse.json({ erro: MUITAS }, { status: 429 });
  let entrada: unknown;
  try {
    entrada = await req.json();
  } catch {
    return NextResponse.json({ erro: "dados inválidos" }, { status: 400 });
  }
  const { status, corpo } = await entrar(entrada);
  return NextResponse.json(corpo, { status });
}
