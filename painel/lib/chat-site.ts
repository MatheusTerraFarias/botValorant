import "server-only";
import { type AgenteInfo, type Imagem, type MapaInfo, agentes, armamento, contratosAgente, mapas, tiers } from "./catalogo";
import { type CartaoPronto, type Opcao, type Tom } from "./chat-lista";
import { diariaDeHoje } from "./chat";
import { milhar } from "./loja";
import { doServidorTudo } from "./perfil/dados";
import { montarMaestria } from "./perfil/maestria";
import { nomeModo } from "./perfil/partidas";
import { comSessao, riotGet } from "./riot-cliente";

export type Artes = { mapas: Record<string, MapaInfo>; agentes: Record<string, AgenteInfo>; tiers: Record<number, Imagem>; skins: Record<string, Imagem> };
export async function artesDoChat(): Promise<Artes> {
  const [m, a, t, { skins }] = await Promise.all([mapas(), agentes(), tiers(), armamento()]);
  return { mapas: m, agentes: a, tiers: t, skins };
}

const id = (v: unknown) => (typeof v === "string" ? v.toLowerCase() : "");
const num = (v: unknown) => (typeof v === "number" ? v : null);
const pct = (v: unknown) => (num(v) === null ? "—" : `${v}%`);
const sinal = (v: number | null) => (v === null ? "—" : v > 0 ? `+${v}` : v < 0 ? `−${-v}` : "0");
const tomDe = (v: number | null): Tom => (!v ? "" : v > 0 ? "bom" : "ruim");
const resultado = (venceu: unknown) => (venceu === true ? "Vitória" : venceu === false ? "Derrota" : "Empate");
const fila = (v: unknown) => (typeof v === "string" ? nomeModo(v) : "Partida");

/** null = tipo que este site não conhece, ou cartão sem conteúdo. */
export function cartaoPronto(tipo: string, cartao: unknown, a: Artes): CartaoPronto | null {
  if (!cartao || typeof cartao !== "object") return null;
  const c = cartao as Record<string, unknown>;
  if (tipo === "partida") {
    const mapa = a.mapas[id(c.mapa)], rr = num(c.rr);
    return {
      titulo: resultado(c.venceu), tom: c.venceu === true ? "bom" : c.venceu === false ? "ruim" : "",
      detalhe: `${mapa?.nome || "Mapa"} · ${fila(c.fila)}`, imagem: a.agentes[id(c.agente)]?.icone ?? null, fundo: mapa?.faixa ?? null, partida: id(c.partida) || undefined,
      numeros: [["K/D/A", [c.k, c.d, c.a].map((v) => num(v) ?? 0).join("/"), ""], ["HS", pct(c.hs), ""], ...(c.fila === "competitive" && rr !== null ? [["RR", sinal(rr), tomDe(rr)] as [string, string, Tom]] : [])],
    };
  }
  if (tipo === "numeros") {
    const n = num(c.tier) ?? 0, elo = n >= 3 ? a.tiers[n] : undefined, semana = num(c.rrSemana);
    return {
      titulo: "Minha semana", tom: "", detalhe: `${elo ? `${elo.nome}, ${num(c.rr) ?? 0} RR` : "Sem elo"} · ${c.partidas === 1 ? "1 partida" : `${num(c.partidas) ?? 0} partidas`}`, imagem: elo?.imagem ?? null,
      numeros: [["K/D", num(c.kd)?.toFixed(2).replace(".", ",") ?? "—", ""], ["HS", pct(c.hs), ""], ["Vitórias", pct(c.vitorias), ""], ["RR", sinal(semana), tomDe(semana)]],
    };
  }
  if (tipo === "maestria") {
    const agente = a.agentes[id(c.agente)];
    return { titulo: agente?.nome || "Agente", tom: "", detalhe: `Maestria ${num(c.nivel) ?? "—"}`, imagem: agente?.icone ?? null, numeros: [] };
  }
  if (tipo === "loja") {
    const skin = a.skins[id(c.skin)];
    return { titulo: skin?.nome || "Skin nova", tom: "", detalhe: `Na loja de hoje por ${milhar(num(c.preco) ?? 0)} VP`, imagem: skin?.imagem ?? null, larga: true, numeros: [], skin: id(c.skin) || undefined };
  }
  return null;
}

/** O que a pessoa pode mandar de cada tipo; null = tipo inválido. */
export async function opcoesDoChat(conta: string, tipo: unknown): Promise<Opcao[] | null> {
  if (tipo !== "partida" && tipo !== "loja" && tipo !== "maestria") return null;
  const a = await artesDoChat();
  if (tipo === "partida") {
    const ps = [...(await doServidorTudo(conta))].sort((x, y) => (y.inicio ?? 0) - (x.inicio ?? 0)).slice(0, 15);
    return ps.map((p) => ({
      titulo: `${a.agentes[id(p.agente)]?.nome || "Agente"} · ${a.mapas[id(p.mapa)]?.nome || "Mapa"}`, detalhe: `${resultado(p.venceu)} · ${p.k}/${p.d}/${p.a} · ${fila(p.fila)}`,
      imagem: a.agentes[id(p.agente)]?.icone ?? null, campos: { tipo, partida: p.id },
    }));
  }
  if (tipo === "loja") {
    return (await diariaDeHoje(conta)).map((s) => ({ titulo: a.skins[id(s.id)]?.nome || "Skin nova", detalhe: `${milhar(s.preco)} VP`, imagem: a.skins[id(s.id)]?.imagem ?? null, campos: { tipo, skin: s.id } }));
  }
  const niveis = montarMaestria(await contratosAgente(), {}, await comSessao(conta, (s) => riotGet(s, `bloomline/v0/players/${s.puuid}`)));
  return niveis.flatMap(({ agente, maestria }) => (maestria && a.agentes[agente] ? [{ titulo: a.agentes[agente].nome, detalhe: `Maestria ${maestria}`, imagem: a.agentes[agente].icone, campos: { tipo, agente, nivel: maestria } }] : []));
}
