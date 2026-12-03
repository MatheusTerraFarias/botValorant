import "server-only";
import { chamar } from "./supabase";

export type Partida = {
  conta_id: string;
  match_id: string;
  inicio: string | null;
  fila: string | null;
  mapa: string | null;
  agente: string | null;
  venceu: boolean | null;
  k: number | null;
  d: number | null;
  a: number | null;
  score: number | null;
  rounds: number | null;
  hs_cabeca: number | null;
  hs_total: number | null;
  rr: number | null;
};

export type Agregados = {
  kd: number | null;
  hs: number | null;
  vitorias: number | null;
  agenteTop: string | null;
  mapaTop: string | null;
  rrSemana: number;
  partidasSemana: number;
};

export type Membro = {
  id: string;
  nome: string;
  nick: string | null;
  card: string | null;
  tier: number | null;
  rr: number | null;
  lojaHoje: string[];
  loginExpirou: boolean;
} & Agregados;

type Elo = { conta_id: string; data: string; tier: number | null; rr: number | null; nick: string | null; card: string | null };

const FUSO = "America/Sao_Paulo";
const DIAS_AGREGADOS = 30;
const COLUNAS_PARTIDA =
  "conta_id,match_id,inicio,fila,mapa,agente,venceu,k,d,a,score,rounds,hs_cabeca,hs_total,rr";

/** Data (YYYY-MM-DD) em Brasília. */
export function hojeBrasilia(agora: Date = new Date()): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: FUSO,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(agora);
}

/** Segunda-feira 00h (Brasília, UTC-3 sem horário de verão) da semana de `agora`. */
export function inicioSemana(agora: Date = new Date()): Date {
  const hoje = hojeBrasilia(agora);
  const meiaNoite = new Date(`${hoje}T00:00:00-03:00`);
  const diaSemana = new Date(`${hoje}T12:00:00Z`).getUTCDay(); // 0 = domingo
  const voltar = (diaSemana + 6) % 7;
  return new Date(meiaNoite.getTime() - voltar * 86_400_000);
}

function maisFrequente(valores: (string | null)[]): string | null {
  const contagem = new Map<string, number>();
  let top: string | null = null;
  let topN = 0;
  for (const v of valores) {
    if (!v) continue;
    const n = (contagem.get(v) ?? 0) + 1;
    contagem.set(v, n);
    if (n > topN) {
      top = v;
      topN = n;
    }
  }
  return top;
}

export function agregar(partidas: Partida[], desdeSemana: Date): Agregados {
  let k = 0;
  let d = 0;
  let cabeca = 0;
  let total = 0;
  let vitorias = 0;
  let decididas = 0;
  let rrSemana = 0;
  let partidasSemana = 0;
  for (const p of partidas) {
    k += p.k ?? 0;
    d += p.d ?? 0;
    cabeca += p.hs_cabeca ?? 0;
    total += p.hs_total ?? 0;
    if (p.venceu !== null) {
      decididas++;
      if (p.venceu) vitorias++;
    }
    if (p.inicio && new Date(p.inicio).getTime() >= desdeSemana.getTime()) {
      partidasSemana++;
      if (p.fila === "competitive") rrSemana += p.rr ?? 0;
    }
  }
  return {
    kd: partidas.length ? Math.round((k / Math.max(d, 1)) * 100) / 100 : null,
    hs: total > 0 ? Math.round((cabeca * 100) / total) : null,
    vitorias: decididas > 0 ? Math.round((vitorias * 100) / decididas) : null,
    agenteTop: maisFrequente(partidas.map((p) => p.agente)),
    mapaTop: maisFrequente(partidas.map((p) => p.mapa)),
    rrSemana,
    partidasSemana,
  };
}

function desc(a: number | null, b: number | null): number {
  if (a === null && b === null) return 0;
  if (a === null) return 1;
  if (b === null) return -1;
  return b - a;
}

/** Tier desc, rr desc; nulos no fim. */
export function ordenar<T extends { tier: number | null; rr: number | null }>(membros: T[]): T[] {
  return [...membros].sort((a, b) => desc(a.tier, b.tier) || desc(a.rr, b.rr));
}

