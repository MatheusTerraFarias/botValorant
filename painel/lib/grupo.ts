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

/** Partida com os campos da 1.8 (nulos nas partidas gravadas antes). */
export type PartidaCompleta = Partida & {
  dano: number | null;
  duracao_ms: number | null;
  temporada: string | null;
  extra: {
    armas: Record<string, { abates: number; rounds: number; roundsGanhos: number }>;
    aliados: string[];
    adversarios: string[];
  } | null;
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
  puuid: string | null;
  nick: string | null;
  card: string | null;
  tier: number | null;
  rr: number | null;
  lojaHoje: string[];
  loginExpirou: boolean;
  /** Acabou de entrar e o bot ainda não buscou os dados. */
  buscando: boolean;
} & Agregados;

type Elo = { conta_id: string; data: string; tier: number | null; rr: number | null; nick: string | null; card: string | null };

const FUSO = "America/Sao_Paulo";
const DIAS_AGREGADOS = 30;
const COLUNAS_PARTIDA =
  "conta_id,match_id,inicio,fila,mapa,agente,venceu,k,d,a,score,rounds,hs_cabeca,hs_total,rr";
const COLUNAS_PARTIDA_COMPLETA = `${COLUNAS_PARTIDA},dano,duracao_ms,temporada,extra`;

/** Data (YYYY-MM-DD) em Brasília. */
export function hojeBrasilia(agora: Date = new Date()): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: FUSO,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(agora);
}

/** Datas em que a loja que vale agora pode estar gravada: ela vira às 21h, então antes disso ainda é a de ontem. */
export function datasDaLoja(agora: Date = new Date()): string[] {
  const viradaMs = 21 * 3_600_000;
  return [...new Set([hojeBrasilia(new Date(agora.getTime() - viradaMs)), hojeBrasilia(agora)])];
}

/** Segunda-feira 00h (Brasília, UTC-3 sem horário de verão) da semana de `agora`. */
export function inicioSemana(agora: Date = new Date()): Date {
  const hoje = hojeBrasilia(agora);
  const meiaNoite = new Date(`${hoje}T00:00:00-03:00`);
  const diaSemana = new Date(`${hoje}T12:00:00Z`).getUTCDay(); // 0 = domingo
  const voltar = (diaSemana + 6) % 7;
  return new Date(meiaNoite.getTime() - voltar * 86_400_000);
}

export function maisFrequente(valores: (string | null)[]): string | null {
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

/** Busca as linhas em páginas (offset+limit) até vir uma página curta ou chegar a `max`. */
async function todasAsPaginas<T>(tabela: string, query: string, pagina: number, max = Infinity): Promise<T[]> {
  const linhas: T[] = [];
  for (let offset = 0; ; offset += pagina) {
    const lote = (await (
      await chamar(tabela, `${query}&limit=${pagina}&offset=${offset}`)
    ).json()) as T[];
    linhas.push(...lote);
    if (lote.length < pagina || linhas.length >= max) return linhas.slice(0, max);
  }
}

/** Ranking/estatísticas de todas as contas ativas do bot; com [so], só dessas contas (uma galera própria). */
export async function grupoDoBot(agora: Date = new Date(), pagina = PAGINA, so?: string[]): Promise<Membro[]> {
  const contas = (await (
    await chamar("contas", `?${so ? `id=in.(${so.map(encodeURIComponent).join(",")})` : "ativo=eq.true"}&select=id,nome,status,puuid`)
  ).json()) as { id: string; nome: string; status: string; puuid: string | null }[];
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
      `?conta_id=${ids}&data=in.(${datasDaLoja(agora).join(",")})&select=conta_id,diaria&order=data.asc`,
    ).then((r) => r.json() as Promise<{ conta_id: string; diaria: { id: string }[] | null }[]>),
  ]);

  const eloPorConta = new Map<string, Elo>();
  for (const e of elos) {
    const atual = eloPorConta.get(e.conta_id);
    if (!atual || e.data > atual.data) eloPorConta.set(e.conta_id, e);
  }
  const partidasPorConta = agrupar(partidas);
  // Da mais velha para a mais nova: no Map, a mais nova fica.
  const lojaPorConta = new Map(lojas.map((l) => [l.conta_id, (l.diaria ?? []).map((i) => i.id)]));
  const semana = inicioSemana(agora);

  return ordenar(
    contas.map((c) => {
      const elo = eloPorConta.get(c.id);
      return {
        id: c.id,
        nome: c.nome,
        puuid: c.puuid ?? null,
        nick: elo?.nick ?? null,
        card: elo?.card ?? null,
        tier: elo?.tier ?? null,
        rr: elo?.rr ?? null,
        ...agregar(partidasPorConta.get(c.id) ?? [], semana),
        lojaHoje: lojaPorConta.get(c.id) ?? [],
        loginExpirou: c.status === "expirado",
        buscando: !elo && !partidasPorConta.has(c.id) && c.status !== "expirado",
      };
    }),
  );
}

/** O último elo, nick e card que o bot guardou da conta. */
export async function ultimoElo(contaId: string): Promise<Pick<Elo, "tier" | "rr" | "nick" | "card"> | null> {
  const r = await chamar("elo_conta", `?conta_id=eq.${encodeURIComponent(contaId)}&select=tier,rr,nick,card&order=data.desc&limit=1`);
  return ((await r.json()) as Elo[])[0] ?? null;
}

const MAX_PARTIDAS_MEMBRO = 1000; // uma página cheia do PostgREST; cabe um ato inteiro de quem joga muito

/**
 * Partidas de `contaId` nos últimos `dias` (até 1000, mais novas primeiro). Só para contas ativas
 * (ou a própria conta de quem pede); senão devolve null.
 */
export async function partidasDoMembro(
  contaId: string,
  quemPede: string,
  dias = DIAS_AGREGADOS,
  agora: Date = new Date(),
  pagina = MAX_PARTIDAS_MEMBRO,
  max = MAX_PARTIDAS_MEMBRO,
): Promise<PartidaCompleta[] | null> {
  const id = encodeURIComponent(contaId);
  if (contaId !== quemPede) {
    const ativa = (await (
      await chamar("contas", `?id=eq.${id}&ativo=eq.true&select=id`)
    ).json()) as unknown[];
    if (ativa.length === 0) return null;
  }
  const desde = new Date(agora.getTime() - dias * 86_400_000).toISOString();
  return todasAsPaginas<PartidaCompleta>(
    "partida_conta",
    `?conta_id=eq.${id}&inicio=gte.${encodeURIComponent(desde)}&select=${COLUNAS_PARTIDA_COMPLETA}` +
      "&order=inicio.desc,match_id.asc",
    pagina,
    max,
  );
}
