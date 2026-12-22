"use client";

export function Busca({ rotulo, valor, mudar, resultado }: { rotulo: string; valor: string; mudar: (v: string) => void; resultado: string }) {
  return (
    <div className="busca">
      <label htmlFor="busca">{rotulo}</label>
      <input id="busca" type="search" autoComplete="off" value={valor} onChange={(e) => mudar(e.target.value)} />
      <p className="fraco" role="status">{resultado}</p>
    </div>
  );
}
