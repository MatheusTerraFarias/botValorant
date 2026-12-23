"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { type JogadorVisto, type Lado, type OrdemJogadores, destaquesJogadores, filtrarJogadores, vitoriasJuntos } from "@/lib/perfil/agregacoes";
import type { Visual } from "@/lib/perfil/dados";

type Visuais = Record<string, Record<string, Visual>>;

const MOSTRAR = 24;
const LADOS: [Lado, string][] = [["todos", "Qualquer time"], ["com", "No meu time"], ["contra", "Contra mim"]];
const MINIMOS: [number, string][] = [[1, "Todos"], [2, "2 vezes ou mais"], [3, "3 ou mais"], [5, "5 ou mais"]];
const COLUNAS: [OrdemJogadores, string][] = [["nome", "Jogador"], ["com", "No seu time"], ["vitorias", "Vitórias juntos"], ["contra", "Contra você"], ["ultima", "Última vez"]];
const dia = new Intl.DateTimeFormat("pt-BR", { timeZone: "America/Sao_Paulo", day: "numeric", month: "short" });
const vezes = (n: number) => (n === 1 ? "1 partida" : `${n} partidas`);

/** Banners por partida: os que o servidor já tinha e, aos poucos, os de quem está na tela. */
function useVisuais(iniciais: Visuais, partidas: string[]) {
  const [visuais, setVisuais] = useState(iniciais);
  const [parou, setParou] = useState(false); // limite da Riot ou login vencido: não insiste
  const pedidas = useRef(new Set(Object.keys(iniciais)));
  const chave = [...new Set(partidas)].join();
  useEffect(() => {
    if (parou) return;
    let vivo = true;
    const espera = setTimeout(async () => {
      while (vivo) {
        const ids = chave.split(",").filter((id) => id && !pedidas.current.has(id)).slice(0, 3);
        if (!ids.length) return;
        ids.forEach((id) => pedidas.current.add(id));
        const r = await fetch("/api/site/jogadores", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ ids }) }).catch(() => null);
        if (r && [401, 409, 429].includes(r.status)) return setParou(true);
        const novas: Visuais = r?.ok ? await r.json().catch(() => ({})) : {};
        setVisuais((v) => ({ ...v, ...Object.fromEntries(ids.map((id) => [id, novas[id] ?? {}])) }));
      }
    }, 250);
    return () => { vivo = false; clearTimeout(espera); };
  }, [chave, parou]);
  return (j: JogadorVisto): Visual | "carregando" | null => visuais[j.partida]?.[j.puuid] ?? (visuais[j.partida] || parou ? null : "carregando");
}

function Quem({ j, visual }: { j: JogadorVisto; visual: Visual | "carregando" | null }) {
  const v = visual === "carregando" ? null : visual;
  const [nick, tag] = j.nome.split("#");
  return (
    <span className="cartaz">
      {visual === "carregando" ? <span className="cartaz-arte esqueleto" /> : v?.banner && <img src={v.banner} alt="" className="cartaz-arte" loading="lazy" />}
      <span className="cartaz-dentro">
        <span className="cartaz-nick"><strong>{nick}</strong> <span className="fraco">#{tag}</span></span>
        {v?.elo?.imagem && <img src={v.elo.imagem} alt={v.elo.nome} title={`${v.elo.nome} na última partida com você`} className="mini-elo" />}
      </span>
    </span>
  );
}

