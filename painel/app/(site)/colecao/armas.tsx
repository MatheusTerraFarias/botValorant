"use client";

import { type CSSProperties, useState } from "react";
import type { Raridade } from "@/lib/catalogo";
import { NOMES_TIER, simples } from "@/lib/colecao";
import { CartaoItem } from "../itens";
import { Busca } from "./busca";

type SkinCurta = { id: string; nome: string; imagem: string | null; tier: string };
type ArmaCurta = { id: string; nome: string; imagem: string | null; equipada: string | null; tier: string; skins: SkinCurta[] };
export const textoSkins = (n: number) => (n === 1 ? "1 skin" : `${n} skins`);

/** Grade de armas com a skin equipada; a busca troca a grade pelas skins achadas. */
export function Armas({ grupos, raridades }: { grupos: { categoria: string; armas: ArmaCurta[] }[]; raridades: Record<string, Raridade> }) {
  const [busca, setBusca] = useState("");
  const [tier, setTier] = useState<string | null>(null);
  const alvo = simples(busca);
  const armas = grupos.flatMap((g) => g.armas);
  const total = armas.reduce((n, a) => n + a.skins.length, 0);
  const filtrando = !!alvo || !!tier;
  const achadas = filtrando ? armas.flatMap((a) => a.skins.filter((s) => (!tier || s.tier === tier) && (simples(a.nome).includes(alvo) || simples(s.nome).includes(alvo)))) : [];
  const porTier = NOMES_TIER.flatMap(([dev, nome]) => {
    const id = Object.keys(raridades).find((r) => raridades[r].dev === dev);
    const n = id ? armas.reduce((soma, a) => soma + a.skins.filter((s) => s.tier === id).length, 0) : 0;
    return id && n ? [{ id, nome, n }] : [];
  });
  const maior = Math.max(...porTier.map((t) => t.n));
  return (
    <>
      <Busca rotulo="Buscar na coleção" valor={busca} mudar={setBusca} resultado={filtrando ? `${textoSkins(achadas.length)} ${alvo ? "com esse nome" : "dessa raridade"}` : `${textoSkins(total)} na coleção`} />
      {porTier.length > 0 && (
        <ul className="raridades" aria-label="Filtrar por raridade">
          {porTier.map((t) => (
            <li key={t.id}>
              <button type="button" aria-pressed={t.id === tier} onClick={() => setTier(t.id === tier ? null : t.id)} style={{ "--raridade": raridades[t.id].cor ?? undefined, "--parte": t.n / maior } as CSSProperties}>
                <span>{raridades[t.id].icone && <img src={raridades[t.id].icone!} alt="" />}{t.nome}</span>
                <strong>{t.n}</strong>
                <span className="barra" />
              </button>
            </li>
          ))}
        </ul>
      )}
      {filtrando ? (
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
