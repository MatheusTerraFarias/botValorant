import { NextResponse } from "next/server";
import { decidirContaNova } from "@/lib/app-api";

export const dynamic = "force-dynamic";

export async function POST(req: Request) {
  let entrada: unknown;
  try {
    entrada = await req.json();
  } catch {
    return NextResponse.json({ erro: "dados inválidos" }, { status: 400 });
  }
  const { status, corpo } = await decidirContaNova(entrada);
  return NextResponse.json(corpo, { status });
}
