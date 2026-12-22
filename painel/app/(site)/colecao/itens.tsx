"use client";

import Link from "next/link";
import { useState } from "react";
import { simples } from "@/lib/colecao";
import { Busca } from "./busca";

const NOMES = { chaveiros: ["chaveiro", "chaveiros"], cards: ["card", "cards"], titulos: ["título", "títulos"] } as const;

export function Itens({ tipo, itens }: { tipo: keyof typeof NOMES; itens: { id: string; nome: string; imagem: string | null }[] }) {
  const [busca, setBusca] = useState("");
  const alvo = simples(busca);
  const achados = alvo ? itens.filter((i) => simples(i.nome).includes(alvo)) : itens;
  const [um, varios] = NOMES[tipo];
  if (!itens.length) return <div className="aviso"><p>Você ainda não tem {varios}.</p></div>;
  return (
    <>
      <Busca rotulo={`Buscar ${um}`} valor={busca} mudar={setBusca} resultado={`${achados.length} ${achados.length === 1 ? um : varios}`} />
      <ul className={`grade-${tipo} surge`}>
        {achados.map((i) => (
          <li key={i.id}>
            {tipo === "titulos" ? <span className="titulo-jogador">{i.nome}</span> : (
              <Link href={`/acessorio/${i.id}`} prefetch={false}>
                {i.imagem && <img src={i.imagem} alt="" loading="lazy" />}
                <span>{i.nome}</span>
              </Link>
            )}
          </li>
        ))}
      </ul>
    </>
  );
}