export function Lista({ jogadores, visuais }: { jogadores: JogadorVisto[]; visuais: Visuais }) {
  // O filtro mora no endereço: voltar do perfil de alguém devolve a lista como estava.
  const q = useSearchParams();
  const [busca, setBusca] = useState(q.get("busca") ?? ""); // à parte: o endereço muda com atraso e comeria letras
  const lado = LADOS.find(([l]) => l === q.get("lado"))?.[0] ?? "todos";
  const minimo = MINIMOS.find(([n]) => String(n) === q.get("vezes"))?.[0] ?? 1;
  const ordem = COLUNAS.find(([c]) => c === q.get("ordem"))?.[0] ?? "ultima";
  const desc = q.get("sentido") ? q.get("sentido") === "desc" : ordem !== "nome";
  const [mostrar, setMostrar] = useState(MOSTRAR);
  const mudar = (novo: Record<string, string | null>) => {
    const p = new URLSearchParams(q);
    for (const [k, v] of Object.entries(novo)) if (v) p.set(k, v); else p.delete(k);
    history.replaceState(null, "", p.size ? `?${p}` : location.pathname);
    setMostrar(MOSTRAR);
  };

  const achados = filtrarJogadores(jogadores, { busca, lado, minimo, ordem, desc });
  const naTela = achados.slice(0, mostrar);
  const d = destaquesJogadores(jogadores);
  const destaques = ([
    ["Mais vezes no seu time", d.parceiro, (j) => vezes(j.com)],
    ["Com quem você mais vence", d.dupla, (j) => `${vitoriasJuntos(j)}% em ${vezes(j.com)}`],
    ["Mais vezes contra você", d.rival, (j) => vezes(j.contra)],
  ] as [string, JogadorVisto | null, (j: JogadorVisto) => string][]).flatMap(([titulo, j, texto]) => (j ? [{ titulo, j, texto: texto(j) }] : []));
  const visual = useVisuais(visuais, [...destaques.map((x) => x.j), ...naTela].map((j) => j.partida));

  if (!jogadores.length) return <div className="aviso"><p>Ainda não há partidas suas com outros jogadores.</p></div>;
  return (
    <>
      {destaques.length > 0 && (
        <ul className="conhecidos surge">
          {destaques.map(({ titulo, j, texto }) => (
            <li key={titulo}>
              <Link href={`/jogador/${j.puuid}`} prefetch={false}>
                <Quem j={j} visual={visual(j)} />
                <span className="conhecido-texto"><span className="fraco">{titulo}</span><strong>{texto}</strong></span>
              </Link>
            </li>
          ))}
        </ul>
      )}
      <div className="busca">
        <label htmlFor="busca">Pesquisar pelo nick</label>
        <input id="busca" type="search" autoComplete="off" value={busca} onChange={(e) => { setBusca(e.target.value); mudar({ busca: e.target.value }); }} placeholder="Nick ou nick#tag" />
      </div>
      <div className="filtros">
        <div className="modos" role="group" aria-label="Quantas vezes">
          {MINIMOS.map(([n, nome]) => <button key={n} type="button" aria-pressed={n === minimo} onClick={() => mudar({ vezes: n > 1 ? String(n) : null })}>{nome}</button>)}
        </div>
        <div className="modos" role="group" aria-label="De que lado">
          {LADOS.map(([l, nome]) => <button key={l} type="button" aria-pressed={l === lado} onClick={() => mudar({ lado: l === "todos" ? null : l })}>{nome}</button>)}
        </div>
      </div>
      <p className="fraco" role="status">{achados.length === 1 ? "1 jogador" : `${achados.length} jogadores`}</p>
      <div className="colunas" role="group" aria-label="Ordenar por">
        {COLUNAS.map(([c, nome]) => (
          <button key={c} type="button" aria-pressed={c === ordem} data-sentido={c === ordem ? (desc ? "desc" : "asc") : undefined}
            onClick={() => mudar({ ordem: c, sentido: (c === ordem ? !desc : c !== "nome") ? "desc" : "asc" })}>
            {nome}{c === ordem && <span className="so-leitor">, {desc ? "do maior ao menor" : "do menor ao maior"}</span>}
          </button>
        ))}
      </div>
      {!achados.length && (
        <div className="aviso">
          <p>Ninguém com esses filtros.</p>
          <button type="button" className="botao-quieto" onClick={() => { setBusca(""); mudar({ busca: null, vezes: null, lado: null }); }}>Limpar filtros</button>
        </div>
      )}
      <ul className="jogadores" data-ordem={ordem}>
        {naTela.map((j) => {
          const pct = vitoriasJuntos(j);
          return (
            <li key={j.puuid}>
              <Link href={`/jogador/${j.puuid}`} prefetch={false}>
                <Quem j={j} visual={visual(j)} />
                <span data-campo="com"><i>No seu time</i>{j.com}</span>
                <span data-campo="vitorias"><i>Vitórias juntos</i>{pct === null ? "—" : <span className={pct >= 50 ? "bom" : "ruim"}>{pct}%</span>}</span>
                <span data-campo="contra"><i>Contra você</i>{j.contra}</span>
                <span data-campo="ultima"><i>Última vez</i>{dia.format(j.ultima)}</span>
              </Link>
            </li>
          );
        })}
      </ul>
      {achados.length > mostrar && <button type="button" className="botao-quieto mostrar-mais" onClick={() => setMostrar(mostrar + MOSTRAR)}>Mostrar mais</button>}
    </>
  );
}
