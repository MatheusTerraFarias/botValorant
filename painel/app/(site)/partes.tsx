import { Contado } from "./contado";
import type { Linha, Resumo } from "@/lib/perfil/agregacoes";
import type { Falha } from "@/lib/perfil/dados";

/* Peças sem estado, usadas nas páginas do servidor e na aba Temporada (navegador). */

export const n1 = (v: number | null, casas = 0) =>
  v === null ? "—" : v.toLocaleString("pt-BR", { minimumFractionDigits: casas, maximumFractionDigits: casas });
export const porcento = (v: number | null) => (v === null ? "—" : `${v}%`);
export const comSinal = (v: number | null) => (v === null ? "—" : v > 0 ? `+${v}` : v < 0 ? `−${-v}` : "0");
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

export function Numeros({ r }: { r: Resumo }) {
  const itens: [string, string, string?][] = [
    ["K/D", n1(r.kd, 2)],
    ["Tiros na cabeça", porcento(r.hs)],
    ["Vitórias", porcento(r.vitoriasPct)],
    ["Dano por rodada", n1(r.adr)],
    ["ACS", n1(r.acs)],
    ["RR no período", comSinal(r.rr), tomRr(r.rr)],
    ["Partidas", n1(r.partidas)],
    ["Horas", n1(r.horas, 1)],
  ];
  return (
    <dl className="numeros">
      {itens.map(([rotulo, valor, tom]) => (
        <div key={rotulo}>
          <dt>{rotulo}</dt>
          <dd className={tom}><Contado texto={valor} /></dd>
        </div>
      ))}
    </dl>
  );
}

export type Rotulo = { nome: string; imagem?: string | null; larga?: boolean };

export function Tabela({ titulo, linhas, rotulo }: { titulo: string; linhas: Linha[]; rotulo: (chave: string) => Rotulo }) {
  if (!linhas.length) return <Aviso><p>Nenhuma partida com esse dado no período.</p></Aviso>;
  return (
    <div className="rolagem" tabIndex={0} role="region" aria-label={titulo}>
      <table>
        <thead>
          <tr>
            <th scope="col">{titulo}</th>
            <th scope="col">Partidas</th>
            <th scope="col">Vitórias</th>
            <th scope="col">K/D</th>
            <th scope="col">HS</th>
            <th scope="col">Dano/rodada</th>
            <th scope="col">ACS</th>
            <th scope="col">Horas</th>
          </tr>
        </thead>
        <tbody>
          {linhas.map((l) => {
            const r = rotulo(l.chave);
            return (
              <tr key={l.chave}>
                <th scope="row"><Nome {...r} /></th>
                <td>{l.partidas}</td>
                <td>{porcento(l.vitoriasPct)}</td>
                <td>{n1(l.kd, 2)}</td>
                <td>{porcento(l.hs)}</td>
                <td>{n1(l.adr)}</td>
                <td>{n1(l.acs)}</td>
                <td>{n1(l.horas, 1)}</td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

export function Nome({ nome, imagem, larga }: Rotulo) {
  return (
    <span className="nome">
      {imagem && <img src={imagem} alt="" className={larga ? "mini larga" : "mini"} loading="lazy" />}
      {nome}
    </span>
  );
}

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
        <line x1={M} x2={L - M} y1={y(0)} y2={y(0)} className="grafico-zero" vectorEffect="non-scaling-stroke" />
        <polyline points={serie.map((v, i) => `${x(i)},${y(v)}`).join(" ")} className="grafico-linha" vectorEffect="non-scaling-stroke" />
      </svg>
    </figure>
  );
}
