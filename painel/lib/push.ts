import "server-only";
import { chamar } from "./supabase";

/** Guarda (ou atualiza) o token de notificação de um celular, ligado à conta. */
export async function registrarDispositivo(token: string, contaId: string): Promise<void> {
  await chamar("dispositivos", "?on_conflict=token", {
    method: "POST",
    body: { token, conta_id: contaId, atualizado_em: new Date().toISOString() },
    minimal: true,
    mesclar: true,
  });
}

/** Cria o pedido de aviso que o bot vai empurrar (processa a cada minuto): "atualizacao" para todos, "conta_nova" só para quem administra. */
export async function criarPedidoPush(tipo: "atualizacao" | "conta_nova", contaId: string | null): Promise<void> {
  await chamar("pedidos_push", "", { method: "POST", body: { tipo, conta_id: contaId }, minimal: true });
}

/** Já existe um pedido desse tipo criado nos últimos [segundos]? Evita apertar o botão várias vezes seguidas. */
export async function pedidoPushRecente(tipo: "atualizacao", segundos: number): Promise<boolean> {
  const desde = new Date(Date.now() - segundos * 1000).toISOString();
  const res = await chamar(
    "pedidos_push",
    `?tipo=eq.${tipo}&criado_em=gt.${encodeURIComponent(desde)}&select=id&limit=1`,
  );
  return ((await res.json()) as unknown[]).length > 0;
}
