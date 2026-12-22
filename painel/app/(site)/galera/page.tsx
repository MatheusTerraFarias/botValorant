import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { atoAtual, atos } from "@/lib/catalogo";
import { ORDENS, type Ordem, destaques, nomeMembro, noPeriodo, ordenarMembros } from "@/lib/galera";
import type { Membro } from "@/lib/grupo";
import { grupo, partidasDoGrupo } from "@/lib/perfil/dados";
import { Abas } from "../abas";
import { Contado } from "../contado";
import { Aviso, comSinal, n1, porcento, tomRr } from "../partes";
import { AbasGalera, type Artes, CardMembro, CarregandoGalera, EloMembro, Lugar, NomeMembro, PaginaGalera, artes, linkMembro } from "./pecas";

export const dynamic = "force-dynamic";
export const maxDuration = 60;
export const metadata: Metadata = { title: "Galera do HavenHub" };

type Busca = { periodo?: string | string[]; ordem?: string | string[] };
const endereco = (ato: boolean, ordem: Ordem) => {
  const q = new URLSearchParams({ ...(ato && { periodo: "ato" }), ...(ordem !== "elo" && { ordem }) }).toString();
  return q ? `/galera?${q}` : "/galera";
};

export default async function Galera({ searchParams }: { searchParams: Promise<Busca> }) {
  const busca = await searchParams;
  const ato = busca.periodo === "ato";
  const ordem = ORDENS.find((o) => o === busca.ordem) ?? "elo";
  const idAto = await atoAtual();
  const nomeAto = idAto && (await atos())[idAto]?.nome;
  const rotulos: Record<Ordem, string> = { elo: "Elo", rr: ato ? "RR do ato" : "RR da semana", kd: "K/D", partidas: "Partidas" };
  return (
    <PaginaGalera>
      {(eu) => (
        <>
          <h1>Galera</h1>
          <Abas rotulo="Partes da galera" atual="ranking" itens={AbasGalera} />
          <div className="troca">
            <div className="filtros">
              {nomeAto && <Abas rotulo="Período" classe="modos" atual={ato ? "ato" : "semana"} itens={[{ id: "semana", nome: "Esta semana", href: endereco(false, ordem) }, { id: "ato", nome: nomeAto, href: endereco(true, ordem) }]} />}
              <Abas rotulo="Ordenar por" classe="modos" atual={ordem} itens={ORDENS.map((o) => ({ id: o, nome: rotulos[o], href: endereco(ato, o) }))} />
            </div>
            <Suspense key={String(ato)} fallback={<CarregandoGalera texto={ato ? "Somando as partidas do ato…" : "Buscando a galera…"} />}>
              <Ranking eu={eu} ato={ato} ordem={ordem} />
            </Suspense>
          </div>
        </>
      )}
    </PaginaGalera>
  );
}

async function Ranking({ eu, ato, ordem }: { eu: string; ato: boolean; ordem: Ordem }) {
  const [membros, a] = await Promise.all([grupo(), artes()]);
  if (!membros.length) return <Aviso><p>Ninguém no ranking ainda.</p></Aviso>;
  let ms = membros;
  if (ato) {
    const desde = (await atos())[(await atoAtual()) ?? ""]?.inicio ?? 0;
    ms = (await partidasDoGrupo(eu)).map(({ membro, partidas }) => noPeriodo(membro, partidas, desde));
  }
  const lista = ordenarMembros(ms, ordem), d = destaques(ms), noTempo = ato ? "no ato" : "na semana";
  const frases = [
    d.subiu && ["Mais subiu", d.subiu, `+${d.subiu.rrSemana} RR ${noTempo}`],
    d.jogou && ["Mais jogou", d.jogou, `${d.jogou.partidasSemana} ${d.jogou.partidasSemana === 1 ? "partida" : "partidas"} ${noTempo}`],
    d.kd && ["Melhor K/D", d.kd, `${n1(d.kd.kd, 2)} ${ato ? "no ato" : "em 30 dias"}`],
  ].filter((x) => x !== null) as [string, Membro, string][];
  return (
    <div className="surge">
      {lista.length >= 3 && (
        <ol className="podio">
          {lista.slice(0, 3).map((m, i) => <Degrau key={m.id} m={m} n={i + 1} a={a} eu={eu} ordem={ordem} noTempo={noTempo} />)}
        </ol>
      )}
      {frases.length > 0 && (
        <dl className="destaques">
          {frases.map(([titulo, m, valor]) => <div key={titulo}><dt>{titulo}</dt><dd><strong>{nomeMembro(m)}</strong><span className="bom">{valor}</span></dd></div>)}
        </dl>
      )}
      <h2>Ranking</h2>
      <div className="ranking-titulos" aria-hidden="true"><span /><span /><span>Jogador</span><span>{ato ? "RR do ato" : "RR da semana"}</span><span>K/D</span><span>HS</span><span>Vitórias</span><span>Partidas</span></div>
      <ol className="ranking surge">
        {lista.map((m, i) => (
          <li key={m.id}>
            <Link href={linkMembro(m)} className={m.id === eu ? "voce" : undefined} data-ordem={ordem}>
              <span className="ranking-lugar">{i + 1}</span>
              <CardMembro m={m} a={a} />
              <span className="ranking-quem">
                <strong><NomeMembro m={m} eu={eu} /></strong>
                <EloMembro m={m} a={a} />
                {m.loginExpirou && <span className="selo quieto">login expirou</span>}
              </span>
              <span data-campo="rr" className={tomRr(m.rrSemana)}><i>RR</i>{comSinal(m.rrSemana)}</span>
              <span data-campo="kd"><i>K/D</i>{n1(m.kd, 2)}</span>
              <span><i>HS</i>{porcento(m.hs)}</span>
              <span><i>Vitórias</i>{porcento(m.vitorias)}</span>
              <span data-campo="partidas"><i>Partidas</i>{m.partidasSemana}</span>
            </Link>
          </li>
        ))}
      </ol>
      <p className="fraco nota">{ato ? "Tudo contado desde o começo do ato, com até 120 dias de partidas guardadas." : "RR e partidas são da semana; K/D, HS e vitórias são dos últimos 30 dias."}</p>
    </div>
  );
}

function Degrau({ m, n, a, eu, ordem, noTempo }: { m: Membro; n: number; a: Artes; eu: string; ordem: Ordem; noTempo: string }) {
  const arte = a.cards[m.card?.toLowerCase() ?? ""]?.alto;
  const valor = ordem === "kd" ? `K/D ${n1(m.kd, 2)}` : ordem === "partidas" ? `${m.partidasSemana} ${m.partidasSemana === 1 ? "partida" : "partidas"}` : `${comSinal(m.rrSemana)} RR ${noTempo}`;
  return (
    <li className={`degrau degrau-${n}`}>
      <Link href={linkMembro(m)}>
        {arte && <img src={arte} alt="" className="degrau-arte" />}
        <span className="degrau-dentro">
          <Lugar n={n} />
          <strong className="degrau-nome"><NomeMembro m={m} eu={eu} /></strong>
          <EloMembro m={m} a={a} />
          <span className={ordem === "elo" || ordem === "rr" ? tomRr(m.rrSemana) : ""}><Contado texto={valor} /></span>
        </span>
      </Link>
    </li>
  );
}
