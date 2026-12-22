"use client";

import Link from "next/link";
import { type CSSProperties, useState } from "react";

type Linha = { nome: string; imagem: string | null; banner: boolean; tenho: number; skins: { id: string; nome: string; arma: string; imagem: string | null; tem: boolean }[] };
const completa = (l: Linha) => l.tenho === l.skins.length;
const FILTROS: [string, (l: Linha) => boolean][] = [["Todas", () => true], ["Faltam 1 ou 2", (l) => !completa(l) && l.skins.length - l.tenho <= 2], ["Completas", completa]];

/** Quanto falta de cada linha de skins (Reaver, Oni…) que a pessoa já começou. */
export function Linhas({ linhas }: { linhas: Linha[] }) {
  const [filtro, setFiltro] = useState(0);
  if (!linhas.length) return <div className="aviso"><p>Você ainda não começou nenhuma linha de skins.</p></div>;
  const vistas = linhas.filter(FILTROS[filtro][1]);
  const completas = linhas.filter(completa).length;
  return (
    <>
      <div className="modos" role="group" aria-label="Filtrar linhas">
        {FILTROS.map(([nome], i) => <button key={nome} type="button" aria-pressed={i === filtro} onClick={() => setFiltro(i)}>{nome}</button>)}
      </div>
      <p className="fraco" role="status">
        {linhas.length === 1 ? "1 linha começada" : `${linhas.length} linhas começadas`}, {completas === 1 ? "1 completa" : `${completas} completas`}
      </p>
      {!vistas.length && <div className="aviso"><p>Nenhuma linha nesse filtro.</p></div>}
      <ul key={filtro} className="linhas surge">
        {vistas.map((l) => (
          <li key={l.nome}>
            <details>
              <summary className={completa(l) ? "linha completa" : "linha"}>
                {l.imagem && <img src={l.imagem} alt="" loading="lazy" className={l.banner ? "linha-arte" : "linha-arte solta"} />}
                <span className="linha-dentro">
                  <strong>{l.nome}</strong>
                  <span>{l.tenho} de {l.skins.length}{completa(l) && ", completa"}</span>
                  <span className="barra" style={{ "--parte": l.tenho / l.skins.length } as CSSProperties} />
                </span>
              </summary>
              <ul className="lista-skins">
                {l.skins.map((s) => (
                  <li key={s.id}>
                    <Link href={`/skin/${s.id}`} prefetch={false} className={s.tem ? "linha-skin" : "linha-skin falta"}>
                      {s.imagem ? <img src={s.imagem} alt="" loading="lazy" /> : <span />}
                      <span><strong>{s.nome}</strong> <span className="fraco">{s.arma}</span></span>
                      <span className={s.tem ? "bom" : "fraco"}>{s.tem ? "Você tem" : "Falta"}</span>
                    </Link>
                  </li>
                ))}
              </ul>
            </details>
          </li>
        ))}
      </ul>
    </>
  );
}
