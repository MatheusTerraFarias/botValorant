"use client";

import { useEffect, useRef, useState } from "react";
import { desenho, lerMira } from "@/lib/miras";

/** Prévia aproximada, no tamanho relativo do jogo. */
export function Previa({ codigo, nome }: { codigo: string; nome: string }) {
  const mira = lerMira(codigo);
  if (!mira) return null;
  const s = mira.principal, cor = `#${s.cor.slice(0, 6)}`, alfa = parseInt(s.cor.slice(6), 16) / 255, e = s.contorno ? s.espessuraContorno : 0;
  return (
    <svg className="previa" viewBox="-36 -20 72 40" role="img" aria-label={`Prévia da mira ${nome}`} shapeRendering="crispEdges">
      {desenho(s).map((r, i) => (
        <g key={i}>
          {e > 0 && <rect className="previa-contorno" x={r.x - e} y={r.y - e} width={r.l + 2 * e} height={r.a + 2 * e} opacity={s.opacidadeContorno} />}
          <rect x={r.x} y={r.y} width={r.l} height={r.a} fill={cor} opacity={r.opacidade * alfa} />
        </g>
      ))}
    </svg>
  );
}

export function CartaoMira({ nome, detalhe, codigo, remover }: { nome: string; detalhe?: string; codigo: string; remover?: () => void }) {
  const [estado, setEstado] = useState<"" | "copiado" | "falhou">("");
  const relogio = useRef<ReturnType<typeof setTimeout>>(undefined);
  useEffect(() => () => clearTimeout(relogio.current), []);
  const copiar = async () => {
    try { await navigator.clipboard.writeText(codigo); setEstado("copiado"); } catch { setEstado("falhou"); }
    clearTimeout(relogio.current);
    relogio.current = setTimeout(() => setEstado(""), 2500);
  };
  return (
    <li className="mira">
      <Previa codigo={codigo} nome={nome} />
      <div className="mira-texto">
        <strong>{nome}</strong>
        {detalhe && <span className="fraco">{detalhe}</span>}
        {lerMira(codigo)?.ads && <span className="fraco">Muda ao mirar</span>}
        {estado === "falhou" && <input readOnly value={codigo} aria-label="Copie o código daqui" onFocus={(e) => e.target.select()} />}
        <div className="mira-acoes">
          <button type="button" className={estado === "copiado" ? "botao copiado" : "botao"} onClick={copiar} aria-label={`Copiar a mira ${nome}`}>{estado === "copiado" ? "Copiado" : "Copiar código"}</button>
          {remover && <button type="button" className="botao-quieto" onClick={remover} aria-label={`Remover a mira ${nome}`}>Remover</button>}
        </div>
        <span className="so-leitor" role="status">{estado === "copiado" ? "Código copiado" : estado === "falhou" ? "Não deu para copiar sozinho; copie o código do campo" : ""}</span>
      </div>
    </li>
  );
}
