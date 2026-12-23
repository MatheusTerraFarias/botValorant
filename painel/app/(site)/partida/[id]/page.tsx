import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { armas, tiers } from "@/lib/catalogo";
import { exigirConta } from "@/lib/exigir-conta";
import { elosDaPartida, placarDe } from "@/lib/perfil/dados";
import { type Placar, gruposPartida, nomeModo } from "@/lib/perfil/partidas";
import { LoginExpirado, RiotHttp, UUID } from "@/lib/riot-cliente";
import { Abas } from "../../abas";
import { Replay } from "../../replay";
import { Aviso, comSinal, porcento, tomRr } from "../../partes";
import { Rodape } from "../../rodape";
import { Topo } from "../../topo";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Partida no HavenHub" };

const quando = new Intl.DateTimeFormat("pt-BR", { timeZone: "America/Sao_Paulo", dateStyle: "long", timeStyle: "short" });

export default async function Partida({ params, searchParams }: { params: Promise<{ id: string }>; searchParams: Promise<{ de?: string | string[]; ver?: string | string[] }> }) {
  const conta = await exigirConta();
  const id = (await params).id.toLowerCase();
  if (!UUID.test(id)) notFound();
  const { de: busca, ver } = await searchParams;
  const de = typeof busca === "string" && UUID.test(busca) && busca !== conta.puuid?.toLowerCase() ? busca : undefined;
  let placar: Placar | null = null;
  let aviso = "";
  try {
    placar = await placarDe(conta.id, id, de);
  } catch (e) {
    if (e instanceof RiotHttp && e.codigo === 404) notFound();
    aviso = e instanceof LoginExpirado
      ? "Seu login da Riot expirou. Entre de novo para ver o placar."
      : "A Riot não respondeu agora. Tente de novo daqui a pouco.";
  }
  return (
    <>
      <Topo conta={conta} />
      <main className="conteudo">
        <Link href={de ? `/jogador/${de}` : "/"} className="voltar">Voltar ao perfil</Link>
        {placar ? <Conteudo p={placar} contaId={conta.id} de={de} verReplay={ver === "replay" && placar.replay !== null} /> : <Aviso><p>{aviso}</p></Aviso>}
      </main>
      <Rodape />
    </>
  );
}

/** Ícone do elo; quem não tem elo ganha o ícone "sem ranque" do jogo. */
async function EloJogador({ elos, puuid }: { elos: Promise<Map<string, number>>; puuid: string }) {
  const [tier, ts] = [(await elos).get(puuid), await tiers()];
  if (tier === undefined) return <span title="A Riot não informou o elo">—</span>;
  const t = tier >= 3 ? ts[tier] : ts[0], nome = tier >= 3 ? (t?.nome ?? "Elo") : "Sem elo";
  return t?.imagem ? <img src={t.imagem} alt={nome} title={nome} className="mini-elo" /> : <>{nome}</>;
}

function Conteudo({ p, contaId, de, verReplay }: { p: Placar; contaId: string; de?: string; verReplay: boolean }) {
  const dono = de ? (p.jogadores.find((j) => j.voce)?.nome || "outro jogador") : null;
  const s = p.stat;
  return (
    <>
      <section className="faixa">
        {p.splash && <img src={p.splash} alt="" className="faixa-arte" />}
        <div className="faixa-dentro">
          <div>
            <h1>{p.mapa}</h1>
            <p className="elo">
              <strong className={s.venceu === null ? "" : s.venceu ? "bom" : "ruim"}>{s.venceu === null ? "Partida" : s.venceu ? "Vitória" : "Derrota"} {s.placar}</strong>
              {s.rr !== null && <span className={tomRr(s.rr)}> {comSinal(s.rr)} RR</span>}
            </p>
            <p className="fraco">{nomeModo(s.fila)}{s.inicio !== null && `, ${quando.format(s.inicio)}`}</p>
          </div>
        </div>
      </section>
      {p.replay && (
        <Abas rotulo="Partes da partida" atual={verReplay ? "replay" : "placar"} itens={[
          { id: "placar", nome: "Placar", href: `?${new URLSearchParams(de ? { de } : {})}` },
          { id: "replay", nome: "Replay no mapa", href: `?${new URLSearchParams({ ...(de && { de }), ver: "replay" })}` },
        ]} />
      )}
      <div className="troca">
        {verReplay ? <ReplayDaPartida p={p} dono={dono} /> : <PlacarDaPartida p={p} elos={elosDaPartida(contaId, p)} dono={dono} />}
      </div>
    </>
  );
}

