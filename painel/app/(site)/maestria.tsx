"use client";

import Image from "next/image";
import { type CSSProperties, useRef, useState } from "react";
import type { Linha } from "@/lib/perfil/agregacoes";
import type { Maestria as Dados } from "@/lib/perfil/maestria";
import { n1, porcento } from "./partes";

export type PremioVisto = { tipo: string; nome: string; imagem: string | null; kc: number | null; tem: boolean };
export type AgenteMaestria = Dados<PremioVisto> & { nome: string; classe: string | null; retrato: string | null; cores: string[]; uso: Linha | null };

const ORDENS = [
  ["maestria", "Maestria", (a: AgenteMaestria) => a.maestria ?? 0],
  ["ato", "Neste ato", (a: AgenteMaestria) => a.maestriaAto ?? 0],
  ["partidas", "Mais jogados", (a: AgenteMaestria) => a.uso?.partidas ?? 0],
  ["premios", "Prêmios", (a: AgenteMaestria) => liberados(a)],
] as const;

const liberados = (a: AgenteMaestria) => a.premios.filter((p) => p.tem).length;
const cores = (a: AgenteMaestria) => ({ "--cor-a": a.cores[0], "--cor-b": a.cores[2] ?? a.cores[0] }) as CSSProperties;
const somar = (xs: AgenteMaestria[], f: (a: AgenteMaestria) => number) => xs.reduce((n, a) => n + f(a), 0);

function Barra({ a }: { a: AgenteMaestria }) {
  const n = liberados(a);
  return <span className={n === a.premios.length ? "barra completa" : "barra"} style={{ "--parte": n / Math.max(a.premios.length, 1) } as CSSProperties} />;
}

export function Maestria({ agentes, periodo }: { agentes: AgenteMaestria[]; periodo: string }) {
  const [escolhido, setEscolhido] = useState(agentes[0].agente);
  const [ordem, setOrdem] = useState<(typeof ORDENS)[number][0]>("maestria");
  const [classe, setClasse] = useState<string | null>(null);
  const painel = useRef<HTMLElement>(null);
  const a = agentes.find((x) => x.agente === escolhido)!;
  const temNivel = agentes.some((x) => x.maestria !== null); // a Riot pode não responder o nível
  const classes = [...new Set(agentes.flatMap((x) => x.classe ?? []))].sort((x, y) => x.localeCompare(y, "pt-BR"));
  const nivel = (v: number | null) => n1(temNivel ? v ?? 0 : null);
  const valor = ORDENS.find(([o]) => o === ordem)![2];
  const lista = agentes.filter((x) => !classe || x.classe === classe).sort((x, y) => valor(y) - valor(x));
  const escolher = (id: string) => {
    setEscolhido(id);
    painel.current?.focus({ preventScroll: true });
    painel.current?.scrollIntoView({ block: "start" });
  };

  const resumo: [string, string][] = [
    ["Maestria somada", temNivel ? n1(somar(agentes, (x) => x.maestria ?? 0)) : "—"],
    ["Subiu neste ato", temNivel ? n1(somar(agentes, (x) => x.maestriaAto ?? 0)) : "—"],
    ["Agentes com maestria", temNivel ? `${agentes.filter((x) => x.maestria).length} de ${agentes.length}` : "—"],
    ["Prêmios liberados", `${somar(agentes, liberados)} de ${somar(agentes, (x) => x.premios.length)}`],
  ];
  const uso: [string, string][] = a.uso
    ? [["Partidas", n1(a.uso.partidas)], ["Vitórias", porcento(a.uso.vitoriasPct)], ["K/D", n1(a.uso.kd, 2)], ["Tiros na cabeça", porcento(a.uso.hs)], ["Horas", n1(a.uso.horas, 1)]]
    : [];

  return (
    <>
      <dl className="numeros resumo-maestria surge-uma">
        {resumo.map(([rotulo, v]) => <div key={rotulo}><dt>{rotulo}</dt><dd>{v}</dd></div>)}
      </dl>

      <section ref={painel} tabIndex={-1} className="dominio" style={cores(a)} aria-label={`Maestria de ${a.nome}`}>
        <div className="dominio-topo" key={a.agente}>
          {a.retrato && <Image src={a.retrato} alt="" width={640} height={640} sizes="(max-width: 48rem) 70vw, 420px" className="dominio-retrato" priority />}
          <div className="dominio-texto">
            <h2>{a.nome}</h2>
            {a.classe && <p>{a.classe}</p>}
            <dl className="dominio-niveis">
              <div><dt>Maestria</dt><dd>{nivel(a.maestria)}</dd></div>
              <div><dt>Neste ato</dt><dd>{nivel(a.maestriaAto)}</dd></div>
            </dl>
            {uso.length > 0 ? (
              <>
                <p className="dominio-periodo">{periodo}</p>
                <dl className="dominio-uso">{uso.map(([rotulo, v]) => <div key={rotulo}><dt>{rotulo}</dt><dd>{v}</dd></div>)}</dl>
              </>
            ) : <p className="dominio-periodo">Sem partidas suas com {a.nome} no período.</p>}
          </div>
        </div>
        <div className="dominio-premios">
          <div className="titulo-loja">
            <h3>Prêmios: {liberados(a)} de {a.premios.length}</h3>
            <span className="fraco">{a.faltaKc ? `Faltam ${n1(a.faltaKc)} Créditos do Reino para liberar todos` : liberados(a) === a.premios.length ? "Você já tem todos" : ""}</span>
          </div>
          <Barra a={a} />
          <ul className="premios-agente">
            {a.premios.map((p, i) => (
              <li key={i} className={p.tem ? undefined : "falta"}>
                <span className="premio-imagem">{p.imagem ? <img src={p.imagem} alt="" loading="lazy" /> : <span>{p.tipo}</span>}</span>
                <strong>{p.nome}</strong>
                <span className="fraco">{p.tipo}</span>
                {p.tem ? <span className="bom">Liberado</span> : <span className="fraco">{p.kc ? `${n1(p.kc)} KC` : "Falta liberar"}</span>}
              </li>
            ))}
          </ul>
        </div>
      </section>

      <h2>Todos os agentes</h2>
      <div className="filtros">
        <div className="modos" role="group" aria-label="Ordenar por">
          {ORDENS.map(([o, nome]) => <button key={o} type="button" aria-pressed={o === ordem} onClick={() => setOrdem(o)}>{nome}</button>)}
        </div>
        <div className="modos" role="group" aria-label="Função">
          {[null, ...classes].map((c) => <button key={c ?? ""} type="button" aria-pressed={c === classe} onClick={() => setClasse(c)}>{c ?? "Todas as funções"}</button>)}
        </div>
      </div>
      <ul className="maestrias surge">
        {lista.map((x) => (
          <li key={x.agente}>
            <button type="button" style={cores(x)} aria-pressed={x.agente === escolhido} onClick={() => escolher(x.agente)}>
              {x.retrato && <Image src={x.retrato} alt="" width={384} height={384} sizes="260px" />}
              <span className="maestria-dentro">
                <span className="maestria-nivel"><span className="so-leitor">Maestria </span>{nivel(x.maestria)}</span>
                <strong>{x.nome}</strong>
                <span>{x.uso ? `${x.uso.partidas === 1 ? "1 partida" : `${x.uso.partidas} partidas`}, K/D ${n1(x.uso.kd, 2)}` : "Sem partidas no período"}</span>
                <span>{liberados(x)} de {x.premios.length} prêmios</span>
                <Barra a={x} />
              </span>
            </button>
          </li>
        ))}
      </ul>
    </>
  );
}
