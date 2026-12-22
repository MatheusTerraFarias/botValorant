"use client";

import { useRef, useState } from "react";
import type { Variacao } from "@/lib/catalogo";

/** Imagem grande com os níveis e as cores; quem tem vídeo toca ao ser escolhido. */
export function Vitrine({ nome, imagem, niveis, cores }: { nome: string; imagem: string | null; niveis: Variacao[]; cores: Variacao[] }) {
  const [escolhida, setEscolhida] = useState<Variacao | null>(null);
  const palco = useRef<HTMLDivElement>(null);
  const [falhou, setFalhou] = useState<string | null>(null);
  const video = escolhida?.video && escolhida.video !== falhou ? escolhida.video : null;
  const foto = escolhida?.imagem ?? imagem;
  const grupos = [["Níveis", niveis], ["Cores", cores]] as const;
  const escolher = (v: Variacao) => {
    setEscolhida(v.id === escolhida?.id ? null : v);
    palco.current?.scrollIntoView({ block: "nearest", behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth" });
  };
  return (
    <>
      <div className="palco" ref={palco}>
        {video ? <video key={video} src={video} controls autoPlay muted loop playsInline onError={() => setFalhou(video)} aria-label={`Vídeo: ${escolhida!.nome}`} />
          : foto ? <img key={foto} src={foto} alt={escolhida?.nome ?? nome} /> : <p className="fraco">Sem imagem</p>}
      </div>
      {falhou && escolhida?.video === falhou && <p className="fraco" role="status">O vídeo não abriu agora.</p>}
      {grupos.map(([titulo, lista]) => lista.length > 1 && (
        <section key={titulo}>
          <h2>{titulo}</h2>
          <ul className="variacoes">
            {lista.map((v, i) => (
              <li key={v.id}>
                <button type="button" aria-pressed={v.id === escolhida?.id} onClick={() => escolher(v)}>
                  {v.imagem && <img src={v.imagem} alt="" loading="lazy" />}
                  <span>{titulo === "Níveis" ? `Nível ${i + 1}` : (/\((.+)\)/.exec(v.nome)?.[1] ?? (i === 0 ? "Original" : v.nome))}</span>
                  {v.video && <span className="fraco">Tem vídeo</span>}
                </button>
              </li>
            ))}
          </ul>
        </section>
      ))}
    </>
  );
}
