/* Ícones das páginas, de traço, 24x24. */
const DESENHOS = {
  perfil: "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM4 20.5c.6-3.6 3.8-5.5 8-5.5s7.4 1.9 8 5.5",
  loja: "M4 10v10h16V10M3 9l1.8-5h14.4L21 9c0 1.7-1.3 3-3 3s-3-1.3-3-3c0 1.7-1.3 3-3 3s-3-1.3-3-3c0 1.7-1.3 3-3 3S3 10.7 3 9ZM9.5 20v-4.5h5V20",
  colecao: "M4 4h7v7H4ZM13 4h7v7h-7ZM4 13h7v7H4ZM13 13h7v7h-7Z",
  galera: "M9 11a3.3 3.3 0 1 0 0-6.6A3.3 3.3 0 0 0 9 11ZM2.5 19c.5-3 3-4.7 6.5-4.7s6 1.7 6.5 4.7M16 4.8a3.2 3.2 0 0 1 0 6M18 14.7c2 .6 3.2 2.1 3.5 4.3",
  miras: "M12 18.5a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13ZM12 2v6M12 16v6M2 12h6M16 12h6",
  jogadores: "M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13ZM15.3 15.3 20.5 20.5",
  sair: "M10 4H5v16h5M15 8l4 4-4 4M19 12H9.5",
} as const;
export type NomeIcone = keyof typeof DESENHOS;

export function Icone({ nome }: { nome: NomeIcone }) {
  return (
    <svg className="icone" viewBox="0 0 24 24" aria-hidden="true"><path d={DESENHOS[nome]} /></svg>
  );
}
