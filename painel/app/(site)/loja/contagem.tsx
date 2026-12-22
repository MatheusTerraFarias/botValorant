"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";

const dois = (n: number) => String(n).padStart(2, "0");

/** Quanto falta para a loja trocar; ao zerar, busca a loja nova. */
export function Contagem({ fim }: { fim: number }) {
  const router = useRouter();
  const [falta, setFalta] = useState<number | null>(null);
  useEffect(() => {
    const medir = () => {
      const s = Math.max(0, Math.round((fim - Date.now()) / 1000));
      setFalta(s);
      if (s > 0) return;
      clearInterval(relogio);
      espera = setTimeout(() => router.refresh(), 5000);
    };
    let espera: ReturnType<typeof setTimeout> | undefined;
    const relogio = setInterval(medir, 1000);
    medir();
    return () => {
      clearInterval(relogio);
      clearTimeout(espera);
    };
  }, [fim, router]);
  if (falta === null) return null;
  const d = Math.floor(falta / 86_400);
  return <span className="fraco contagem">Troca em {d > 0 && `${d}d `}{dois(Math.floor((falta % 86_400) / 3600))}:{dois(Math.floor((falta % 3600) / 60))}:{dois(falta % 60)}</span>;
}
