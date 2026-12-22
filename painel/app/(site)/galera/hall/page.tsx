import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { mesDe, mesesComPartidas, nomeDoMes, premiosDoMes } from "@/lib/galera";
import { partidasDoGrupo } from "@/lib/perfil/dados";
import { Abas } from "../../abas";
import { Aviso } from "../../partes";
import { AbasGalera, CardMembro, CarregandoGalera, Lugar, NomeMembro, PaginaGalera, artes, linkMembro } from "../pecas";

export const dynamic = "force-dynamic";
export const maxDuration = 60;
export const metadata: Metadata = { title: "Hall da fama do HavenHub" };

export default async function Hall({ searchParams }: { searchParams: Promise<{ mes?: string | string[] }> }) {
  const { mes } = await searchParams;
  return (
    <PaginaGalera>
      {(eu) => (
        <>
          <h1>Galera</h1>
          <Abas rotulo="Partes da galera" atual="hall" itens={AbasGalera} />
          <div className="troca">
            <Suspense fallback={<CarregandoGalera texto="Somando as partidas de todo mundo…" />}><Premios eu={eu} pedido={mes} /></Suspense>
          </div>
        </>
      )}
    </PaginaGalera>
  );
}

async function Premios({ eu, pedido }: { eu: string; pedido?: string | string[] }) {
  const [dados, a] = await Promise.all([partidasDoGrupo(eu), artes()]);
  const meses = mesesComPartidas(dados);
  if (!meses.length) return <Aviso><p>Ainda não há partidas guardadas para montar o Hall da fama.</p></Aviso>;
  const mes = meses.find((m) => m === pedido) ?? meses[0];
  const premios = premiosDoMes(dados, mes);
  return (
    <>
      <Abas rotulo="Mês" classe="modos" atual={mes} itens={meses.map((m) => ({ id: m, nome: nomeDoMes(m), href: `/galera/hall?mes=${m}` }))} />
      <div className="troca">
        <p className="fraco">{mes === mesDe(Date.now()) ? "Mês em andamento: os prêmios ainda mudam." : "Os campeões do mês."}</p>
        {!premios.length && <Aviso><p>Nenhum prêmio neste mês.</p></Aviso>}
        <div className="premios surge" key={mes}>
          {premios.map((p) => (
            <section key={p.titulo} className="premio">
              <h2>{p.titulo}</h2>
              <p className="fraco">{p.regra}</p>
              <ol>
                {p.ranking.map(({ membro, valor }, i) => (
                  <li key={membro.id}>
                    <Link href={linkMembro(membro)}>
                      <Lugar n={i + 1} /><CardMembro m={membro} a={a} />
                      <span className="premio-nome"><NomeMembro m={membro} eu={eu} /></span>
                      <strong className={i === 0 ? "bom" : ""}>{valor}</strong>
                    </Link>
                  </li>
                ))}
              </ol>
            </section>
          ))}
        </div>
        <p className="fraco nota">Conta as partidas que o bot guardou de cada um, até 120 dias atrás.</p>
      </div>
    </>
  );
}
