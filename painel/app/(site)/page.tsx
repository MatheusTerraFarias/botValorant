import type { Metadata } from "next";
import Link from "next/link";
import { type CSSProperties, Suspense } from "react";
import { agentes, armamento, atoAtual, atos, cards, chaveiros, contratosAgente, mapas, sprays, tiers, titulos } from "@/lib/catalogo";
import { TIPO_SKIN, montarColecao } from "@/lib/colecao";
import { TIPOS } from "@/lib/loja";
import { loadoutDe, posseDe } from "@/lib/loja-dados";
import type { ContaSite } from "@/lib/sessao-site";
import { exigirConta } from "@/lib/exigir-conta";
import { ultimoElo } from "@/lib/grupo";
import { FILTROS, desdeDias, noModo, porAgente, porAliado, porArma, porClasse, resumir, serieRr } from "@/lib/perfil/agregacoes";
import { DIAS_SERVIDOR, cardDe, conhecidos, eloDe, partidasDe, partidasDoAto } from "@/lib/perfil/dados";
import { atosRecentes, comparados, destaquesPeriodo, itensDesempenho, porDia, semEssas } from "@/lib/perfil/desempenho";
import { type Premio, montarMaestria } from "@/lib/perfil/maestria";
import type { PartidaStat } from "@/lib/perfil/partidas";
import { LoginExpirado, comSessao, ehVisita, riotGet } from "@/lib/riot-cliente";
import { Abas } from "./abas";
import { BarraVitorias, Desempenho } from "./desempenho";
import { LinhaPartida } from "./linha-partida";
import { Maestria, type PremioVisto } from "./maestria";
import { Aviso, AvisoFalha, Forma, GraficoRr, Numeros, comSinal, n1, partidasTexto, porcento, tomRr } from "./partes";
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
/** Do Imortal em diante o RR não zera a cada 100. */
const IMORTAL = 24;

type Busca = { [k in "aba" | "modo" | "ato" | "todas" | "lotes"]?: string | string[] };

/** Mais que isso, a página passaria do tempo que o servidor dá. */
const MAX_LOTES = 5;

