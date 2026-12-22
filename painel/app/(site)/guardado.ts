"use client";

import { useEffect, useState } from "react";

/** Lista guardada neste navegador; [ler] confere o que veio de lá. null até a primeira leitura. */
export function useGuardado<T>(chave: string, ler: (v: unknown) => T[]): [T[] | null, (nova: T[]) => boolean] {
  const [lista, setLista] = useState<T[] | null>(null);
  useEffect(() => {
    const carregar = () => {
      try { setLista(ler(JSON.parse(localStorage.getItem(chave) ?? "[]"))); } catch { setLista([]); }
    };
    carregar();
    addEventListener("storage", carregar); // outra aba do navegador mudou
    return () => removeEventListener("storage", carregar);
  }, [chave, ler]);
  return [lista, (nova) => {
    setLista(nova);
    try { localStorage.setItem(chave, JSON.stringify(nova)); return true; } catch { return false; }
  }];
}
