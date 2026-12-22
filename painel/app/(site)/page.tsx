import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { agentes, armas, atoAtual, atos, cards, contratosAgente, mapas, tiers } from "@/lib/catalogo";
import type { ContaSite } from "@/lib/sessao-site";
import { exigirConta } from "@/lib/exigir-conta";
import { FILTROS, desdeDias, noModo, porAgente, porAliado, porArma, porClasse, porMapa, resumir, serieRr } from "@/lib/perfil/agregacoes";
import { cardDe, eloDe, grupo, partidasDe } from "@/lib/perfil/dados";
import { montarMaestria } from "@/lib/perfil/maestria";
import type { PartidaStat } from "@/lib/perfil/partidas";
import { LoginExpirado, comSessao, ehVisita, riotGet } from "@/lib/riot-cliente";
import { LinhaPartida } from "./linha-partida";
import { Aviso, AvisoFalha, GraficoRr, Nome, Numeros, Tabela, n1, porcento } from "./partes";
import { Rodape } from "./rodape";
import { Temporada } from "./temporada";
import { Topo } from "./topo";

export const dynamic = "force-dynamic";
export const maxDuration = 60;
export const metadata: Metadata = { title: "Seu perfil no HavenHub" };

const ABAS = [
  ["partidas", "Partidas"], ["agentes", "Agentes"], ["mapas", "Mapas"], ["armas", "Armas"],
  ["funcoes", "Funções"], ["aliados", "Aliados"], ["temporada", "Temporada"], ["maestria", "Maestria"],
] as const;
type Aba = (typeof ABAS)[number][0];
const DIAS = 30;
const POR_PAGINA = 40;

type Busca = { aba?: string | string[]; modo?: string | string[]; todas?: string | string[] };

function endereco(aba: Aba, modo: string | null, todas = false) {
  const q = new URLSearchParams();
  if (aba !== "partidas") q.set("aba", aba);
  if (modo) q.set("modo", modo);
  if (todas) q.set("todas", "1");
  const s = q.toString();
  return s ? `/?${s}` : "/";
}

export default async function Perfil({ searchParams }: { searchParams: Promise<Busca> }) {
  const conta = await exigirConta();
  const busca = await searchParams;
  const visita = ehVisita(conta.id);
  const abas = ABAS.filter(([id]) => id !== "aliados" || !visita); // o grupo é só de quem tem conta
  const aba: Aba = abas.find(([id]) => id === busca.aba)?.[0] ?? "partidas";
  const modo = FILTROS.find((f) => f.modo === busca.modo)?.modo ?? null;
  const usaModo = aba !== "temporada" && aba !== "maestria";
  return (
    <>
      <Topo nome={conta.nome} em="perfil" />
      <main className="conteudo">
        <Suspense fallback={<div className="faixa esqueleto" aria-label="Carregando seu elo" />}>
          <Cabecalho conta={conta} />
        </Suspense>
        <nav className="abas" aria-label="Partes do perfil">
          {abas.map(([id, nome]) => (
            <Link key={id} href={endereco(id, modo)} aria-current={id === aba ? "page" : undefined} scroll={false}>{nome}</Link>
          ))}
        </nav>
        {usaModo && (
          <nav className="modos" aria-label="Modo de jogo">
            {[{ modo: null, rotulo: "Todos" }, ...FILTROS].map((f) => (
              <Link key={f.rotulo} href={endereco(aba, f.modo)} aria-current={f.modo === modo ? "true" : undefined} scroll={false}>{f.rotulo}</Link>
            ))}
          </nav>
        )}
        <Suspense key={`${aba}:${modo}`} fallback={<Carregando />}>
          {aba === "temporada" ? <AbaTemporada conta={conta} /> : aba === "maestria" ? <AbaMaestria conta={conta} /> : (
            <AbaPartidas conta={conta} aba={aba} modo={modo} todas={busca.todas === "1"} />
          )}
        </Suspense>
      </main>
      <Rodape />
    </>
  );
}