async function ReplayDaPartida({ p, dono }: { p: Placar; dono: string | null }) {
  const usadas = new Set(p.replay!.rounds.flat().map((m) => m.arma)), todas = await armas();
  return (
    <Replay imagem={p.replay!.imagem} momentos={p.replay!.rounds} mapa={p.mapa} time={dono ? `Time de ${dono}` : "Seu time"} rounds={p.rounds}
      pessoas={Object.fromEntries(p.jogadores.map((j) => [j.puuid, { nome: j.voce && !dono ? "Você" : j.nome || j.agente, icone: j.icone, nosso: j.time === p.meuTime, voce: j.voce }]))}
      armas={Object.fromEntries(Object.entries(todas).filter(([id]) => usadas.has(id)).map(([id, a]) => [id, { nome: a.nome, imagem: a.imagem }]))} />
  );
}

function PlacarDaPartida({ p, elos, dono }: { p: Placar; elos: Promise<Map<string, number>>; dono: string | null }) {
  const s = p.stat;
  return (
    <>
      {gruposPartida(p, dono).map((g) => (
        <section key={g.titulo}>
          <h2>{g.titulo}</h2>
          <div className="rolagem" tabIndex={0} role="region" aria-label={g.titulo}>
            <table>
              <thead><tr><th scope="col">Jogador</th><th scope="col" className="coluna-elo">Elo</th><th scope="col">ACS</th><th scope="col">Abates</th><th scope="col">Mortes</th><th scope="col">Assistências</th><th scope="col">HS</th></tr></thead>
              <tbody>
                {g.jogadores.map((j) => (
                  <tr key={j.puuid} className={j.voce ? "voce" : undefined}>
                    <th scope="row">
                      <span className="nome">
                        {j.icone && <img src={j.icone} alt={j.agente} className="mini" />}
                        {j.voce && !dono ? (
                          <span>{j.nome || j.agente}<span className="fraco"> (você)</span></span>
                        ) : (
                          <Link href={`/jogador/${j.puuid}`} prefetch={false}>{j.nome || j.agente}{j.tag && <span className="fraco">#{j.tag}</span>}</Link>
                        )}
                      </span>
                    </th>
                    <td className="coluna-elo"><Suspense fallback={<span className="mini-elo esqueleto" />}><EloJogador elos={elos} puuid={j.puuid} /></Suspense></td>
                    <td>{j.acs}</td><td>{j.k}</td><td>{j.d}</td><td>{j.a}</td><td>{porcento(j.hs)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      ))}
      <p className="fraco nota">{s.fila.toLowerCase() === "competitive" ? "Elo de cada um na hora da partida." : "Elo de cada um hoje."}</p>
      {p.meuTime !== null && s.placar && p.rounds.length > 0 && (
        <section>
          <h2>Rodadas</h2>
          <ol className="rodadas">
            {p.rounds.map((r) => (
              <li key={r.numero} className={r.seu ? "ganha" : "perdida"} title={`${r.fim}, ${r.seu ? "vencida" : "perdida"}`}>
                {r.numero}<span className="so-leitor">: {r.seu ? "vencida" : "perdida"}, {r.fim}</span>
              </li>
            ))}
          </ol>
        </section>
      )}
    </>
  );
}
