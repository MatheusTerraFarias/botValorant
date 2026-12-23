"use client";

import { useEffect, useState } from "react";
import type { Imagem } from "@/lib/catalogo";
import { type Momento, cena, relogio } from "@/lib/perfil/replay";
import type { Round } from "@/lib/perfil/partidas";

export type Pessoa = { nome: string; icone: string | null; nosso: boolean; voce: boolean };

const PASSO_MS = 1600;
const lado = (p?: Pessoa) => (p?.nosso ? "nosso" : "deles");
const lugar = (p: { x: number; y: number }) => ({ "--px": p.x, "--py": p.y }) as React.CSSProperties;

/** A partida vista de cima: escolhe o round e anda abate por abate. */
export function Replay({ imagem, mapa, time, rounds, momentos, pessoas, armas }: {
  imagem: string; mapa: string; time: string; rounds: Round[]; momentos: Momento[][]; pessoas: Record<string, Pessoa>; armas: Record<string, Imagem>;
}) {
  const [round, setRound] = useState(0);
  const [passo, setPasso] = useState(0);
  const [tocando, setTocando] = useState(false);
  const ms = momentos[round] ?? [], r = rounds[round], fim = ms.length - 1;
  const agora = ms[passo];

  useEffect(() => {
    if (!tocando) return;
    if (passo >= fim) { setTocando(false); return; }
    const t = setTimeout(() => setPasso(passo + 1), PASSO_MS);
    return () => clearTimeout(t);
  }, [tocando, passo, fim]);

  const ir = (n: number) => { setTocando(false); setPasso(Math.min(Math.max(n, 0), Math.max(fim, 0))); };
  const trocar = (n: number) => { setRound(n); ir(0); setPasso(0); };
  const tocar = () => { if (!tocando && passo >= fim) setPasso(0); setTocando(!tocando); };
  const nome = (id: string | null) => (id && pessoas[id]?.nome) || "Desconhecido";
  const conta = (m: Momento) => {
    if (m.tipo !== "abate") return `${nome(m.quem)} ${m.tipo} a spike${m.com ? ` no ${m.com}` : ""}`;
    return m.quem ? `${nome(m.quem)} matou ${nome(m.vitima)}` : `${nome(m.vitima)} morreu`;
  };

  const { vivos, mortos, spike } = cena(ms, passo);
  const atirador = agora?.tipo === "abate" ? vivos.find((v) => v.puuid === agora.quem) : undefined;

  return (
    <section className="replay">
      <div className="replay-rounds" role="group" aria-label="Rounds">
        {rounds.map((x, i) => (
          <button key={x.numero} type="button" className={x.seu ? "nosso" : "deles"} aria-pressed={i === round} onClick={() => trocar(i)}
            aria-label={`Round ${x.numero}, ${x.seu ? "vencido" : "perdido"}`}>{x.numero}</button>
        ))}
      </div>
      <div className="replay-colunas">
        <div>
          <div className="replay-mapa" role="img" aria-label={agora ? `${mapa} visto de cima. ${conta(agora)}.` : `${mapa} visto de cima.`}>
            <img src={imagem} alt="" />
            {agora && atirador && (
              <svg viewBox="0 0 100 100" aria-hidden="true"><line key={`${round}-${passo}`} x1={atirador.x} y1={atirador.y} x2={agora.x} y2={agora.y} /></svg>
            )}
            {mortos.map((m) => <span key={m.puuid} className={`replay-morto ${lado(pessoas[m.puuid])}`} style={lugar(m)} title={nome(m.puuid)} />)}
            {spike && <span className="replay-spike" style={lugar(spike)} title="Spike" />}
            {vivos.map((v) => {
              const p = pessoas[v.puuid];
              return (
                <span key={`${round}-${v.puuid}`} className={`replay-pino ${lado(p)}${p?.voce ? " voce" : ""}`} style={lugar(v)} title={nome(v.puuid)}>
                  {p?.icone && <img src={p.icone} alt="" />}
                </span>
              );
            })}
          </div>
          {ms.length > 0 && (
            <div className="replay-controles">
              <button type="button" onClick={() => ir(passo - 1)} disabled={passo === 0} aria-label="Momento anterior"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 5h2.5v14H6zM19 5v14L9.5 12z" /></svg></button>
              <button type="button" className="tocar" onClick={tocar} aria-label={tocando ? "Pausar" : "Tocar o round"}><svg viewBox="0 0 24 24" aria-hidden="true"><path d={tocando ? "M6 5h4v14H6zM14 5h4v14h-4z" : "M7 4.5v15L19.5 12z"} /></svg></button>
              <button type="button" onClick={() => ir(passo + 1)} disabled={passo >= fim} aria-label="Próximo momento"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M15.5 5H18v14h-2.5zM5 5v14l9.5-7z" /></svg></button>
              <div className="replay-linha">
                {ms.map((m, i) => (
                  <i key={i} aria-hidden="true" data-atual={i === passo || undefined} style={{ "--i": fim ? i / fim : 0 } as React.CSSProperties}
                    className={m.tipo === "abate" ? lado(pessoas[m.quem ?? ""] ?? { nosso: !pessoas[m.vitima ?? ""]?.nosso } as Pessoa) : "spike"} />
                ))}
                <input type="range" min={0} max={fim} value={passo} onChange={(e) => ir(Number(e.target.value))} aria-label="Momento do round" aria-valuetext={agora && `${relogio(agora.ms)}, ${conta(agora)}`} />
              </div>
              <time>{agora && relogio(agora.ms)}</time>
            </div>
          )}
        </div>
        <div>
          <h2>Round {r.numero} <span className={r.seu ? "bom" : "ruim"}>{r.seu ? "vencido" : "perdido"}</span></h2>
          <p className="fraco">{r.fim}{r.atacando !== null && (r.atacando ? ", atacando" : ", defendendo")}</p>
          {ms.length === 0 && <p className="nota">A Riot não registrou abates neste round.</p>}
          <ol className="replay-lista">
            {ms.map((m, i) => {
              const a = m.arma ? armas[m.arma] : undefined; // fora do catálogo: arma de habilidade (Chamber, Neon)
              const quem = pessoas[m.quem ?? ""], vitima = pessoas[m.vitima ?? ""];
              return (
                <li key={i} data-futuro={i > passo || undefined}>
                  <button type="button" aria-current={i === passo || undefined} aria-label={`${relogio(m.ms)}, ${conta(m)}${a ? ` com ${a.nome}` : m.tipo === "abate" && m.com ? `, ${m.com}` : ""}`} onClick={() => ir(i)}>
                    <time>{relogio(m.ms)}</time>
                    {m.tipo === "abate" ? (
                      <>
                        <span className={lado(quem)}>{m.quem && <>{quem?.icone && <img src={quem.icone} alt="" />}<b>{nome(m.quem)}</b></>}</span>
                        {a?.imagem ? <img src={a.imagem} alt="" className="replay-arma" /> : <span className="fraco">{m.com || (m.arma ? "Habilidade" : "Morreu")}</span>}
                        <span className={lado(vitima)}>{vitima?.icone && <img src={vitima.icone} alt="" />}<b>{nome(m.vitima)}</b></span>
                      </>
                    ) : <span className="replay-acao">{conta(m)}</span>}
                  </button>
                </li>
              );
            })}
          </ol>
          <p className="replay-legenda fraco"><span className="nosso">{time}</span><span className="deles">Adversários</span></p>
          <p className="fraco nota">As posições são as que a Riot guarda a cada abate, plantio e desarme. O caminho entre um e outro não é registrado.</p>
        </div>
      </div>
    </section>
  );
}
