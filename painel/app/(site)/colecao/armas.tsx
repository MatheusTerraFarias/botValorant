"use client";

import { useState } from "react";
import type { Raridade } from "@/lib/catalogo";
import { simples } from "@/lib/colecao";
import { CartaoItem } from "../itens";
import { Busca } from "./busca";

type SkinCurta = { id: string; nome: string; imagem: string | null; tier: string };
type ArmaCurta = { id: string; nome: string; imagem: string | null; equipada: string | null; tier: string; skins: SkinCurta[] };
export const textoSkins = (n: number) => (n === 1 ? "1 skin" : `${n} skins`);

/** Grade de armas com a skin equipada; a busca troca a grade pelas skins achadas. */
export function Armas({ grupos, raridades }: { grupos: { categoria: string; armas: ArmaCurta[] }[]; raridades: Record<string, Raridade> }) {
  const [busca, setBusca] = useState("");
  const alvo = simples(busca);
  const armas = grupos.flatMap((g) => g.armas);
  const total = armas.reduce((n, a) => n + a.skins.length, 0);
  const achadas = alvo ? armas.flatMap((a) => (simples(a.nome).includes(alvo) ? a.skins : a.skins.filter((s) => simples(s.nome).includes(alvo)))) : [];
  return (
    <>
      <Busca rotulo="Buscar na coleção" valor={busca} mudar={setBusca} resultado={alvo ? `${textoSkins(achadas.length)} com esse nome` : `${textoSkins(total)} na coleção`} />
      {alvo ? (
        <ul className="itens surge">
          {achadas.map((s) => <CartaoItem key={s.id} href={`/skin/${s.id}`} nome={s.nome} imagem={s.imagem} raridade={raridades[s.tier]} />)}
        </ul>
      ) : (
        <div className="surge">
          {grupos.map((g) => (
            <section key={g.categoria}>
              <h2>{g.categoria}</h2>
              <ul className="itens">
                {g.armas.map((a) => (
                  <CartaoItem key={a.id} href={`/colecao/${a.id}`} nome={a.nome} imagem={a.imagem} raridade={raridades[a.tier]}>
                    <span className="fraco">{a.equipada ?? "Padrão"}</span>
                    <span className="fraco">{textoSkins(a.skins.length)}</span>
                  </CartaoItem>
                ))}
              </ul>
            </section>
          ))}
        </div>
      )}
    </>
  );
}
