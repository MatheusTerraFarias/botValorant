"use client";

export default function Erro({ reset }: { error: Error; reset: () => void }) {
  return (
    <main className="conteudo">
      <div className="aviso" role="alert">
        <p>Não deu para carregar a página agora.</p>
        <button className="botao" onClick={reset}>Tentar de novo</button>
      </div>
    </main>
  );
}
