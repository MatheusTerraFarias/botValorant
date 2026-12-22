"use client";

import { useEffect, useRef, useState } from "react";
import type { VideoPixel } from "@/lib/pixels";

/** Miniaturas; o player do YouTube só carrega quando alguém abre um vídeo. */
export function Videos({ videos }: { videos: VideoPixel[] }) {
  const [aberto, setAberto] = useState<VideoPixel | null>(null);
  const janela = useRef<HTMLDialogElement>(null);
  useEffect(() => { if (aberto && !janela.current?.open) janela.current?.showModal(); }, [aberto]);
  if (!videos.length) return <p className="aviso">Ainda não há vídeo escolhido para este agente aqui. A busca abaixo já abre com o mapa e o lado certos.</p>;
  return (
    <>
      <ul className="videos">
        {videos.map((v) => (
          <li key={v.id}>
            <button type="button" onClick={() => setAberto(v)}>
              <span className="video-capa">
                <img src={`https://i.ytimg.com/vi/${v.id}/mqdefault.jpg`} alt="" loading="lazy" referrerPolicy="no-referrer" />
                <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M8 5v14l11-7Z" /></svg>
              </span>
              <strong>{v.titulo}</strong>
              <span className="fraco">{v.canal}{v.curto ? ", vídeo curto" : ""}{v.mapa === "*" ? ", serve em todos os mapas" : ""}</span>
            </button>
          </li>
        ))}
      </ul>
      <dialog ref={janela} className={aberto?.curto ? "player em-pe" : "player"} aria-label={aberto?.titulo} onClose={() => setAberto(null)} onClick={(e) => e.target === e.currentTarget && janela.current?.close()}>
        {aberto && (
          <>
            <iframe src={`https://www.youtube-nocookie.com/embed/${aberto.id}?autoplay=1&playsinline=1&rel=0`} title={aberto.titulo} allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowFullScreen referrerPolicy="strict-origin-when-cross-origin" />
            <div className="player-pe">
              <a href={`https://www.youtube.com/watch?v=${aberto.id}`} target="_blank" rel="noopener noreferrer">Abrir no YouTube</a>
              <button type="button" className="botao-quieto" onClick={() => janela.current?.close()}>Fechar</button>
            </div>
          </>
        )}
      </dialog>
    </>
  );
}
