"use client";

import { useEffect, useState } from "react";
import type { AgenteInfo, MapaInfo } from "@/lib/catalogo";
import { juntar, noModo, porAgente, porMapa, resumir } from "@/lib/perfil/agregacoes";
import type { PartidaStat } from "@/lib/perfil/partidas";
import { Aviso, Numeros, Tabela } from "./partes";

type Estado = { partidas: PartidaStat[]; lidas: number; total: number; fim: boolean; erro: string | null };
const VAZIO: Estado = { partidas: [], lidas: 0, total: 0, fim: false, erro: null };
const LOTE = 6;

/** Atos já carregados nesta aba do navegador, por conta (outra pessoa pode entrar na mesma aba). */
const prontos = new Map<string, Estado>();

async function pedir(url: string, corpo?: unknown) {
  const r = await fetch(url, corpo ? { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(corpo) } : undefined);
  const j = await r.json().catch(() => null);
  if (!r.ok || !j) throw new Error(j?.erro ?? "Não deu para carregar as partidas do ato.");
  return j;
}

type Props = { contaId: string; atos: { id: string; nome: string }[]; inicial: string; agentes: Record<string, AgenteInfo>; mapas: Record<string, MapaInfo> };

export function Temporada({ contaId, atos, inicial, agentes, mapas }: Props) {
  const [ato, setAto] = useState(inicial);
  const [competitivo, setCompetitivo] = useState(true);
  const [tentativa, setTentativa] = useState(0);
  const [e, setE] = useState<Estado>(VAZIO);

  useEffect(() => {
    const chave = `${contaId}:${ato}`;
    const pronto = prontos.get(chave);
    if (pronto) return setE(pronto);
    let vivo = true;
    setE(VAZIO);
    (async () => {
      let atual = VAZIO;
      const mostrar = (novo: Partial<Estado>) => {
        atual = { ...atual, ...novo };
        if (vivo) setE(atual);
      };
      try {
        const plano = (await pedir(`/api/site/temporada?ato=${ato}`)) as { prontas: PartidaStat[]; faltam: string[]; rr: Record<string, number> };
        const comRr = (ps: PartidaStat[]) => ps.map((p) => (p.fila.toLowerCase() === "competitive" ? { ...p, rr: p.rr ?? plano.rr[p.id] ?? null } : p));
        mostrar({ partidas: juntar(comRr(plano.prontas), []), total: plano.faltam.length });
        for (let i = 0; vivo && i < plano.faltam.length; i += LOTE) {
          const { partidas } = (await pedir("/api/site/temporada", { ids: plano.faltam.slice(i, i + LOTE) })) as { partidas: PartidaStat[] };
          mostrar({ partidas: juntar(atual.partidas, comRr(partidas)), lidas: Math.min(i + LOTE, plano.faltam.length) });
        }
        if (!vivo) return;
        mostrar({ fim: true });
        prontos.set(chave, atual);
      } catch (x) {
        mostrar({ fim: true, erro: x instanceof Error ? x.message : "Não deu para carregar as partidas do ato." });
      }
    })();
    return () => {
      vivo = false;
    };
  }, [contaId, ato, tentativa]);

  const ps = competitivo ? e.partidas.filter((p) => noModo(p.fila, "competitive")) : e.partidas;
  return (
    <>
      <div className="controles">
        <label>
          Ato
          <select value={ato} onChange={(ev) => setAto(ev.target.value)}>
            {atos.map((a) => <option key={a.id} value={a.id}>{a.nome}</option>)}
          </select>
        </label>
        <label className="marcar">
          <input type="checkbox" checked={competitivo} onChange={(ev) => setCompetitivo(ev.target.checked)} />
          Só competitivo
        </label>
      </div>
      {!e.fim && (
        <div className="progresso" role="status">
          <p>{e.total ? `Lendo suas partidas do ato na Riot: ${e.lidas} de ${e.total}` : "Procurando suas partidas do ato…"}</p>
          <progress max={e.total || 1} value={e.total ? e.lidas : undefined} />
        </div>
      )}
      {e.erro && (
        <Aviso>
          <p>{e.erro}{e.partidas.length > 0 && " Os números abaixo estão incompletos."}</p>
          <button className="botao" onClick={() => setTentativa((t) => t + 1)}>Tentar de novo</button>
        </Aviso>
      )}
      {ps.length > 0 && (
        <>
          <Numeros r={resumir(ps)} />
          <h2>Agentes</h2>
          <Tabela titulo="Agente" linhas={porAgente(ps)} rotulo={(c) => ({ nome: agentes[c]?.nome ?? "Agente", imagem: agentes[c]?.icone })} />
          <h2>Mapas</h2>
          <Tabela titulo="Mapa" linhas={porMapa(ps)} rotulo={(c) => ({ nome: mapas[c]?.nome ?? c.split("/").pop()!, imagem: mapas[c]?.faixa, larga: true })} />
        </>
      )}
      {e.fim && !e.erro && !ps.length && <Aviso><p>Nenhuma partida {competitivo ? "competitiva " : ""}neste ato.</p></Aviso>}
    </>
  );
}
