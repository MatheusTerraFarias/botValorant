"use client";

import Link from "next/link";
import { useState } from "react";
import type { Encontro } from "@/lib/perfil/agregacoes";

const MOSTRAR = 50;
const dia = new Intl.DateTimeFormat("pt-BR", { timeZone: "America/Sao_Paulo", day: "numeric", month: "short" });
const simples = (s: string) => s.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase();

export function Lista({ jogadores }: { jogadores: (Encontro & { nome: string })[] }) {
  const [busca, setBusca] = useState("");
  const alvo = simples(busca.trim());
  const achados = alvo ? jogadores.filter((j) => simples(j.nome).includes(alvo)) : jogadores;
  return (
    <>
      <div className="busca">
        <label htmlFor="busca">Pesquisar pelo nick</label>
        <input id="busca" type="search" autoComplete="off" value={busca} onChange={(e) => setBusca(e.target.value)} placeholder="Nick ou nick#tag" />
        <p className="fraco" role="status">
          {achados.length === 1 ? "1 jogador" : `${achados.length} jogadores`}
          {achados.length > MOSTRAR && `, mostrando os ${MOSTRAR} mais recentes`}
        </p>
      </div>
      {!achados.length && <div className="aviso"><p>{jogadores.length ? "Ninguém com esse nick nas suas partidas recentes." : "Ainda não há partidas suas com outros jogadores."}</p></div>}
      <ul className="jogadores surge">
        {achados.slice(0, MOSTRAR).map((j) => (
          <li key={j.puuid}>
            <Link href={`/jogador/${j.puuid}`} prefetch={false}>
              <span><strong>{j.nome.split("#")[0]}</strong><span className="fraco">#{j.nome.split("#")[1]}</span></span>
              <span>Com você: {j.com}</span>
              <span>Contra: {j.contra}</span>
              <span className="fraco">{dia.format(j.ultima)}</span>
            </Link>
          </li>
        ))}
      </ul>
    </>
  );
}
