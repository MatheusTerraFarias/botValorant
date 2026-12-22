"use client";

import { useLayoutEffect, useRef, useSyncExternalStore } from "react";

const DURACAO = 700;
const nada = () => () => {};

/** Texto cujo primeiro número sobe de 0 até o valor ao trocar de aba, como no app. */
export function Contado({ texto }: { texto: string }) {
  const ref = useRef<HTMLSpanElement>(null);
  // Na primeira carga o número já veio pronto do servidor: contar de novo faria piscar.
  const hidratando = useSyncExternalStore(nada, () => false, () => true);
  const pular = useRef(hidratando);
  useLayoutEffect(() => {
    const el = ref.current, m = /\d[\d.]*(,\d+)?/.exec(texto);
    if (!el || !m || pular.current || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const alvo = Number(m[0].replaceAll(".", "").replace(",", "."));
    const casas = m[1] ? m[1].length - 1 : 0;
    let quadro = 0, inicio = 0;
    const passo = (t: number) => {
      inicio ||= t;
      const p = Math.min(1, Math.max(0, (t - inicio) / DURACAO));
      const v = (alvo * (1 - (1 - p) ** 3)).toLocaleString("pt-BR", { minimumFractionDigits: casas, maximumFractionDigits: casas });
      el.textContent = p < 1 ? texto.replace(m[0], v) : texto;
      if (p < 1) quadro = requestAnimationFrame(passo);
    };
    passo(performance.now());
    return () => {
      cancelAnimationFrame(quadro);
      el.textContent = texto;
    };
  }, [texto]);
  return <span ref={ref}>{texto}</span>;
}
