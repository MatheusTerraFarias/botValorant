"use client";

import { useCallback, useEffect, useRef, useState } from "react";

type Pedido = { codigo: string; qr: { size: number; desenho: string }; validadeMs: number };
type Estado = { tipo: "carregando" } | { tipo: "pronto"; pedido: Pedido } | { tipo: "vencido" } | { tipo: "erro" } | { tipo: "entrou" };

const PERGUNTAR_MS = 2000;

export function Entrada() {
  const [estado, setEstado] = useState<Estado>({ tipo: "carregando" });
  const pedindo = useRef(false);

  const pedir = useCallback(async () => {
    if (pedindo.current) return; // dois pedidos juntos trocariam o cookie por baixo do QR
    pedindo.current = true;
    setEstado({ tipo: "carregando" });
    try {
      const r = await fetch("/api/site/login", { method: "POST" });
      if (!r.ok) throw new Error();
      setEstado({ tipo: "pronto", pedido: await r.json() });
    } catch {
      setEstado({ tipo: "erro" });
    } finally {
      pedindo.current = false;
    }
  }, []);

  useEffect(() => {
    void pedir();
  }, [pedir]);

  const pedido = estado.tipo === "pronto" ? estado.pedido : null;
  useEffect(() => {
    if (!pedido) return;
    let vivo = true;
    const fim = Date.now() + pedido.validadeMs;
    const laco = setInterval(async () => {
      const entrou = await fetch("/api/site/login")
        .then((r) => r.json())
        .then((j) => j.entrou === true)
        .catch(() => false);
      if (!vivo) return;
      if (entrou) {
        setEstado({ tipo: "entrou" });
        window.location.assign("/");
      } else if (Date.now() > fim) setEstado({ tipo: "vencido" });
    }, PERGUNTAR_MS);
    return () => {
      vivo = false;
      clearInterval(laco);
    };
  }, [pedido]);

  return (
    <section className="qr" aria-live="polite">
      {pedido ? (
        <>
          <svg className="qr-desenho" viewBox={`-3 -3 ${pedido.qr.size + 6} ${pedido.qr.size + 6}`} role="img" aria-label="QR code para entrar">
            <path d={pedido.qr.desenho} shapeRendering="crispEdges" />
          </svg>
          <p className="qr-codigo">{pedido.codigo.slice(0, 4)}-{pedido.codigo.slice(4)}</p>
          <p className="fraco">Vale por 3 minutos.</p>
        </>
      ) : (
        <div className="qr-desenho qr-vazio">
          {estado.tipo === "carregando" && <p>Gerando o código…</p>}
          {estado.tipo === "entrou" && <p>Pronto, abrindo seu perfil…</p>}
          {(estado.tipo === "vencido" || estado.tipo === "erro") && (
            <>
              <p>{estado.tipo === "vencido" ? "O código venceu." : "Não deu para gerar o código."}</p>
              <button className="botao" onClick={() => void pedir()}>Gerar outro código</button>
            </>
          )}
        </div>
      )}
    </section>
  );
}
