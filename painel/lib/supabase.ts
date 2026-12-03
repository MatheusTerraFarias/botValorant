import "server-only";

export async function chamar(
  tabela: string,
  query: string,
  init: {
    method?: string;
    body?: unknown;
    minimal?: boolean;
    representation?: boolean;
    /** Status de erro que quem chama trata (ex.: 409 de unique). */
    aceitar?: number[];
  } = {},
): Promise<Response> {
  const url = process.env.SUPABASE_URL?.replace(/\/+$/, "");
  const key = process.env.SUPABASE_KEY;
  if (!url || !key) {
    throw new Error("SUPABASE_URL e SUPABASE_KEY precisam estar configuradas.");
  }
  const headers: Record<string, string> = {
    apikey: key,
    Authorization: `Bearer ${key}`,
  };
  if (init.body !== undefined) headers["Content-Type"] = "application/json";
  if (init.minimal) headers.Prefer = "return=minimal";
  if (init.representation) headers.Prefer = "return=representation";
  const res = await fetch(`${url}/rest/v1/${tabela}${query}`, {
    method: init.method ?? "GET",
    headers,
    body: init.body === undefined ? undefined : JSON.stringify(init.body),
    cache: "no-store",
  });
  if (!res.ok && !init.aceitar?.includes(res.status)) {
    throw new Error(`Supabase respondeu ${res.status} (${init.method ?? "GET"} ${tabela})`);
  }
  return res;
}
