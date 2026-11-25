import "server-only";
import { chamar } from "./supabase";

export type Pedido = {
  id: number;
  criado_em: string;
  status: "pendente" | "rodando" | "feito" | "erro";
  terminado_em: string | null;
  msg: string | null;
};

export const LIMITE_MS = 10 * 60 * 1000;

export async function ultimoPedido(): Promise<Pedido | null> {
  const res = await chamar(
    "pedidos_envio",
    "?select=id,criado_em,status,terminado_em,msg&order=criado_em.desc&limit=1",
  );
  const linhas = (await res.json()) as Pedido[];
  return linhas[0] ?? null;
}

export async function criarPedido(): Promise<void> {
  await chamar("pedidos_envio", "", { method: "POST", body: {}, minimal: true });
}

export function pedidoEmAndamento(p: Pedido | null, agora = Date.now()): boolean {
  if (!p) return false;
  if (p.status !== "pendente" && p.status !== "rodando") return false;
  return agora - Date.parse(p.criado_em) < LIMITE_MS;
}
