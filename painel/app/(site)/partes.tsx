import { Contado } from "./contado";
import type { Resumo } from "@/lib/perfil/agregacoes";
import type { Falha } from "@/lib/perfil/dados";
import type { PartidaStat } from "@/lib/perfil/partidas";

/* Peças sem estado, usadas nas páginas do servidor e na aba Temporada (navegador). */

export const n1 = (v: number | null, casas = 0) =>
  v === null ? "—" : v.toLocaleString("pt-BR", { minimumFractionDigits: casas, maximumFractionDigits: casas });
export const porcento = (v: number | null) => (v === null ? "—" : `${v}%`);
export const comSinal = (v: number | null) => (v === null ? "—" : v > 0 ? `+${v}` : v < 0 ? `−${-v}` : "0");
export const partidasTexto = (n: number) => (n === 1 ? "1 partida" : `${n} partidas`);
export const tomRr = (v: number | null) => (v === null || v === 0 ? "" : v > 0 ? "bom" : "ruim");

export function Aviso({ children }: { children: React.ReactNode }) {
  return <div className="aviso">{children}</div>;
}

export function AvisoFalha({ falha }: { falha: Falha | null }) {
  if (!falha) return null;
  return (
    <Aviso>
      <p>
        {falha === "login"
          ? "Seu login da Riot expirou. Entre de novo (no app, se é ele que você usa) para ver as partidas mais novas."
          : "A Riot não respondeu agora. Os números abaixo são os que o HavenHub já tinha guardado."}
      </p>
    </Aviso>
  );
}

/** [antes]: o período anterior; mostra quanto cada média mudou. */
export function Numeros({ r, antes = null }: { r: Resumo; antes?: Resumo | null }) {
  const mudou = (campo: "kd" | "hs" | "vitoriasPct" | "adr" | "acs", casas = 0) => {
    if (!antes || r[campo] === null || antes[campo] === null) return null;
    const d = Number((r[campo] - antes[campo]).toFixed(casas));
    return <span className={`mudou ${tomRr(d)}`}>{d > 0 ? "+" : d < 0 ? "−" : ""}{n1(Math.abs(d), casas)}</span>;
  };
  const itens: [string, string, string?, React.ReactNode?][] = [
    ["K/D", n1(r.kd, 2), "", mudou("kd", 2)],
    ["Tiros na cabeça", porcento(r.hs), "", mudou("hs")],
    ["Vitórias", porcento(r.vitoriasPct), "", mudou("vitoriasPct")],
    ["Dano por rodada", n1(r.adr), "", mudou("adr")],
    ["ACS", n1(r.acs), "", mudou("acs")],
    ["RR no período", comSinal(r.rr), tomRr(r.rr)],
    ["Partidas", n1(r.partidas), "", <span key="vd" className="mudou">{r.vitorias}V {r.derrotas}D</span>],
    ["Horas", n1(r.horas, 1)],
  ];
  return (
    <dl className="numeros">
      {itens.map(([rotulo, valor, tom, extra]) => (
        <div key={rotulo}>
          <dt>{rotulo}</dt>
          <dd className={tom}><Contado texto={valor} />{extra}</dd>
        </div>
      ))}
    </dl>
  );
}

/** V ou D de cada partida, da mais nova à mais antiga. */
export const Forma = ({ ps }: { ps: PartidaStat[] }) => (
  <ol className="forma" aria-label="Da mais nova à mais antiga">
    {ps.map((p) => <li key={p.id} className={p.venceu === null ? "" : p.venceu ? "ganha" : "perdeu"}><span aria-hidden="true">{p.venceu === null ? "–" : p.venceu ? "V" : "D"}</span><span className="so-leitor">{p.venceu === null ? "Sem resultado" : p.venceu ? "Vitória" : "Derrota"}</span></li>)}
  </ol>
);

/** RR somado das últimas competitivas, da mais velha à mais nova. */
export function GraficoRr({ pontos }: { pontos: number[] }) {
  if (pontos.length < 2) return null;
  const serie = [0, ...pontos];
  const max = Math.max(...serie);
  const min = Math.min(...serie);
  const L = 600, A = 140, M = 8;
  const x = (i: number) => M + (i * (L - 2 * M)) / (serie.length - 1);
  const y = (v: number) => M + ((max - v) * (A - 2 * M)) / Math.max(max - min, 1);
  const total = pontos.at(-1)!;
  return (
    <figure className="grafico">
      <figcaption>
        <span>RR nas últimas {pontos.length} competitivas</span>
        <strong className={tomRr(total)}>{comSinal(total)}</strong>
      </figcaption>
      <svg viewBox={`0 0 ${L} ${A}`} role="img" aria-label={`Saldo de ${comSinal(total)} RR em ${pontos.length} partidas; máximo ${comSinal(max)}, mínimo ${comSinal(min)}`} preserveAspectRatio="none">
        <polygon points={`${x(0)},${y(0)} ${serie.map((v, i) => `${x(i)},${y(v)}`).join(" ")} ${x(serie.length - 1)},${y(0)}`} className="grafico-area" />
        <line x1={M} x2={L - M} y1={y(0)} y2={y(0)} className="grafico-zero" vectorEffect="non-scaling-stroke" />
        <polyline points={serie.map((v, i) => `${x(i)},${y(v)}`).join(" ")} className="grafico-linha" vectorEffect="non-scaling-stroke" />
      </svg>
    </figure>
  );
}