function endereco(aba: Aba, modo: string | null, ato: string | null, todas = false, lotes = 1) {
  const q = new URLSearchParams();
  if (aba !== "partidas") q.set("aba", aba);
  if (modo) q.set("modo", modo);
  if (ato) q.set("ato", ato);
  if (lotes > 1) q.set("lotes", String(lotes));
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
  const opcoesAto = atosRecentes(await atos(), Date.now());
  const ato = opcoesAto.find((a) => a.id === busca.ato) ?? null;
  const lotes = Math.min(Math.max(Math.floor(Number(busca.lotes)) || 1, 1), MAX_LOTES);
  const usaModo = aba !== "temporada" && aba !== "maestria";
  return (
    <>
      <Topo conta={conta} em="perfil" />
      <main className="conteudo">
        <Suspense fallback={<div className="faixa esqueleto" aria-label="Carregando seu elo" />}>
          <Cabecalho conta={conta} />
        </Suspense>
        <Abas rotulo="Partes do perfil" atual={aba} itens={abas.map(([id, nome]) => ({ id, nome, href: endereco(id, modo, ato?.id ?? null) }))} />
        {usaModo && opcoesAto.length > 0 && (
          <Abas rotulo="Período" classe="modos periodo" atual={ato?.id ?? "dias"} itens={[{ id: "", nome: `${DIAS} dias` }, ...opcoesAto].map((a) => ({ id: a.id || "dias", nome: a.nome, href: endereco(aba, modo, a.id || null) }))} />
        )}
        {usaModo && (
          <Abas rotulo="Modo de jogo" classe="modos" atual={modo ?? "todos"} itens={[{ modo: null, rotulo: "Todos" }, ...FILTROS].map((f) => ({ id: f.modo ?? "todos", nome: f.rotulo, href: endereco(aba, f.modo, ato?.id ?? null) }))} />
        )}
        <div className="troca">
        <Suspense key={`${aba}:${modo}:${ato?.id}:${lotes}`} fallback={<Carregando />}>
          {aba === "temporada" ? <AbaTemporada conta={conta} /> : aba === "maestria" ? <AbaMaestria conta={conta} /> : (
            <AbaPartidas conta={conta} aba={aba} modo={modo} ato={ato} lotes={lotes} todas={busca.todas === "1"} />
          )}
        </Suspense>
        </div>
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
  const [{ elo, falha }, card, eu, ts, cs] = await Promise.all([eloDe(conta.id), cardDe(conta.id), ehVisita(conta.id) ? null : ultimoElo(conta.id), tiers(), cards()]);
  const tier = falha ? eu?.tier : elo?.tier;
  const rr = falha ? eu?.rr : elo?.rr;
  const arte = cs[(card ?? eu?.card ?? "").toLowerCase()]?.largo;
  const emblema = tier ? ts[tier] : undefined;
  const proximo = tier && tier < IMORTAL ? ts[tier + 1]?.nome : undefined;
  return (
    <section className="faixa surge-uma">
      {arte && <img src={arte} alt="" className="faixa-arte" />}
      <div className="faixa-dentro">
        {emblema?.imagem && <img src={emblema.imagem} alt="" className="emblema" />}
        <div>
          <h1>{eu?.nick?.split("#")[0] || conta.nome}</h1>
          <p className="elo">{tier ? <>{emblema?.nome ?? "Elo"} <strong>{rr ?? 0} RR</strong></> : "Sem elo nesta temporada"}</p>
          {proximo && (
            <div className="faixa-rr">
              <span className="barra completa" style={{ "--parte": Math.min(rr ?? 0, 100) / 100 } as CSSProperties} />
              <span>Faltam {Math.max(100 - (rr ?? 0), 0)} RR para {proximo}</span>
            </div>
          )}
          {elo && elo.maiorTier > elo.tier && <p className="fraco">Maior do ato: {ts[elo.maiorTier]?.nome}</p>}
        </div>
      </div>
    </section>
  );
}

type Ato = { id: string; nome: string };

async function AbaPartidas({ conta, aba, modo, ato, lotes, todas }: { conta: ContaSite; aba: Aba; modo: string | null; ato: Ato | null; lotes: number; todas: boolean }) {
  const [{ partidas, falha, faltam }, as, ms] = await Promise.all([
    ato ? partidasDoAto(conta.id, ato.id, lotes) : partidasDe(conta.id, modo).then((r) => ({ ...r, faltam: 0 })), agentes(), mapas(),
  ]);
  const periodo = ato ? `no ${ato.nome}` : `nos últimos ${DIAS} dias`;
  const falta = faltam > 0 && (
    <div className="falta-ato">
      <p className="fraco">{faltam === 1 ? "Falta 1 partida deste ato" : `Faltam ${faltam} partidas deste ato`}: o HavenHub ainda não tinha guardado, e só a Riot tem.</p>
      {lotes < MAX_LOTES && <Link className="botao-quieto" href={endereco(aba, modo, ato!.id, todas, lotes + 1)} scroll={false}>Buscar mais na Riot</Link>}
    </div>
  );
  const desde = desdeDias(DIAS);
  const doModo = partidas.filter((p) => noModo(p.fila, modo));
  const ps = ato ? doModo : doModo.filter((p) => p.inicio! >= desde);
  if (!ps.length) {
    return <div className="surge"><AvisoFalha falha={falha} />{falta}<Aviso><p>Nenhuma partida {modo ? "desse modo " : ""}{periodo}.{ato && !faltam && " A Riot só entrega as mais recentes."}</p></Aviso></div>;
  }
  const r = resumir(ps);
  if (aba !== "partidas") {
    return (
      <div className="surge">
        <AvisoFalha falha={falha} />
        <p className="fraco">{partidasTexto(ps.length)} {periodo}</p>
        {falta}
        {aba === "agentes" || aba === "mapas" ? <Desempenho tipo={aba} itens={itensDesempenho(aba, ps, as, ms)} media={r} />
          : aba === "funcoes" ? <Funcoes ps={ps} as={as} />
          : aba === "armas" ? <Armas ps={ps} contaId={conta.id} />
          : <Aliados ps={ps} conta={conta} />}
      </div>
    );
  }
  const antes = ato ? null : comparados(ps, doModo.filter((p) => p.inicio! < desde && p.inicio! >= desdeDias(2 * DIAS)));
  const d = destaquesPeriodo(ps);
  const destaques: [string, string, React.ReactNode][] = [];
  if (d.agente) destaques.push(["Melhor agente", as[d.agente.chave]?.nome ?? "Agente", `${porcento(d.agente.vitoriasPct)} de vitórias`]);
  if (d.mapa) destaques.push(["Melhor mapa", ms[d.mapa.chave]?.nome ?? "Mapa", `${porcento(d.mapa.vitoriasPct)} de vitórias`]);
  if (d.partida) destaques.push(["Partida com mais abates", `${d.partida.k} abates`, <Link key="p" href={`/partida/${d.partida.id}`}>Ver a partida</Link>]);
  if (d.sequencia) destaques.push(["Sequência", d.sequencia.n === 1 ? (d.sequencia.venceu ? "1 vitória" : "1 derrota") : `${d.sequencia.n} ${d.sequencia.venceu ? "vitórias" : "derrotas"} seguidas`, ""]);
  return (
    <div className="surge">
      <AvisoFalha falha={falha} />
      <h2>{ato?.nome ?? `Últimos ${DIAS} dias`}</h2>
      {falta}
      <Numeros r={r} antes={antes} />
      {antes && <p className="fraco nota">Ao lado de cada número, quanto mudou em relação aos {DIAS} dias anteriores.</p>}
      <dl className="destaques">
        {destaques.map(([titulo, valor, extra]) => <div key={titulo}><dt>{titulo}</dt><dd><strong>{valor}</strong>{extra && <span>{extra}</span>}</dd></div>)}
      </dl>
      <h2>{ps.length === 1 ? "Última partida" : `Últimas ${Math.min(ps.length, 15)} partidas`}</h2>
      <Forma ps={ps.slice(0, 15)} />
      <GraficoRr pontos={serieRr(ps)} />
      {porDia(todas ? ps : ps.slice(0, POR_PAGINA)).map(({ dia, partidas, resumo }) => (
        <section key={dia} className="dia-partidas">
          <div className="titulo-loja">
            <h2>{nomeDia(dia)}</h2>
            <span>{resumo.vitorias}V {resumo.derrotas}D{resumo.rr !== null && <strong className={tomRr(resumo.rr)}>{comSinal(resumo.rr)} RR</strong>}</span>
          </div>
          <ul className="partidas">
            {partidas.map((p) => <LinhaPartida key={p.id} p={p} mapa={ms[p.mapa ?? ""]} agente={as[p.agente ?? ""]} />)}
          </ul>
        </section>
      ))}
      {!todas && ps.length > POR_PAGINA && (
        <Link className="botao-quieto" href={endereco(aba, modo, ato?.id ?? null, true, lotes)} scroll={false}>Ver todas as {ps.length} partidas</Link>
      )}
    </div>
  );
}

const escrito = new Intl.DateTimeFormat("pt-BR", { timeZone: "UTC", weekday: "long", day: "numeric", month: "long" });
const nomeDia = (dia: string) => {
  const s = escrito.format(Date.parse(dia));
  return s[0].toUpperCase() + s.slice(1);
};

function Funcoes({ ps, as }: { ps: PartidaStat[]; as: Awaited<ReturnType<typeof agentes>> }) {
  const linhas = porClasse(ps, as);
  if (!linhas.length) return <Aviso><p>Nenhuma partida com esse dado no período.</p></Aviso>;
  return (
    <ul className="funcoes surge">
      {linhas.map((l) => {
        const usados = porAgente(ps.filter((p) => p.agente && as[p.agente]?.classe === l.chave));
        const cores = as[usados[0].chave]?.cores ?? [];
        return (
          <li key={l.chave} style={{ "--cor-a": cores[0], "--cor-b": cores[2] } as CSSProperties}>
            <div className="funcao-topo">
              <h2>{l.chave}</h2>
              <span>{partidasTexto(l.partidas)}, {Math.round((100 * l.partidas) / ps.length)}% do que você jogou</span>
            </div>
            <dl className="dominio-uso">
              <div><dt>Vitórias</dt><dd>{porcento(l.vitoriasPct)}</dd></div>
              <div><dt>K/D</dt><dd>{n1(l.kd, 2)}</dd></div>
              <div><dt>Tiros na cabeça</dt><dd>{porcento(l.hs)}</dd></div>
              <div><dt>Dano por rodada</dt><dd>{n1(l.adr)}</dd></div>
            </dl>
            <BarraVitorias pct={l.vitoriasPct} />
            <ul className="funcao-agentes">
              {usados.map((u) => (
                <li key={u.chave}>{as[u.chave]?.icone && <img src={as[u.chave].icone!} alt="" loading="lazy" />}<span><strong>{as[u.chave]?.nome}</strong> <span className="fraco">{u.vitorias}V {u.derrotas}D</span></span></li>
              ))}
            </ul>
          </li>
        );
      })}
    </ul>
  );
}

async function Armas({ ps, contaId }: { ps: PartidaStat[]; contaId: string }) {
  const linhas = porArma(ps);
  if (!linhas.length) return <Aviso><p>As partidas do período ainda não têm dados de arma.</p></Aviso>;
  const [tudo, loadout] = await Promise.all([armamento(), loadoutDe(contaId)]);
  // A arma aparece com a skin que a pessoa usa.
  const suas = new Map(montarColecao(new Set(), tudo, loadout ?? {}).flatMap((g) => g.armas.map((a) => [a.arma.id, a])));
  const total = linhas.reduce((n, l) => n + l.abates, 0);
  const parte = (abates: number) => (total ? abates / total : 0);
  const [melhor, ...resto] = linhas, dela = suas.get(melhor.arma);
  return (
    <>
      <section className="arma-principal" aria-label="Arma principal">
        {dela?.imagem && <img src={dela.imagem} alt="" />}
        <div>
          <h2>{dela?.arma.nome ?? "Arma"}</h2>
          <p>Sua arma principal{dela?.equipada && `, com ${dela.equipada.nome}`}</p>
          <dl className="dominio-uso">
            <div><dt>Abates</dt><dd>{n1(melhor.abates)}</dd></div>
            <div><dt>Dos seus abates</dt><dd>{Math.round(100 * parte(melhor.abates))}%</dd></div>
            <div><dt>Rodadas com ela</dt><dd>{n1(melhor.rounds)}</dd></div>
            <div><dt>Rodadas vencidas</dt><dd>{porcento(melhor.vitoriasPct)}</dd></div>
          </dl>
        </div>
      </section>
      {resto.length > 0 && (
        <ul className="armas surge">
          {resto.map((l) => (
            <li key={l.arma}>
              {suas.get(l.arma)?.imagem ? <img src={suas.get(l.arma)!.imagem!} alt="" loading="lazy" /> : <span />}
              <strong>{suas.get(l.arma)?.arma.nome ?? "Arma"}</strong>
              <span>{l.abates === 1 ? "1 abate" : `${n1(l.abates)} abates`}, {Math.round(100 * parte(l.abates))}%</span>
              <span className="fraco">{l.rounds === 1 ? "1 rodada" : `${n1(l.rounds)} rodadas`}, {porcento(l.vitoriasPct)} vencidas</span>
              <span className="barra completa" style={{ "--parte": parte(l.abates) } as CSSProperties} />
            </li>
          ))}
        </ul>
      )}
    </>
  );
}

async function Aliados({ ps, conta }: { ps: PartidaStat[]; conta: ContaSite }) {
  const [membros, cs] = await Promise.all([conhecidos(conta), cards()]);
  const linhas = porAliado(ps, membros, conta.id);
  if (!linhas.length) return <Aviso><p>Você não jogou no mesmo time de ninguém das suas galeras no período.</p></Aviso>;
  const total = resumir(ps);
  return (
    <ul className="conhecidos aliados surge">
      {linhas.map((l) => {
        const sem = semEssas(total, l), arte = cs[l.membro.card?.toLowerCase() ?? ""]?.largo;
        return (
          <li key={l.membro.id}>
            <Link href={`/jogador/${l.membro.puuid!.toLowerCase()}`} prefetch={false}>
              <span className="cartaz">
                {arte && <img src={arte} alt="" className="cartaz-arte" loading="lazy" />}
                <span className="cartaz-dentro"><span className="cartaz-nick"><strong>{l.membro.nick?.split("#")[0] || l.membro.nome}</strong></span></span>
              </span>
              <span className="conhecido-texto">
                <span className="aliado-vitorias"><strong>{porcento(l.vitoriasPct)}</strong> de vitórias juntos</span>
                <BarraVitorias pct={l.vitoriasPct} />
                <span>{partidasTexto(l.partidas)}, {l.vitorias}V {l.derrotas}D, seu K/D {n1(l.kd, 2)}</span>
                {sem !== null && <span className="fraco">Sem essa pessoa no time: {sem}% de vitórias</span>}
              </span>
            </Link>
          </li>
        );
      })}
    </ul>
  );
}

async function AbaTemporada({ conta }: { conta: ContaSite }) {
  const [todos, atual, as, ms] = await Promise.all([atos(), atoAtual(), agentes(), mapas()]);
  const opcoes = atosRecentes(todos, Date.now());
  if (!opcoes.length) return <Aviso><p>Não deu para carregar a lista de atos agora.</p></Aviso>;
  return <Temporada contaId={conta.id} atos={opcoes} inicial={atual ?? opcoes[0].id} agentes={as} mapas={ms} />;
}

const NOMES_PREMIO: Record<string, string> = { Spray: "Spray", PlayerCard: "Card", Title: "Título", EquippableCharmLevel: "Chaveiro", EquippableSkinLevel: "Skin", Currency: "Moeda" };
const MOEDAS: Record<string, string> = { "85ca954a-41f2-ce94-9b45-8ca3dd39a00d": "Créditos do Reino", "e59aa87c-4cbf-517a-5983-6e81511be9b7": "Radianita" };
const TIPOS_POSSE = [...Object.keys(TIPOS), TIPO_SKIN];

async function AbaMaestria({ conta }: { conta: ContaSite }) {
  let linhas;
  try {
    const [contratos, dados, posses] = await Promise.all([
      contratosAgente(),
      comSessao(conta.id, (s) => Promise.all([
        riotGet(s, `contracts/v1/contracts/${s.puuid}`),
        riotGet(s, `bloomline/v0/players/${s.puuid}`).catch(() => ({})),
      ])),
      // Sem a posse, prêmio comprado fora da ordem só aparece como faltando.
      Promise.all(TIPOS_POSSE.map((t) => posseDe(conta.id, t).catch(() => new Set<string>()))),
    ]);
    linhas = montarMaestria(contratos, ...dados, new Set(posses.flatMap((p) => [...p])));
  } catch (e) {
    return <Aviso><p>{e instanceof LoginExpirado ? "Seu login da Riot expirou. Entre de novo para ver a maestria." : "A Riot não respondeu agora. Tente de novo daqui a pouco."}</p></Aviso>;
  }
  if (!linhas.length) return <Aviso><p>Não deu para carregar a maestria agora.</p></Aviso>;
  const [{ partidas }, as, { skins }, ch, sp, ca, ti] = await Promise.all([partidasDe(conta.id, null), agentes(), armamento(), chaveiros(), sprays(), cards(), titulos()]);
  const usos = new Map(porAgente(partidas).map((l) => [l.chave, l]));
  const premio = ({ tipo, uuid, quantidade, kc, tem }: Premio & { tem: boolean }): PremioVisto => {
    const nomeTipo = NOMES_PREMIO[tipo] ?? "Prêmio";
    const item = { Spray: sp, PlayerCard: ca, Title: ti, EquippableCharmLevel: ch, EquippableSkinLevel: skins }[tipo]?.[uuid];
    return {
      tipo: nomeTipo, kc, tem,
      nome: tipo === "Currency" ? `${n1(quantidade)} ${MOEDAS[uuid] ?? "moedas"}` : item?.nome || nomeTipo,
      imagem: item ? ("largo" in item ? item.pequeno : item.imagem) : null,
    };
  };
  return (
    <Maestria
      periodo={ehVisita(conta.id) ? "Nas suas últimas partidas" : `Nos últimos ${DIAS_SERVIDOR} dias`}
      agentes={linhas.map((m) => {
        const a = as[m.agente];
        return { ...m, premios: m.premios.map(premio), nome: a?.nome || "Agente", classe: a?.classe ?? null, retrato: a?.retrato ?? null, cores: a?.cores ?? [], uso: usos.get(m.agente) ?? null };
      })}
    />
  );
}
