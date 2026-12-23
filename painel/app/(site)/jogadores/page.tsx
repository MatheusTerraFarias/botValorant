import type { Metadata } from "next";
import { Suspense } from "react";
import { exigirConta } from "@/lib/exigir-conta";
import { jogadoresDe, visuaisDe } from "@/lib/perfil/dados";
import { Aviso, AvisoFalha } from "../partes";
import { Rodape } from "../rodape";
import { Topo } from "../topo";
import { Lista } from "./lista";

export const dynamic = "force-dynamic";
export const maxDuration = 60;
export const metadata: Metadata = { title: "Quem jogou com você, no HavenHub" };

export default async function Jogadores() {
  const conta = await exigirConta();
  return (
    <>
      <Topo conta={conta} em="jogadores" />
      <main className="conteudo">
        <h1>Quem jogou com você</h1>
        <Suspense fallback={<div className="carregando" role="status"><p>Juntando quem esteve nas suas partidas…</p>{[0, 1, 2, 3].map((i) => <div key={i} className="esqueleto linha-vazia" />)}</div>}>
          <Conteudo contaId={conta.id} />
        </Suspense>
      </main>
      <Rodape />
    </>
  );
}

async function Conteudo({ contaId }: { contaId: string }) {
  const { jogadores, falha } = await jogadoresDe(contaId);
  if (!jogadores.length && falha) {
    return <Aviso><p>{falha === "login" ? "Seu login da Riot expirou. Entre de novo para ver os jogadores." : "A Riot não respondeu agora. Tente de novo daqui a pouco."}</p></Aviso>;
  }
  const visuais = await visuaisDe(contaId, [...new Set(jogadores.map((j) => j.partida))], true);
  return (
    <>
      <AvisoFalha falha={falha} />
      <Lista jogadores={jogadores} visuais={visuais} />
    </>
  );
}
