import { type J, lista, num, obj, txt } from "./json";
import { type Momento, parseReplay } from "./replay";
import type { AgenteInfo, MapaInfo } from "../catalogo";

export type UsoArma = { abates: number; rounds: number; roundsGanhos: number };

/** Uma partida sua para as estatísticas (mesmos campos de PartidaStat.kt); null = sem dado, nunca zero. */
export type PartidaStat = {
  id: string;
  inicio: number | null;
  fila: string;
  mapa: string | null;
  agente: string | null;
  venceu: boolean | null;
  k: number;
  d: number;
  a: number;
  tirosCabeca: number;
  tirosTotal: number;
  rr: number | null;
  rounds: number | null;
  dano: number | null;
  duracaoMs: number | null;
  temporada: string | null;
  score: number | null;
  armas: Record<string, UsoArma> | null;
  aliados: string[] | null;
  adversarios: string[] | null;
  card: string | null;
  /** "13–9" do seu lado; "" sem rodadas; null = o servidor não guarda. */
  placar: string | null;
};

export type Jogador = {
  puuid: string;
  nome: string;
  tag: string;
  agente: string;
  icone: string | null;
  k: number;
  d: number;
  a: number;
  acs: number;
  hs: number | null;
  /** Elo na hora da partida; 0 = sem elo, ou o modo não informa. */
  tier: number;
  time: string;
  voce: boolean;
};
export type Round = { numero: number; seu: boolean; fim: string; atacando: boolean | null };
export type Placar = {
  stat: PartidaStat;
  mapa: string;
  splash: string | null;
  meuTime: string | null;
  jogadores: Jogador[];
  rounds: Round[];
  /** Replay no mapa; null = modo sem rounds, mapa sem escala ou jogador fora da partida. */
  replay: { imagem: string; rounds: Momento[][] } | null;
};

const MODOS: Record<string, string> = {
  competitive: "Competitivo",
  unrated: "Sem classificação",
  swiftplay: "Frenético",
  spikerush: "Disputa da Spike",
  deathmatch: "Mata-mata",
  ggteam: "Escalada",
  hurm: "Mata-mata em equipe",
  "": "Personalizado",
};
export const nomeModo = (fila: string) => MODOS[fila.toLowerCase()] ?? fila;

const FIM_ROUND: Record<string, string> = {
  elimination: "Eliminação",
  "bomb detonated": "Spike explodiu",
  detonate: "Spike explodiu",
  "bomb defused": "Spike desarmada",
  defuse: "Spike desarmada",
  surrendered: "Rendição",
};

export const pct = (parte: number, total: number): number | null =>
  total <= 0 ? null : Math.round((100 * parte) / total);

const minusc = (o: J, k: string) => txt(o, k)?.toLowerCase() ?? "";
const soma = <T>(xs: T[], f: (x: T) => number) => xs.reduce((s, x) => s + f(x), 0);

export type Ficha = { puuid: string; card: string | null; tier: number };

/** Card e elo que cada jogador usava na partida. */
export const parseFichas = (json: J): Ficha[] =>
  lista(json, "players").flatMap((p) => {
    const puuid = minusc(p, "subject");
    return puuid ? [{ puuid, card: minusc(p, "playerCard") || null, tier: num(p, "competitiveTier") ?? 0 }] : [];
  });