function agrupar<T extends { conta_id: string }>(linhas: T[]): Map<string, T[]> {
  const mapa = new Map<string, T[]>();
  for (const l of linhas) {
    const lista = mapa.get(l.conta_id);
    if (lista) lista.push(l);
    else mapa.set(l.conta_id, [l]);
  }
  return mapa;
}

const DIAS_ELO = 7;
const PAGINA = 1000; // limite padrão de linhas do PostgREST

/** Busca todas as linhas em páginas (offset+limit) até vir uma página curta. */
async function todasAsPaginas<T>(tabela: string, query: string, pagina: number): Promise<T[]> {
  const linhas: T[] = [];
  for (let offset = 0; ; offset += pagina) {
    const lote = (await (
      await chamar(tabela, `${query}&limit=${pagina}&offset=${offset}`)
    ).json()) as T[];
    linhas.push(...lote);
    if (lote.length < pagina) return linhas;
  }
}

/** Ranking/estatísticas de todas as contas ativas do bot. */
export async function grupoDoBot(agora: Date = new Date(), pagina = PAGINA): Promise<Membro[]> {
  const contas = (await (
    await chamar("contas", "?ativo=eq.true&select=id,nome,status")
  ).json()) as { id: string; nome: string; status: string }[];
  if (contas.length === 0) return [];

  const ids = `in.(${contas.map((c) => encodeURIComponent(c.id)).join(",")})`;
  const desde = new Date(agora.getTime() - DIAS_AGREGADOS * 86_400_000).toISOString();
  const eloDesde = hojeBrasilia(new Date(agora.getTime() - DIAS_ELO * 86_400_000));
  const [elos, partidas, lojas] = await Promise.all([
    todasAsPaginas<Elo>(
      "elo_conta",
      `?conta_id=${ids}&data=gte.${eloDesde}&select=conta_id,data,tier,rr,nick,card&order=data.desc,conta_id.asc`,
      pagina,
    ),
    todasAsPaginas<Partida>(
      "partida_conta",
      `?conta_id=${ids}&inicio=gte.${encodeURIComponent(desde)}&select=${COLUNAS_PARTIDA}` +
        "&order=inicio.desc,conta_id.asc,match_id.asc",
      pagina,
    ),
    chamar(
      "historico_loja",
      `?conta_id=${ids}&data=eq.${hojeBrasilia(agora)}&select=conta_id,diaria`,
    ).then((r) => r.json() as Promise<{ conta_id: string; diaria: { id: string }[] | null }[]>),
  ]);

  const eloPorConta = new Map<string, Elo>();
  for (const e of elos) {
    const atual = eloPorConta.get(e.conta_id);
    if (!atual || e.data > atual.data) eloPorConta.set(e.conta_id, e);
  }
  const partidasPorConta = agrupar(partidas);
  const lojaPorConta = new Map(lojas.map((l) => [l.conta_id, (l.diaria ?? []).map((i) => i.id)]));
  const semana = inicioSemana(agora);

  return ordenar(
    contas.map((c) => {
      const elo = eloPorConta.get(c.id);
      return {
        id: c.id,
        nome: c.nome,
        nick: elo?.nick ?? null,
        card: elo?.card ?? null,
        tier: elo?.tier ?? null,
        rr: elo?.rr ?? null,
        ...agregar(partidasPorConta.get(c.id) ?? [], semana),
        lojaHoje: lojaPorConta.get(c.id) ?? [],
        loginExpirou: c.status === "expirado",
      };
    }),
  );
}

/**
 * Últimas 20 partidas de `contaId`. Só para contas ativas (ou a própria conta de quem pede);
 * senão devolve null.
 */
export async function partidasDoMembro(contaId: string, quemPede: string): Promise<Partida[] | null> {
  const id = encodeURIComponent(contaId);
  if (contaId !== quemPede) {
    const ativa = (await (
      await chamar("contas", `?id=eq.${id}&ativo=eq.true&select=id`)
    ).json()) as unknown[];
    if (ativa.length === 0) return null;
  }
  const res = await chamar(
    "partida_conta",
    `?conta_id=eq.${id}&select=${COLUNAS_PARTIDA}&order=inicio.desc&limit=20`,
  );
  return (await res.json()) as Partida[];
}
