import Link from "next/link";
import { type PartidaStat, nomeModo, pct } from "@/lib/perfil/partidas";
import { comSinal, porcento, tomRr } from "./partes";

const quando = new Intl.DateTimeFormat("pt-BR", { timeZone: "America/Sao_Paulo", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });

/** [de]: puuid do dono da partida, quando não é você. */
export function LinhaPartida({ p, mapa, agente, de }: { p: PartidaStat; de?: string; mapa?: { nome: string; faixa: string | null }; agente?: { nome: string; icone: string | null } }) {
  const resultado = p.venceu === null ? "Partida" : p.venceu ? "Vitória" : "Derrota";
  return (
    <li>
      <Link href={`/partida/${p.id}${de ? `?de=${de}` : ""}`} className="partida">
        {mapa?.faixa && <img src={mapa.faixa} alt="" className="partida-mapa" loading="lazy" />}
        {agente?.icone ? <img src={agente.icone} alt={agente.nome} className="partida-agente" loading="lazy" /> : <span className="partida-agente" />}
        <span className="partida-onde">
          <strong>{mapa?.nome ?? "Mapa"}</strong>
          <span>{nomeModo(p.fila)}</span>
          <span>{quando.format(p.inicio!)}</span>
        </span>
        <span className="partida-fim">
          <strong className={p.venceu === null ? "" : p.venceu ? "bom" : "ruim"}>{resultado}</strong>
          {p.placar && <span>{p.placar}</span>}
        </span>
        <span className="partida-num"><strong>{p.k}/{p.d}/{p.a}</strong><span>K/D/A</span></span>
        <span className="partida-num"><strong>{porcento(pct(p.tirosCabeca, p.tirosTotal))}</strong><span>HS</span></span>
        <span className="partida-num"><strong className={tomRr(p.rr)}>{comSinal(p.rr)}</strong><span>RR</span></span>
      </Link>
    </li>
  );
}
