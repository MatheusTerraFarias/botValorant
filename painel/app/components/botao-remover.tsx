"use client";

export default function BotaoRemover({
  nome,
  pergunta,
  rotulo = "Remover",
}: {
  nome: string;
  pergunta?: string;
  rotulo?: string;
}) {
  return (
    <button
      type="submit"
      className="btn perigo"
      onClick={(e) => {
        if (!confirm(pergunta ?? `Remover a conta "${nome}"? Isso não pode ser desfeito.`)) {
          e.preventDefault();
        }
      }}
    >
      {rotulo}
    </button>
  );
}
