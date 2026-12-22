import { NextResponse } from "next/server";

export const dynamic = "force-dynamic";

/** Link curto para o APK publicado (o mesmo que o app usa para se atualizar). */
export function GET() {
  const base = process.env.SUPABASE_URL?.replace(/\/+$/, "");
  if (!base) return new NextResponse("Download indisponível.", { status: 503 });
  return NextResponse.redirect(`${base}/storage/v1/object/public/app/vitrine.apk?download=HavenHub.apk`, 302);
}
