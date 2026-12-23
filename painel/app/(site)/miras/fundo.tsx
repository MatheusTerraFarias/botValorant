"use client";

import { type ReactNode, useState } from "react";

const FUNDOS = [["campo", "Campo"], ["claro", "Claro"], ["escuro", "Escuro"], ["ceu", "Céu"]] as const;

/** Fundo das prévias: a mesma mira some ou aparece conforme a cor atrás dela. */
export function FundoMira({ children }: { children: ReactNode }) {
  const [fundo, setFundo] = useState<string>("campo");
  return (
    <div data-fundo={fundo}>
      <div className="fundo-mira">
        <span>Fundo da prévia</span>
        <div className="modos" role="group" aria-label="Fundo da prévia">
          {FUNDOS.map(([id, nome]) => <button key={id} type="button" aria-pressed={id === fundo} onClick={() => setFundo(id)}>{nome}</button>)}
        </div>
      </div>
      {children}
    </div>
  );
}
