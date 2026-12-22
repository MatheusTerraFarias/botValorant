"use client";

import Link from "next/link";
import { type ReactNode, useLayoutEffect, useRef, useState } from "react";

export type Aba = { id: string; nome: string; href: string; icone?: ReactNode };

/** Navegação que responde na hora do clique: a marca desliza para a aba nova enquanto a página busca os dados. */
export function Abas({ itens, atual, rotulo, classe = "abas", rolar = false }: { itens: Aba[]; atual?: string; rotulo: string; classe?: string; rolar?: boolean }) {
  const nav = useRef<HTMLElement>(null);
  const [clicada, setClicada] = useState<{ de?: string; para: string } | null>(null);
  // O clique só vale enquanto a página que o recebeu ainda está na tela.
  const alvo = clicada && clicada.de === atual ? clicada.para : atual;

  useLayoutEffect(() => {
    const n = nav.current, a = n?.querySelector<HTMLElement>("a[data-alvo]");
    if (!n || !a) return;
    const medir = () => {
      n.style.setProperty("--x", `${a.offsetLeft}px`);
      n.style.setProperty("--w", `${a.offsetWidth / 100}`);
    };
    medir();
    // Aba fora da tela no celular: traz para dentro sem mexer na rolagem da página.
    if (a.offsetLeft < n.scrollLeft || a.offsetLeft + a.offsetWidth > n.scrollLeft + n.clientWidth) n.scrollLeft = a.offsetLeft - 24;
    const olho = new ResizeObserver(medir);
    olho.observe(a);
    // A marca nasce no lugar; só desliza nas trocas seguintes.
    const quadro = requestAnimationFrame(() => { n.dataset.pronto = ""; });
    return () => { olho.disconnect(); cancelAnimationFrame(quadro); };
  }, [alvo]);

  return (
    <nav ref={nav} className={classe} aria-label={rotulo} data-indo={alvo !== atual || undefined}>
      {itens.map((i) => (
        <Link key={i.id} href={i.href} scroll={rolar} aria-current={i.id === atual ? "page" : undefined} data-alvo={i.id === alvo || undefined}
          onNavigate={() => setClicada({ de: atual, para: i.id })}>{i.icone}{i.nome}</Link>
      ))}
      {alvo !== undefined && <span className="marca-aba" aria-hidden="true" />}
    </nav>
  );
}
