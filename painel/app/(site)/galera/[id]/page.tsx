import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { agentes, armamento, mapas, raridades } from "@/lib/catalogo";
import { comparar, noPeriodo, nomeMembro, temElo } from "@/lib/galera";
import { type Membro, inicioSemana } from "@/lib/grupo";
import { desdeDias, noModo, porAgente, porMapa, resumir, serieRr } from "@/lib/perfil/agregacoes";
import { grupo, partidasDoMembroDe } from "@/lib/perfil/dados";
import { UUID } from "@/lib/riot-cliente";
import { Abas } from "../../abas";
import { CartaoItem, CartaoSkin } from "../../itens";
import { LinhaPartida } from "../../linha-partida";
import { Aviso, GraficoRr, Numeros, Tabela, n1, porcento } from "../../partes";
import { Voltar } from "../../voltar";
import { type Artes, CardMembro, CarregandoGalera, EloMembro, EscolherModo, PaginaGalera, artes, lerModo } from "../pecas";

export const dynamic = "force-dynamic";
export const maxDuration = 60;
export const metadata: Metadata = { title: "Galera do HavenHub" };

const ABAS = [["resumo", "Resumo"], ["partidas", "Partidas"], ["loja", "Loja de hoje"], ["comparar", "Comparar comigo"]] as const;
type Aba = (typeof ABAS)[number][0];
const DIAS = 30, POR_PAGINA = 40;

export default async function PaginaMembro({ params, searchParams }: { params: Promise<{ id: string }>; searchParams: Promise<{ aba?: string | string[]; modo?: string | string[] }> }) {
  const id = (await params).id.toLowerCase();
  if (!UUID.test(id)) notFound();
  const busca = await searchParams, pedida = busca.aba, modo = lerModo(busca.modo);
  const endereco = (aba: Aba, modo: string | null) => {
    const q = new URLSearchParams({ ...(aba !== "resumo" && { aba }), ...(modo && { modo }) }).toString();
    return `/galera/${id}${q && `?${q}`}`;
  };
  return (
    <PaginaGalera>
      {(eu) => {
        const abas = ABAS.filter(([a]) => a !== "comparar" || id !== eu);
        const aba = abas.find(([a]) => a === pedida)?.[0] ?? "resumo";
        return (
          <>
            <Voltar href={modo ? `/galera?modo=${modo}` : "/galera"} />
            <Suspense fallback={<div className="faixa esqueleto" aria-label="Carregando" />}><Cabecalho id={id} /></Suspense>
            <Abas rotulo="Partes do perfil" atual={aba} itens={abas.map(([a, nome]) => ({ id: a, nome, href: endereco(a, modo) }))} />
            <div className="troca">
              {aba !== "loja" && <EscolherModo modo={modo} href={(m) => endereco(aba, m)} />}
              <Suspense key={`${aba}:${modo}`} fallback={<CarregandoGalera texto="Buscando os dados…" />}><Conteudo id={id} eu={eu} aba={aba} modo={modo} /></Suspense>
            </div>
          </>
        );
      }}
    </PaginaGalera>
  );
}

async function Cabecalho({ id }: { id: string }) {
  const [ms, a] = await Promise.all([grupo(), artes()]);
  const i = ms.findIndex((m) => m.id === id);
  if (i < 0) notFound();
  const m = ms[i], arte = a.cards[m.card?.toLowerCase() ?? ""]?.largo, tem = temElo(m.tier), emblema = a.tiers[tem ? m.tier! : 0];
  return (
    <section className="faixa surge-uma">
      {arte && <img src={arte} alt="" className="faixa-arte" />}
      <div className="faixa-dentro">
        {emblema?.imagem && <img src={emblema.imagem} alt="" className="emblema" />}
        <div>
          <h1>{nomeMembro(m)}</h1>
          <p className="elo">{tem ? <>{emblema?.nome ?? "Elo"} <strong>{m.rr ?? 0} RR</strong></> : "Sem elo nesta temporada"}</p>
          <p className="fraco">{i + 1}º na galera{m.loginExpirou && ", login expirou: os dados podem estar velhos"}</p>
        </div>
      </div>
    </section>
  );
}

