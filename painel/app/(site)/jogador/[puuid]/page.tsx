import type { Metadata } from "next";
import Link from "next/link";
import { notFound, redirect } from "next/navigation";
import { Suspense } from "react";
import { agentes, cards, mapas, tiers } from "@/lib/catalogo";
import { exigirConta } from "@/lib/exigir-conta";
import { porAgente, porMapa, resumir, serieRr } from "@/lib/perfil/agregacoes";
import { perfilDe } from "@/lib/perfil/dados";
import { LoginExpirado, UUID } from "@/lib/riot-cliente";
import { LinhaPartida } from "../../linha-partida";
import { Aviso, GraficoRr, Numeros, Tabela } from "../../partes";
import { Rodape } from "../../rodape";
import { Topo } from "../../topo";

export const dynamic = "force-dynamic";
export const maxDuration = 60;
export const metadata: Metadata = { title: "Jogador no HavenHub" };

export default async function Jogador({ params }: { params: Promise<{ puuid: string }> }) {
  const conta = await exigirConta();
  const puuid = (await params).puuid.toLowerCase();
  if (!UUID.test(puuid)) notFound();
  if (puuid === conta.puuid?.toLowerCase()) redirect("/");
  return (
    <>
      <Topo nome={conta.nome} em="jogadores" />
      <main className="conteudo">
        <Link href="/jogadores" className="voltar">Voltar aos jogadores</Link>
        <Suspense fallback={<div className="carregando" role="status"><p>Buscando as partidas na Riot…</p><div className="faixa esqueleto" /></div>}>
          <Conteudo contaId={conta.id} puuid={puuid} />
        </Suspense>
      </main>
      <Rodape />
    </>
  );
}

async function Conteudo({ contaId, puuid }: { contaId: string; puuid: string }) {
  let perfil;
  try {
    perfil = await perfilDe(contaId, puuid);
  } catch (e) {
    return <Aviso><p>{e instanceof LoginExpirado ? "Seu login da Riot expirou. Entre de novo para ver este jogador." : "A Riot não mostrou os dados deste jogador agora. Tente de novo daqui a pouco."}</p></Aviso>;
  }
  const [as, ms, ts, cs] = await Promise.all([agentes(), mapas(), tiers(), cards()]);
  const { nome, elo, partidas: ps } = perfil;
  const arte = cs[ps[0]?.card ?? ""]?.largo;
  const emblema = elo ? ts[elo.tier] : undefined;
  const [nick, tag] = (nome ?? "Jogador").split("#");
  return (
    <div className="surge">
      <section className="faixa">
        {arte && <img src={arte} alt="" className="faixa-arte" />}
        <div className="faixa-dentro">
          {emblema?.imagem && <img src={emblema.imagem} alt="" className="emblema" />}
          <div>
            <h1>{nick}{tag && <span className="fraco"> #{tag}</span>}</h1>
            <p className="elo">{elo ? <>{emblema?.nome ?? "Elo"} <strong>{elo.rr} RR</strong></> : "Sem elo nesta temporada"}</p>
            {elo && elo.maiorTier > elo.tier && <p className="fraco">Maior do ato: {ts[elo.maiorTier]?.nome}</p>}
          </div>
        </div>
      </section>
      {!ps.length ? <Aviso><p>A Riot não tem partidas recentes deste jogador.</p></Aviso> : (
        <>
          <h2>{ps.length === 1 ? "Última partida" : `Últimas ${ps.length} partidas`}</h2>
          <Numeros r={resumir(ps)} />
          <GraficoRr pontos={serieRr(ps)} />
          <ul className="partidas surge">
            {ps.map((p) => <LinhaPartida key={p.id} p={p} de={puuid} mapa={ms[p.mapa ?? ""]} agente={as[p.agente ?? ""]} />)}
          </ul>
          <h2>Agentes</h2>
          <Tabela titulo="Agente" linhas={porAgente(ps)} rotulo={(c) => ({ nome: as[c]?.nome ?? "Agente", imagem: as[c]?.icone })} />
          <h2>Mapas</h2>
          <Tabela titulo="Mapa" linhas={porMapa(ps)} rotulo={(c) => ({ nome: ms[c]?.nome ?? c.split("/").pop()!, imagem: ms[c]?.faixa, larga: true })} />
        </>
      )}
    </div>
  );
}
