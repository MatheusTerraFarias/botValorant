"use client";

import { useState } from "react";

export function EntrarComRiot({ login }: { login: string }) {
  const [erro, setErro] = useState("");
  const [enviando, setEnviando] = useState(false);

  async function entrar(ev: React.FormEvent<HTMLFormElement>) {
    ev.preventDefault();
    setErro("");
    setEnviando(true);
    try {
      const link = new FormData(ev.currentTarget).get("link");
      const r = await fetch("/api/site/riot", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ link }) });
      if (r.ok) return window.location.assign("/");
      setErro((await r.json().catch(() => null))?.erro ?? "Não deu para entrar agora. Tente de novo.");
    } catch {
      setErro("Sem conexão. Tente de novo.");
    }
    setEnviando(false);
  }

  return (
    <section className="riot">
      <h2>Sem o app? Entre com a conta Riot</h2>
      <ol>
        <li><a href={login} target="_blank" rel="noopener noreferrer">Abra o login da Riot</a> e entre na sua conta. A senha fica só com a Riot.</li>
        <li>Vai aparecer uma página de erro 404. É assim mesmo.</li>
        <li>Copie o endereço inteiro dessa página e cole aqui.</li>
      </ol>
      <form onSubmit={entrar}>
        <label htmlFor="link">Endereço da página</label>
        <div className="campo">
          <input id="link" name="link" required autoComplete="off" spellCheck={false} placeholder="https://playvalorant.com/…" aria-describedby="link-aviso" />
          <button className="botao" disabled={enviando}>{enviando ? "Entrando…" : "Entrar"}</button>
        </div>
        <p id="link-aviso" className="fraco">Não mande esse endereço para ninguém: por 1 hora, ele dá acesso à sua conta.</p>
        {erro && <p className="ruim" role="alert">{erro}</p>}
      </form>
    </section>
  );
}
