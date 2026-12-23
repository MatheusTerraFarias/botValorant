"use client";

import Image from "next/image";
import { type CSSProperties, useRef, useState } from "react";
import type { Resumo } from "@/lib/perfil/agregacoes";
import { type ItemDesempenho, type OrdemItens, ordenarItens } from "@/lib/perfil/desempenho";
import { comSinal, n1, partidasTexto, porcento, tomRr } from "./partes";

const ORDENS: [OrdemItens, string][] = [["partidas", "Mais jogados"], ["vitoriasPct", "Vitórias"], ["kd", "K/D"], ["hs", "Tiros na cabeça"], ["adr", "Dano"]];
const TEXTOS = {
  agentes: { todos: "Todos os agentes", dentro: "Mapas com", sizes: "(max-width: 48rem) 70vw, 420px" },
  mapas: { todos: "Todos os mapas", dentro: "Agentes em", sizes: "(max-width: 68rem) 100vw, 1056px" },
};
type Tipo = keyof typeof TEXTOS;

const cores = (i: ItemDesempenho) => ({ "--cor-a": i.cores[0], "--cor-b": i.cores[1] }) as CSSProperties;

/** Verde a partir de metade das partidas vencidas. */
export const BarraVitorias = ({ pct }: { pct: number | null }) => (
  <span className={(pct ?? 0) >= 50 ? "barra completa" : "barra"} style={{ "--parte": (pct ?? 0) / 100 } as CSSProperties} />
);

function comparar(i: ItemDesempenho, media: number | null) {
  if (i.vitoriasPct === null || media === null) return null;
  const d = i.vitoriasPct - media;
  if (!d) return "Igual à sua média de vitórias";
  return `${Math.abs(d)} ${Math.abs(d) === 1 ? "ponto" : "pontos"} ${d > 0 ? "acima" : "abaixo"} da média de vitórias (${media}%)`;
}

/** Um agente (ou mapa) em destaque com os números dele, e todos os outros em cartões para trocar. */
export function Desempenho({ tipo, itens, media }: { tipo: Tipo; itens: ItemDesempenho[]; media: Resumo }) {
  const [escolhido, setEscolhido] = useState<string | null>(null);
  const [ordem, setOrdem] = useState<OrdemItens>("partidas");
  const painel = useRef<HTMLElement>(null);
  if (!itens.length) return <div className="aviso"><p>Nenhuma partida com esse dado no período.</p></div>;
  const i = itens.find((x) => x.id === escolhido) ?? itens[0], t = TEXTOS[tipo];
  const escolher = (id: string) => {
    setEscolhido(id);
    painel.current?.focus({ preventScroll: true });
    painel.current?.scrollIntoView({ block: "start" });
  };
  const numeros: [string, string, string?][] = [
    ["Partidas", n1(i.partidas)], ["Vitórias e derrotas", `${i.vitorias}V ${i.derrotas}D`], ["Tiros na cabeça", porcento(i.hs)],
    ["Dano por rodada", n1(i.adr)], ["ACS", n1(i.acs)], ["RR", comSinal(i.rr), tomRr(i.rr)], ["Horas", n1(i.horas, 1)],
  ];
  return (
    <>
      <section ref={painel} tabIndex={-1} className={`dominio de-${tipo}`} style={cores(i)} aria-label={i.nome}>
        <div className="dominio-topo" key={i.id}>
          {i.arte && <Image src={i.arte} alt="" width={640} height={tipo === "mapas" ? 360 : 640} sizes={t.sizes} className="dominio-retrato" priority />}
          <div className="dominio-texto">
            <h2>{i.nome}</h2>
            {i.detalhe && <p>{i.detalhe}</p>}
            <dl className="dominio-niveis">
              <div><dt>Vitórias</dt><dd>{porcento(i.vitoriasPct)}</dd></div>
              <div><dt>K/D</dt><dd>{n1(i.kd, 2)}</dd></div>
            </dl>
            <p className="dominio-periodo">{comparar(i, media.vitoriasPct)}</p>
            <dl className="dominio-uso">{numeros.map(([rotulo, v, tom]) => <div key={rotulo}><dt>{rotulo}</dt><dd className={tom}>{v}</dd></div>)}</dl>
          </div>
        </div>
        {i.dentro.length > 0 && (
          <div className="dominio-dentro">
            <h3>{t.dentro} {i.nome}</h3>
            <ul>
              {i.dentro.map((d) => (
                <li key={d.chave}>
                  {d.imagem ? <img src={d.imagem} alt="" loading="lazy" /> : <span />}
                  <span><strong>{d.nome}</strong> <span className="fraco">{partidasTexto(d.partidas)}, K/D {n1(d.kd, 2)}</span></span>
                  <strong>{porcento(d.vitoriasPct)}<span className="so-leitor"> de vitórias</span></strong>
                  <BarraVitorias pct={d.vitoriasPct} />
                </li>
              ))}
            </ul>
          </div>
        )}
      </section>

      {itens.length > 1 && (
        <>
          <h2>{t.todos}</h2>
          <div className="modos" role="group" aria-label="Ordenar por">
            {ORDENS.map(([o, nome]) => <button key={o} type="button" aria-pressed={o === ordem} onClick={() => setOrdem(o)}>{nome}</button>)}
          </div>
          {ordem !== "partidas" && <p className="fraco nota-ordem">Com menos de 3 partidas fica no fim da lista.</p>}
          <ul className={`maestrias de-${tipo} surge`}>
            {ordenarItens(itens, ordem).map((x) => (
              <li key={x.id}>
                <button type="button" style={cores(x)} aria-pressed={x.id === i.id} onClick={() => escolher(x.id)}>
                  {x.arte && <Image src={x.arte} alt="" width={384} height={tipo === "mapas" ? 216 : 384} sizes="(max-width: 48rem) 50vw, 340px" />}
                  <span className="maestria-dentro">
                    <span className="maestria-nivel">{ordem === "kd" ? n1(x.kd, 2) : ordem === "hs" ? porcento(x.hs) : ordem === "adr" ? n1(x.adr) : porcento(x.vitoriasPct)}</span>
                    <span>{ordem === "kd" ? "K/D" : ordem === "hs" ? "tiros na cabeça" : ordem === "adr" ? "dano por rodada" : "de vitórias"}</span>
                    <strong>{x.nome}</strong>
                    <span>{partidasTexto(x.partidas)}, {x.vitorias}V {x.derrotas}D</span>
                    <BarraVitorias pct={x.vitoriasPct} />
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
    </>
  );
}

/** Agentes e mapas no mesmo lugar, um de cada vez. */
export function AgentesOuMapas({ agentes, mapas, media }: { agentes: ItemDesempenho[]; mapas: ItemDesempenho[]; media: Resumo }) {
  const [tipo, setTipo] = useState<Tipo>("agentes");
  return (
    <section>
      <div className="modos" role="group" aria-label="Ver desempenho por">
        {(["agentes", "mapas"] as const).map((x) => <button key={x} type="button" aria-pressed={x === tipo} onClick={() => setTipo(x)}>{x === "agentes" ? "Agentes" : "Mapas"}</button>)}
      </div>
      <Desempenho key={tipo} tipo={tipo} itens={tipo === "agentes" ? agentes : mapas} media={media} />
    </section>
  );
}