/** `match-details/v1/matches/{id}` do ponto de vista de [puuid] (regras de Partidas.kt). */
export function parsePartida(
  json: J,
  puuid: string,
  mapas: Record<string, MapaInfo>,
  agentes: Record<string, AgenteInfo>,
): Placar {
  const eu = puuid.toLowerCase();
  const info = obj(json, "matchInfo");
  const caminho = txt(info, "mapId") ?? "";
  const infoMapa = mapas[caminho.toLowerCase()];
  const players = lista(json, "players");
  const jogador = players.find((p) => minusc(p, "subject") === eu) ?? null;
  const times = lista(json, "teams");
  const meuTime = txt(jogador, "teamId");
  const time = meuTime === null ? undefined : times.find((t) => txt(t, "teamId") === meuTime);
  const resultados = lista(json, "roundResults");
  const rounds = Math.max(0, ...times.map((t) => num(t, "roundsPlayed") ?? 0)) || resultados.length;

  let placar = "";
  if (time && times.some((t) => (num(t, "roundsWon") ?? 0) > 0)) {
    const deles = times.filter((t) => t !== time).map((t) => num(t, "roundsWon")).filter((n) => n !== null);
    const meus = num(time, "roundsWon") ?? 0;
    placar = deles.length ? `${meus}–${Math.max(...deles)}` : `${meus}`;
  }

  const tiros = new Map<string, { cabeca: number; total: number; dano: number }>();
  const armas: Record<string, UsoArma> = {};
  const arma = (id: string) => (armas[id.toLowerCase()] ??= { abates: 0, rounds: 0, roundsGanhos: 0 });
  for (const r of resultados) {
    for (const st of lista(r, "playerStats")) {
      const quem = minusc(st, "subject");
      const t = tiros.get(quem) ?? { cabeca: 0, total: 0, dano: 0 };
      for (const d of lista(st, "damage")) {
        const h = num(d, "headshots") ?? 0;
        t.cabeca += h;
        t.total += h + (num(d, "bodyshots") ?? 0) + (num(d, "legshots") ?? 0);
        t.dano += num(d, "damage") ?? 0;
      }
      tiros.set(quem, t);
      const usada = txt(obj(st, "economy"), "weapon");
      if (quem === eu && usada) {
        const u = arma(usada);
        u.rounds++;
        if (meuTime !== null && txt(r, "winningTeam") === meuTime) u.roundsGanhos++;
      }
    }
  }
  const abates = Array.isArray(json.kills)
    ? lista(json, "kills")
    : resultados.flatMap((r) => lista(r, "playerStats").flatMap((s) => lista(s, "kills")));
  for (const k of abates) {
    const fim = obj(k, "finishingDamage");
    const item = txt(fim, "damageItem");
    if (minusc(k, "killer") === eu && txt(fim, "damageType") === "Weapon" && item) arma(item).abates++;
  }

  const jogadores = players.map((p): Jogador => {
    const ag = agentes[minusc(p, "characterId")];
    const s = obj(p, "stats");
    const t = tiros.get(minusc(p, "subject"));
    return {
      puuid: minusc(p, "subject"),
      nome: txt(p, "gameName")?.trim() ?? "",
      tag: txt(p, "tagLine")?.trim() ?? "",
      agente: ag?.nome || "Agente",
      icone: ag?.icone ?? null,
      k: num(s, "kills") ?? 0,
      d: num(s, "deaths") ?? 0,
      a: num(s, "assists") ?? 0,
      acs: Math.floor((num(s, "score") ?? 0) / Math.max(rounds, 1)),
      hs: t ? pct(t.cabeca, t.total) : null,
      tier: num(p, "competitiveTier") ?? 0,
      time: txt(p, "teamId") ?? "",
      voce: p === jogador,
    };
  });
  const s = obj(jogador, "stats");
  const meus = tiros.get(eu);
  return {
    stat: {
      id: (txt(info, "matchId") ?? "").toLowerCase(),
      inicio: num(info, "gameStartMillis"),
      fila: txt(info, "queueID") ?? "",
      mapa: caminho.toLowerCase() || null,
      agente: jogador ? minusc(jogador, "characterId") || null : null,
      venceu: time && typeof time.won === "boolean" ? time.won : null,
      k: num(s, "kills") ?? 0,
      d: num(s, "deaths") ?? 0,
      a: num(s, "assists") ?? 0,
      tirosCabeca: meus?.cabeca ?? 0,
      tirosTotal: meus?.total ?? 0,
      rr: null,
      rounds: rounds || null,
      dano: jogador && resultados.length ? (meus?.dano ?? 0) : null,
      duracaoMs: num(info, "gameLengthMillis"),
      temporada: txt(info, "seasonId")?.toLowerCase() ?? null,
      score: rounds > 0 ? num(s, "score") : null,
      armas: jogador ? armas : null,
      aliados: jogador
        ? players.filter((p) => p !== jogador && meuTime !== null && txt(p, "teamId") === meuTime).map((p) => minusc(p, "subject"))
        : null,
      adversarios: jogador
        ? players.filter((p) => p !== jogador && (meuTime === null || txt(p, "teamId") !== meuTime)).map((p) => minusc(p, "subject"))
        : null,
      card: txt(jogador, "playerCard")?.toLowerCase() ?? null,
      placar,
    },
    mapa: infoMapa?.nome || caminho.split("/").pop() || "Mapa",
    splash: infoMapa?.splash ?? null,
    meuTime,
    jogadores,
    rounds: resultados.map((r, i) => ({
      numero: i + 1,
      seu: meuTime !== null && txt(r, "winningTeam") === meuTime,
      fim: FIM_ROUND[(txt(r, "roundResultCode") ?? "").trim().toLowerCase()] ?? "Tempo esgotado",
      atacando: txt(r, "winningTeamRole") ? (txt(r, "winningTeamRole") === "Attacker") === (txt(r, "winningTeam") === meuTime) : null,
    })),
    replay: infoMapa?.mini && meuTime !== null && resultados.length > 1 ? { imagem: infoMapa.mini.imagem, rounds: parseReplay(json, infoMapa.mini) } : null,
  };
}

/** [dono]: nome de quem é o ponto de vista, se não for você. Times por ACS, o seu primeiro; sem exatamente dois times → um grupo só "Jogadores". */
export function gruposPartida(p: Placar, dono: string | null = null): { titulo: string; jogadores: Jogador[] }[] {
  const porAcs = [...p.jogadores].sort((a, b) => b.acs - a.acs);
  const times = [...new Set(porAcs.map((j) => j.time))];
  if (times.length !== 2) return [{ titulo: "Jogadores", jogadores: porAcs }];
  const meu = p.meuTime !== null && times.includes(p.meuTime);
  times.sort((a, b) => Number(b === p.meuTime) - Number(a === p.meuTime));
  const CORES: Record<string, string> = { blue: "Time azul", red: "Time vermelho" };
  return times.map((t) => ({
    titulo: meu ? (t === p.meuTime ? (dono ? `Time de ${dono}` : "Seu time") : dono ? "Outro time" : "Time inimigo") : (CORES[t.toLowerCase()] ?? `Time ${t}`),
    jogadores: porAcs.filter((j) => j.time === t),
  }));
}

export const semNome = (json: J): string[] =>
  lista(json, "players").filter((p) => !txt(p, "gameName")?.trim()).map((p) => minusc(p, "subject")).filter(Boolean);

export const parseHistorico = (json: J): { id: string; inicio: number | null }[] =>
  lista(json, "History").flatMap((h) => {
    const id = txt(h, "MatchID")?.toLowerCase();
    return id ? [{ id, inicio: num(h, "GameStartTime") }] : [];
  });

/** `competitiveupdates` → id → RR ganho; partida sem RR fica de fora. */
export const parseRr = (json: J): Record<string, number> =>
  Object.fromEntries(
    lista(json, "Matches").flatMap((m) => {
      const id = txt(m, "MatchID")?.toLowerCase();
      const rr = num(m, "RankedRatingEarned");
      return id && rr !== null ? [[id, rr]] : [];
    }),
  );

export { soma };
