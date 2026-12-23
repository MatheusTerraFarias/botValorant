"use client";

import { type ReactNode, useState } from "react";
import { simples } from "@/lib/colecao";
import { Busca } from "../colecao/busca";

export type Vista = { id: string; nome: string; cartao: ReactNode };

/** Histórico da loja: com um nome na busca, só as skins que já vieram; sem, o resto da aba. */
export function Pesquisa({ vistas, desde, children }: { vistas: Vista[]; desde: string; children: ReactNode }) {
  const [busca, setBusca] = useState("");
  const alvo = simples(busca);
  const achadas = vistas.filter((v) => simples(v.nome).includes(alvo));
  return (
    <>
      <Busca rotulo="Buscar uma skin que já veio na sua loja" valor={busca} mudar={setBusca} resultado={
        !alvo ? `${vistas.length} ${vistas.length === 1 ? "skin" : "skins"} desde ${desde}`
          : achadas.length ? `${achadas.length} ${achadas.length === 1 ? "skin" : "skins"} com esse nome` : `Nenhuma skin com esse nome veio desde ${desde}`
      } />
      {alvo ? <ul className="itens">{achadas.map((v) => v.cartao)}</ul> : children}
    </>
  );
}
