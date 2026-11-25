"use client";

export default function BotaoRemover({ nome }: { nome: string }) {
  return (
    <button
      type="submit"
      className="btn perigo"
      onClick={(e) => {
        if (!confirm(`Remover a conta "${nome}"? Isso não pode ser desfeito.`)) {
          e.preventDefault();
        }
      }}
    >
      Remover
    </button>
  );
}
