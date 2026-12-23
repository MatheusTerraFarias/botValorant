import "server-only";
import { chamar as chamarSb } from "./supabase";

export type Conta = {
  id: string;
  nome: string;
  ativo: boolean;
  esperando: boolean;
  status: "novo" | "ok" | "expirado" | "erro";
  status_msg: string | null;
  ultimo_envio: string | null;
};

const chamar = (query: string, init: Parameters<typeof chamarSb>[2] = {}) =>
  chamarSb("contas", query, init);

const filtroId = (id: string) => `?id=eq.${encodeURIComponent(id)}`;

export async function listarContas(): Promise<Conta[]> {
  const res = await chamar(
    "?select=id,nome,ativo,esperando,status,status_msg,ultimo_envio&order=criado_em.asc",
  );
  return (await res.json()) as Conta[];
}

export async function adicionarConta(nome: string, ssid: string): Promise<void> {
  await chamar("", { method: "POST", body: { nome, ssid }, minimal: true });
}

export async function trocarCookie(id: string, ssid: string): Promise<void> {
  await chamar(filtroId(id), {
    method: "PATCH",
    body: { ssid, status: "novo", status_msg: null },
    minimal: true,
  });
}

export async function alternarAtivo(id: string, ativo: boolean): Promise<void> {
  await chamar(filtroId(id), { method: "PATCH", body: { ativo, esperando: false }, minimal: true });
}

/** Quem pediu para entrar na Galera e ainda não teve resposta. */
export async function contasEsperando(): Promise<{ id: string; nome: string }[]> {
  return (await chamar("?esperando=eq.true&select=id,nome&order=criado_em.asc")).json();
}

/** Marca o pedido para entrar na Galera; false se já estava marcado ou a conta já entrou. */
export async function pedirEntrada(id: string): Promise<boolean> {
  const res = await chamar(`${filtroId(id)}&ativo=eq.false&esperando=eq.false&select=id`, {
    method: "PATCH",
    body: { esperando: true },
    representation: true,
  });
  return ((await res.json()) as unknown[]).length > 0;
}

/** Aprova ou recusa quem pediu; false se alguém já decidiu (ou ela não existe mais). */
export async function decidirConta(id: string, aprovar: boolean): Promise<boolean> {
  const res = await chamar(`${filtroId(id)}&esperando=eq.true&select=id`, {
    method: "PATCH",
    body: { ativo: aprovar, esperando: false },
    representation: true,
  });
  return ((await res.json()) as unknown[]).length > 0;
}

export async function removerConta(id: string): Promise<void> {
  await chamar(filtroId(id), { method: "DELETE" });
}

export async function inserirContaApp(nome: string, ssid: string, hash: string): Promise<string> {
  const res = await chamar("?select=id", {
    method: "POST",
    body: { nome, ssid, chave_app_hash: hash },
    representation: true,
  });
  const linhas = (await res.json()) as { id: string }[];
  return linhas[0].id;
}

export async function assumirConta(id: string, ssid: string, hash: string): Promise<boolean> {
  const res = await chamar(`${filtroId(id)}&select=id`, {
    method: "PATCH",
    body: { ssid, status: "novo", status_msg: null, chave_app_hash: hash },
    representation: true,
  });
  return ((await res.json()) as unknown[]).length > 0;
}

/** Assume a conta do puuid (ssid e chave novos, status novo; `ativo` não muda). Devolve o nome ou null. */
export async function assumirContaPorPuuid(
  puuid: string,
  ssid: string,
  hash: string,
): Promise<string | null> {
  const res = await chamar(`?puuid=eq.${encodeURIComponent(puuid)}&select=nome`, {
    method: "PATCH",
    body: { ssid, status: "novo", status_msg: null, chave_app_hash: hash },
    representation: true,
  });
  const linhas = (await res.json()) as { nome: string }[];
  return linhas[0]?.nome ?? null;
}

/**
 * Cria a conta do puuid. false se outro pedido criou antes (409 do unique). A conta nasce **inativa**: só entra no
 * grupo (ranking, loja no WhatsApp, dados dos outros) depois que alguém a aprova no app ou a ativa no painel.
 */
export async function inserirContaPuuid(
  nome: string,
  puuid: string,
  ssid: string,
  hash: string,
): Promise<boolean> {
  const res = await chamar("", {
    method: "POST",
    body: { nome, puuid, ssid, status: "novo", ativo: false, chave_app_hash: hash },
    minimal: true,
    aceitar: [409],
  });
  return res.status !== 409;
}

type ContaDaChave = { id: string; nome: string; status: Conta["status"]; ativo: boolean; esperando: boolean; pode_notificar: boolean };

/**
 * A conta de uma chave do app. Cada aparelho tem a sua chave (tabela `chaves_app`, até 5 por conta),
 * então um login novo não derruba os outros.
 */
export async function contaPorChave(hash: string): Promise<ContaDaChave | null> {
  const res = await chamarSb(
    "chaves_app",
    `?hash=eq.${encodeURIComponent(hash)}&select=contas(id,nome,status,ativo,esperando,pode_notificar)`,
  );
  const linhas = (await res.json()) as { contas: ContaDaChave | null }[];
  return linhas[0]?.contas ?? null;
}

/**
 * Reconexão: troca o ssid da conta da chave só se ela for da mesma conta Riot
 * (puuid vazio, que é preenchido aqui, ou igual). Um PATCH só, atômico.
 * "nenhuma" = chave desconhecida ou puuid diferente; "conflito" = o puuid já é de outra linha.
 */
export async function atualizarSsidDaMesmaConta(
  hash: string,
  puuid: string,
  ssid: string,
): Promise<{ tipo: "ok"; nome: string } | { tipo: "nenhuma" } | { tipo: "conflito" }> {
  const dona = await contaPorChave(hash);
  if (!dona) return { tipo: "nenhuma" };
  const p = encodeURIComponent(puuid);
  const res = await chamar(
    `${filtroId(dona.id)}&or=(puuid.is.null,puuid.eq.${p})&select=nome`,
    {
      method: "PATCH",
      body: { ssid, status: "novo", status_msg: null, puuid },
      representation: true,
      aceitar: [409],
    },
  );
  if (res.status === 409) return { tipo: "conflito" };
  const linhas = (await res.json()) as { nome: string }[];
  return linhas[0] ? { tipo: "ok", nome: linhas[0].nome } : { tipo: "nenhuma" };
}

/** Id da conta desse puuid, se ela está na principal ou em alguma galera (as outras entram no site como visita). */
export async function idPorPuuid(puuid: string): Promise<string | null> {
  const res = await chamar(`?puuid=eq.${encodeURIComponent(puuid)}&select=id,ativo,galera_membros(galera_id)`);
  const c = ((await res.json()) as { id: string; ativo: boolean; galera_membros: unknown[] }[])[0];
  return c && (c.ativo || c.galera_membros.length) ? c.id : null;
}

/** O ssid guardado da conta (quem chama já conferiu a sessão dela); só para o servidor falar com a Riot. Nunca vai para a página nem para o log. */
export async function lerSsid(id: string): Promise<string | null> {
  const res = await chamar(`${filtroId(id)}&select=ssid`);
  return ((await res.json()) as { ssid: string }[])[0]?.ssid ?? null;
}
