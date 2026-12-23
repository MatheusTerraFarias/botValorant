import type { Metadata } from "next";
import { Suspense } from "react";
import { nomeMembro } from "@/lib/galera";
import { grupo } from "@/lib/perfil/dados";
import { type Aberta, CarregandoGalera, PaginaGalera, TopoGalera, artes, endereco, linkMembro } from "../pecas";
import { Conversa, type Pessoa } from "./conversa";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Chat da galera no HavenHub" };

export default async function Chat({ searchParams }: { searchParams: Promise<{ g?: string | string[] }> }) {
  return (
    <PaginaGalera g={(await searchParams).g}>
      {(aberta) => (
        <>
          <TopoGalera aberta={aberta} em="chat" href={(g) => endereco("/galera/chat", { g })} />
          <div className="troca">
            <Suspense key={aberta.id} fallback={<CarregandoGalera texto="Abrindo a conversa…" />}><Aberto aberta={aberta} /></Suspense>
          </div>
        </>
      )}
    </PaginaGalera>
  );
}

async function Aberto({ aberta: { conta, id: g } }: { aberta: Aberta }) {
  const [membros, a] = await Promise.all([grupo(conta, g), artes()]);
  const pessoas: Record<string, Pessoa> = Object.fromEntries(membros.map((m) => [m.id, { nome: nomeMembro(m), voce: m.id === conta.id, card: a.cards[m.card?.toLowerCase() ?? ""]?.pequeno ?? null, puuid: m.puuid, href: linkMembro(m, g) }]));
  return <Conversa galera={g} pessoas={pessoas} />;
}