function Carregando() {
  return (
    <div className="carregando" role="status">
      <p>Buscando suas partidas na Riot…</p>
      {[0, 1, 2, 3].map((i) => <div key={i} className="esqueleto linha-vazia" />)}
    </div>
  );
}

async function Cabecalho({ conta }: { conta: ContaSite }) {
  const [{ elo, falha }, card, membros, ts, cs] = await Promise.all([eloDe(conta.id), cardDe(conta.id), ehVisita(conta.id) ? [] : grupo(), tiers(), cards()]);
  const eu = membros.find((m) => m.id === conta.id);
  const tier = falha ? eu?.tier : elo?.tier;
  const rr = falha ? eu?.rr : elo?.rr;
  const arte = cs[(card ?? eu?.card ?? "").toLowerCase()]?.largo;
  const emblema = tier ? ts[tier] : undefined;
  return (
    <section className="faixa">
      {arte && <img src={arte} alt="" className="faixa-arte" />}
      <div className="faixa-dentro">
        {emblema?.imagem && <img src={emblema.imagem} alt="" className="emblema" />}
        <div>
          <h1>{eu?.nick?.split("#")[0] || conta.nome}</h1>
          <p className="elo">{tier ? <>{emblema?.nome ?? "Elo"} <strong>{rr ?? 0} RR</strong></> : "Sem elo nesta temporada"}</p>
          {elo && elo.maiorTier > elo.tier && <p className="fraco">Maior do ato: {ts[elo.maiorTier]?.nome}</p>}
        </div>
      </div>
    </section>
  );
}

async function AbaPartidas({ conta, aba, modo, todas }: { conta: ContaSite; aba: Aba; modo: string | null; todas: boolean }) {
  const [{ partidas, falha }, as, ms] = await Promise.all([partidasDe(conta.id, modo), agentes(), mapas()]);
  const desde = desdeDias(DIAS);
  const ps = partidas.filter((p) => p.inicio! >= desde && noModo(p.fila, modo));
  return (
    <>
      <AvisoFalha falha={falha} />
      {!ps.length ? (
        <Aviso><p>Nenhuma partida {modo ? "desse modo " : ""}nos últimos {DIAS} dias.</p></Aviso>
      ) : (
        <>
          <h2>Últimos {DIAS} dias</h2>
          <Numeros r={resumir(ps)} />
          {aba === "partidas" && (
            <>
              <GraficoRr pontos={serieRr(ps)} />
              <ul className="partidas">
                {(todas ? ps : ps.slice(0, POR_PAGINA)).map((p) => (
                  <LinhaPartida key={p.id} p={p} mapa={ms[p.mapa ?? ""]} agente={as[p.agente ?? ""]} />
                ))}
              </ul>
              {!todas && ps.length > POR_PAGINA && (
                <Link className="botao-quieto" href={endereco(aba, modo, true)} scroll={false}>Ver todas as {ps.length} partidas</Link>
              )}
            </>
          )}
          {aba === "agentes" && <Tabela titulo="Agente" linhas={porAgente(ps)} rotulo={(c) => ({ nome: as[c]?.nome ?? "Agente", imagem: as[c]?.icone })} />}
          {aba === "mapas" && <Tabela titulo="Mapa" linhas={porMapa(ps)} rotulo={(c) => ({ nome: ms[c]?.nome ?? c.split("/").pop()!, imagem: ms[c]?.faixa, larga: true })} />}
          {aba === "funcoes" && <Tabela titulo="Função" linhas={porClasse(ps, as)} rotulo={(c) => ({ nome: c })} />}
          {aba === "armas" && <Armas ps={ps} />}
          {aba === "aliados" && <Aliados ps={ps} conta={conta} />}
        </>
      )}
    </>
  );
}

