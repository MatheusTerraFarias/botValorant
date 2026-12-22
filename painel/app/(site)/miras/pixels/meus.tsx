"use client";

import { type FormEvent, useState } from "react";
import { type Lado, linkDePixel, pixelsDe } from "@/lib/pixels";
import { useGuardado } from "../../guardado";

export function MeusPixels({ mapa, agente, lado }: { mapa: string; agente: string; lado: Lado }) {
  const [todos, guardar] = useGuardado("havenhub:pixels", pixelsDe);
  const [titulo, setTitulo] = useState(""), [link, setLink] = useState(""), [erro, setErro] = useState("");
  const daqui = todos?.filter((p) => p.mapa === mapa && p.agente === agente && p.lado === lado);
  const limpo = linkDePixel(link);
  const salvar = (e: FormEvent) => {
    e.preventDefault();
    if (!todos || !titulo.trim() || limpo === null) return;
    if (!guardar([{ mapa, agente, lado, titulo: titulo.trim(), link: limpo }, ...todos])) return setErro("Este navegador não deixou guardar o pixel.");
    setTitulo(""); setLink(""); setErro("");
  };
  return (
    <section>
      <h2>Seus pixels</h2>
      <form className="novo-pixel" onSubmit={salvar}>
        <label>Título<input value={titulo} onChange={(e) => setTitulo(e.target.value)} required maxLength={60} autoComplete="off" /></label>
        <label>Link do vídeo (opcional)<input value={link} onChange={(e) => setLink(e.target.value)} inputMode="url" maxLength={500} autoComplete="off" aria-invalid={limpo === null} /></label>
        <button className="botao" disabled={!titulo.trim() || limpo === null}>Guardar</button>
        <p className={limpo === null || erro ? "ruim" : "fraco"} role="status">{erro || (limpo === null ? "O link precisa começar com https://" : "Fica guardado só neste navegador.")}</p>
      </form>
      <ul className="meus-pixels">
        {daqui?.map((p, i) => (
          <li key={p.titulo + p.link + i}>
            {p.link ? <a href={p.link} target="_blank" rel="noopener noreferrer">{p.titulo}</a> : <span>{p.titulo}</span>}
            <button type="button" className="botao-quieto" onClick={() => guardar(todos!.filter((x) => x !== p))} aria-label={`Remover ${p.titulo}`}>Remover</button>
          </li>
        ))}
      </ul>
    </section>
  );
}
