import "server-only";
import { chamar } from "./supabase";

export type ItemDiaria = { id: string; preco: number };
export type ItemMercado = { id: string; preco: number; preco_original: number; desconto: number };
export type ItemAcessorio = { id: string; tipo: string; preco: number };

export type DiaHistorico = {
  data: string;
  diaria: ItemDiaria[];
  mercado: ItemMercado[] | null;
  acessorios: ItemAcessorio[] | null;
};

/** Lojas gravadas pelo bot para a conta, do dia mais recente ao mais antigo. */
export async function historicoDaConta(contaId: string, dias = 365): Promise<DiaHistorico[]> {
  const res = await chamar(
    "historico_loja",
    `?conta_id=eq.${encodeURIComponent(contaId)}&select=data,diaria,mercado,acessorios&order=data.desc&limit=${dias}`,
  );
  return (await res.json()) as DiaHistorico[];
}
