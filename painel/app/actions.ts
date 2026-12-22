"use server";

import { cookies, headers } from "next/headers";
import { redirect } from "next/navigation";
import { revalidatePath } from "next/cache";
import {
  NOME_COOKIE,
  VALIDADE_MS,
  configuracaoOk,
  criarToken,
  senhaCorreta,
} from "@/lib/sessao";
import { ipDentroDoLimite } from "@/lib/limite";
import { normalizarSsid } from "@/lib/ssid";
import { exigirSessao } from "@/lib/exigir-sessao";
import {
  adicionarConta,
  alternarAtivo,
  listarContas,
  removerConta,
  trocarCookie,
} from "@/lib/contas";
import { apagarConvite, criarConvite, normalizarCodigo } from "@/lib/convites";
import { criarPedido, pedidoEmAndamento, ultimoPedido } from "@/lib/pedidos";

function texto(fd: FormData, campo: string): string {
  const v = fd.get(campo);
  return typeof v === "string" ? v.trim() : "";
}

export async function entrar(formData: FormData): Promise<void> {
  const senha = process.env.PAINEL_SENHA;
  const segredo = process.env.PAINEL_SEGREDO;
  const v = formData.get("senha");
  const tentativa = typeof v === "string" ? v : "";
  if (!configuracaoOk(senha, segredo)) {
    console.error(
      "Painel mal configurado: defina PAINEL_SENHA e PAINEL_SEGREDO (>= 32 caracteres).",
    );
    redirect("/admin/login?erro=1");
  }
  // Conta antes de conferir: quem passou do limite não descobre nem se acertou.
  if (!(await ipDentroDoLimite(await headers(), "admin", 5, 900))) redirect("/admin/login?erro=2");
  if (!senhaCorreta(tentativa, senha as string)) {
    redirect("/admin/login?erro=1");
  }
  const jar = await cookies();
  jar.set(NOME_COOKIE, criarToken(segredo as string), {
    httpOnly: true,
    secure: process.env.NODE_ENV === "production",
    sameSite: "lax",
    path: "/",
    maxAge: VALIDADE_MS / 1000,
  });
  redirect("/admin");
}

export async function sair(): Promise<void> {
  const jar = await cookies();
  jar.delete(NOME_COOKIE);
  redirect("/admin/login");
}

export async function adicionar(formData: FormData): Promise<void> {
  await exigirSessao();
  const nome = texto(formData, "nome");
  const ssid = normalizarSsid(texto(formData, "ssid"));
  if (!nome || !ssid) return;
  await adicionarConta(nome, ssid);
  revalidatePath("/admin");
}

export async function trocar(formData: FormData): Promise<void> {
  await exigirSessao();
  const id = texto(formData, "id");
  const ssid = normalizarSsid(texto(formData, "ssid"));
  if (!id || !ssid) return;
  await trocarCookie(id, ssid);
  revalidatePath("/admin");
}

export async function alternar(formData: FormData): Promise<void> {
  await exigirSessao();
  const id = texto(formData, "id");
  if (!id) return;
  await alternarAtivo(id, texto(formData, "ativo") === "true");
  revalidatePath("/admin");
}

export async function remover(formData: FormData): Promise<void> {
  await exigirSessao();
  const id = texto(formData, "id");
  if (!id) return;
  await removerConta(id);
  revalidatePath("/admin");
}

export async function enviarAgora(): Promise<void> {
  await exigirSessao();
  if (!pedidoEmAndamento(await ultimoPedido())) await criarPedido();
  revalidatePath("/admin");
}

export async function gerarConvite(formData: FormData): Promise<void> {
  await exigirSessao();
  let nome: string;
  let contaId: string | null = null;
  if (texto(formData, "tipo") === "existente") {
    const id = texto(formData, "conta_id");
    const conta = id ? (await listarContas()).find((c) => c.id === id) : undefined;
    if (!conta) return;
    nome = conta.nome;
    contaId = conta.id;
  } else {
    nome = texto(formData, "nome");
    if (!nome) return;
  }
  const codigo = await criarConvite(nome, contaId);
  revalidatePath("/admin");
  redirect(`/admin?convite=${codigo}`);
}

export async function apagarConviteAction(formData: FormData): Promise<void> {
  await exigirSessao();
  const codigo = normalizarCodigo(texto(formData, "codigo"));
  if (!codigo) return;
  await apagarConvite(codigo);
  revalidatePath("/admin");
}
