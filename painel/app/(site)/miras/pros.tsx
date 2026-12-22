"use client";

import { useState } from "react";
import type { MiraPro } from "@/lib/miras";
import { Busca } from "../colecao/busca";
import { CartaoMira } from "./cartao";

export function Pros({ pros }: { pros: MiraPro[] }) {
  const [busca, setBusca] = useState(""), [regiao, setRegiao] = useState<string | null>(null);
  const t = busca.trim().toLowerCase();
  const lista = pros.filter((p) => (!regiao || p.regiao === regiao) && (!t || `${p.jogador} ${p.time}`.toLowerCase().includes(t)));
  return (
    <>
      <Busca rotulo="Buscar jogador ou time" valor={busca} mudar={setBusca} resultado={lista.length === 1 ? "1 mira" : `${lista.length} miras`} />
      <div className="modos" role="group" aria-label="Região">
        {[null, ...new Set(pros.map((p) => p.regiao))].map((r) => <button key={r ?? ""} type="button" aria-pressed={r === regiao} onClick={() => setRegiao(r)}>{r ?? "Todas"}</button>)}
      </div>
      {!lista.length && <p className="aviso">Nenhum jogador com esse nome. Tente o time.</p>}
      <ul className="miras">
        {lista.map((p) => <CartaoMira key={p.jogador + p.codigo} nome={p.jogador} detalhe={[p.time, p.fonte].filter(Boolean).join(", ")} codigo={p.codigo} />)}
      </ul>
    </>
  );
}