async function Armas({ ps }: { ps: PartidaStat[] }) {
  const [linhas, nomes] = [porArma(ps), await armas()];
  if (!linhas.length) return <Aviso><p>As partidas do período ainda não têm dados de arma.</p></Aviso>;
  return (
    <div className="rolagem" tabIndex={0} role="region" aria-label="Armas">
      <table>
        <thead><tr><th scope="col">Arma</th><th scope="col">Abates</th><th scope="col">Rodadas</th><th scope="col">Rodadas vencidas</th></tr></thead>
        <tbody>
          {linhas.map((l) => (
            <tr key={l.arma}>
              <th scope="row"><Nome nome={nomes[l.arma]?.nome ?? "Arma"} imagem={nomes[l.arma]?.imagem} larga /></th>
              <td>{l.abates}</td><td>{l.rounds}</td><td>{porcento(l.vitoriasPct)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

async function Aliados({ ps, conta }: { ps: PartidaStat[]; conta: ContaSite }) {
  const [membros, cs] = await Promise.all([grupo(), cards()]);
  const linhas = porAliado(ps, membros, conta.id);
  if (!linhas.length) return <Aviso><p>Você não jogou no mesmo time de ninguém do grupo no período.</p></Aviso>;
  const porId = new Map(linhas.map((l) => [l.membro.id, l.membro]));
  return (
    <Tabela titulo="Com quem" linhas={linhas.map((l) => ({ ...l, chave: l.membro.id }))} rotulo={(c) => {
      const m = porId.get(c)!;
      return { nome: m.nick?.split("#")[0] || m.nome, imagem: cs[m.card?.toLowerCase() ?? ""]?.pequeno };
    }} />
  );
}

async function AbaTemporada({ conta }: { conta: ContaSite }) {
  const [todos, atual, as, ms] = await Promise.all([atos(), atoAtual(), agentes(), mapas()]);
  const opcoes = Object.entries(todos)
    .filter(([, a]) => a.inicio !== null && a.inicio <= Date.now())
    .sort(([, a], [, b]) => b.inicio! - a.inicio!)
    .slice(0, 6)
    .map(([id, a]) => ({ id, nome: a.nome }));
  if (!opcoes.length) return <Aviso><p>Não deu para carregar a lista de atos agora.</p></Aviso>;
  return <Temporada contaId={conta.id} atos={opcoes} inicial={atual ?? opcoes[0].id} agentes={as} mapas={ms} />;
}

async function AbaMaestria({ conta }: { conta: ContaSite }) {
  const [contratos, as] = await Promise.all([contratosAgente(), agentes()]);
  let linhas;
  try {
    linhas = await comSessao(conta.id, async (s) => {
      const [progresso, flor] = await Promise.all([
        riotGet(s, `contracts/v1/contracts/${s.puuid}`),
        riotGet(s, `bloomline/v0/players/${s.puuid}`).catch(() => ({})),
      ]);
      return montarMaestria(contratos, progresso, flor);
    });
  } catch (e) {
    return <Aviso><p>{e instanceof LoginExpirado ? "Seu login da Riot expirou. Entre de novo para ver a maestria." : "A Riot não respondeu agora. Tente de novo daqui a pouco."}</p></Aviso>;
  }
  if (!linhas.length) return <Aviso><p>Não deu para carregar a maestria agora.</p></Aviso>;
  return (
    <div className="rolagem" tabIndex={0} role="region" aria-label="Maestria dos agentes">
      <table>
        <thead><tr><th scope="col">Agente</th><th scope="col">Maestria</th><th scope="col">Neste ato</th><th scope="col">Itens liberados</th></tr></thead>
        <tbody>
          {linhas.map((m) => (
            <tr key={m.agente}>
              <th scope="row"><Nome nome={as[m.agente]?.nome ?? "Agente"} imagem={as[m.agente]?.icone} /></th>
              <td>{n1(m.maestria)}</td><td>{n1(m.maestriaAto)}</td><td>{m.nivel} de {m.total}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