async function Conteudo({ id, eu, aba, modo }: { id: string; eu: string; aba: Aba; modo: string | null }) {
  const ms = await grupo(), m = ms.find((x) => x.id === id), voce = ms.find((x) => x.id === eu);
  if (!m) return null; // o cabeçalho já respondeu "não encontrado"
  if (aba === "loja") return <LojaDeHoje m={m} />;
  if (aba === "comparar") {
    if (!voce) return <Aviso><p>Sua conta ainda não aparece na galera, então não dá para comparar.</p></Aviso>;
    const doModo = async (x: Membro) => (modo ? noPeriodo(x, await partidasDoMembroDe(x.id, eu, DIAS), inicioSemana().getTime(), modo, desdeDias(DIAS)) : x);
    const [a, um, dois] = await Promise.all([artes(), doModo(voce), doModo(m)]);
    return <Comparacao eu={um} outro={dois} a={a} />;
  }
  const [todas, as, maps] = await Promise.all([partidasDoMembroDe(id, eu, DIAS), agentes(), mapas()]);
  const ps = todas.filter((p) => noModo(p.fila, modo));
  if (!ps.length) return <Aviso><p>Sem partidas {modo ? "desse modo " : ""}guardadas nos últimos {DIAS} dias.</p></Aviso>;
  const linha = (p: (typeof ps)[number]) => <LinhaPartida key={p.id} p={p} de={id === eu ? undefined : (m.puuid?.toLowerCase() ?? undefined)} mapa={maps[p.mapa ?? ""]} agente={as[p.agente ?? ""]} />;
  if (aba === "partidas") {
    return (
      <div className="surge">
        <h2>{ps.length > POR_PAGINA ? `Últimas ${POR_PAGINA} de ${ps.length} partidas` : "Partidas"} em {DIAS} dias</h2>
        <ul className="partidas surge">{ps.slice(0, POR_PAGINA).map(linha)}</ul>
      </div>
    );
  }
  const forma = ps.slice(0, 15);
  return (
    <div className="surge">
      <h2>Últimos {DIAS} dias</h2>
      <Numeros r={resumir(ps)} />
      <h2>{forma.length === 1 ? "Última partida" : `Últimas ${forma.length} partidas`}</h2>
      <ol className="forma" aria-label="Da mais nova à mais antiga">
        {forma.map((p) => <li key={p.id} className={p.venceu === null ? "" : p.venceu ? "ganha" : "perdeu"}><span aria-hidden="true">{p.venceu === null ? "–" : p.venceu ? "V" : "D"}</span><span className="so-leitor">{p.venceu === null ? "Sem resultado" : p.venceu ? "Vitória" : "Derrota"}</span></li>)}
      </ol>
      <GraficoRr pontos={serieRr(ps)} />
      <ul className="partidas surge">{ps.slice(0, 3).map(linha)}</ul>
      <h2>Agentes mais jogados</h2>
      <Tabela titulo="Agente" linhas={porAgente(ps).slice(0, 5)} rotulo={(c) => ({ nome: as[c]?.nome ?? "Agente", imagem: as[c]?.icone })} />
      <h2>Mapas mais jogados</h2>
      <Tabela titulo="Mapa" linhas={porMapa(ps).slice(0, 5)} rotulo={(c) => ({ nome: maps[c]?.nome ?? c.split("/").pop()!, imagem: maps[c]?.faixa, larga: true })} />
    </div>
  );
}

async function LojaDeHoje({ m }: { m: Membro }) {
  if (!m.lojaHoje.length) return <Aviso><p>A loja dessa pessoa não foi lida na última virada. O bot lê as lojas todo dia às 21h.</p></Aviso>;
  const [{ skins }, rs] = await Promise.all([armamento(), raridades()]);
  return (
    <ul className="itens surge itens-soltos">
      {m.lojaHoje.map((bruto) => {
        const id = bruto.toLowerCase();
        return skins[id] ? <CartaoSkin key={id} skin={skins[id]} raridades={rs} /> : <CartaoItem key={id} href={`/skin/${id}`} nome="Skin nova" />;
      })}
    </ul>
  );
}

async function Comparacao({ eu, outro, a }: { eu: Membro; outro: Membro; a: Artes }) {
  const [v, as, ms] = [comparar(eu, outro), await agentes(), await mapas()];
  const linha = (rotulo: string, valor: (m: Membro) => React.ReactNode, quem: 1 | -1 | 0 | null = null) => (
    <tr key={rotulo}>
      <td className={quem === 1 ? "melhor" : undefined}>{valor(eu)}</td>
      <th scope="row">{rotulo}</th>
      <td className={quem === -1 ? "melhor" : undefined}>{valor(outro)}</td>
    </tr>
  );
  return (
    <table className="comparacao surge-uma">
      <thead>
        <tr>
          <th scope="col"><CardMembro m={eu} a={a} classe="card-grande" />Você</th>
          <td />
          <th scope="col"><CardMembro m={outro} a={a} classe="card-grande" />{nomeMembro(outro)}</th>
        </tr>
      </thead>
      <tbody>
        {linha("Elo", (m) => <EloMembro m={m} a={a} />, v.elo)}
        {linha("K/D", (m) => n1(m.kd, 2), v.kd)}
        {linha("HS", (m) => porcento(m.hs), v.hs)}
        {linha("Vitórias", (m) => porcento(m.vitorias), v.vitorias)}
        {linha("Partidas na semana", (m) => m.partidasSemana, v.partidas)}
        {linha("Agente favorito", (m) => as[m.agenteTop?.toLowerCase() ?? ""]?.nome ?? "—")}
        {linha("Mapa favorito", (m) => ms[m.mapaTop?.toLowerCase() ?? ""]?.nome ?? "—")}
      </tbody>
    </table>
  );
}
