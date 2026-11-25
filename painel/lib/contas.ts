import "server-only";

export type Conta = {
  id: string;
  nome: string;
  ativo: boolean;
  status: "novo" | "ok" | "expirado" | "erro";
  status_msg: string | null;
  ultimo_envio: string | null;
};

function cfg() {
  const url = process.env.SUPABASE_URL?.replace(/\/+$/, "");
  const key = process.env.SUPABASE_KEY;
  if (!url || !key) {
    throw new Error("SUPABASE_URL e SUPABASE_KEY precisam estar configuradas.");
  }
  return { base: `${url}/rest/v1/contas`, key };
}

async function chamar(
  query: string,
  init: { method?: string; body?: unknown; minimal?: boolean } = {},
): Promise<Response> {
  const { base, key } = cfg();
  const headers: Record<string, string> = {
    apikey: key,
    Authorization: `Bearer ${key}`,
  };
  if (init.body !== undefined) headers["Content-Type"] = "application/json";
  if (init.minimal) headers.Prefer = "return=minimal";
  const res = await fetch(`${base}${query}`, {
    method: init.method ?? "GET",
    headers,
    body: init.body === undefined ? undefined : JSON.stringify(init.body),
    cache: "no-store",
  });
  if (!res.ok) {
    throw new Error(`Supabase respondeu ${res.status} (${init.method ?? "GET"} contas)`);
  }
  return res;
}

const filtroId = (id: string) => `?id=eq.${encodeURIComponent(id)}`;

export async function listarContas(): Promise<Conta[]> {
  const res = await chamar(
    "?select=id,nome,ativo,status,status_msg,ultimo_envio&order=criado_em.asc",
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
  await chamar(filtroId(id), { method: "PATCH", body: { ativo }, minimal: true });
}

export async function removerConta(id: string): Promise<void> {
  await chamar(filtroId(id), { method: "DELETE" });
}
