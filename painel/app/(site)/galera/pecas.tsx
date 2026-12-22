import type { ReactNode } from "react";
import { cards, tiers } from "@/lib/catalogo";
import { exigirConta } from "@/lib/exigir-conta";
import { nomeMembro, temElo } from "@/lib/galera";
import type { Membro } from "@/lib/grupo";
import { FILTROS } from "@/lib/perfil/agregacoes";
import { ehVisita } from "@/lib/riot-cliente";
import { Abas } from "../abas";
import { Aviso } from "../partes";
import { Rodape } from "../rodape";
import { Topo } from "../topo";

/** Moldura das páginas da Galera. Os dados do grupo são só de quem tem conta aprovada: visita não passa daqui. */
export async function PaginaGalera({ children }: { children: (contaId: string) => ReactNode }) {
  const conta = await exigirConta();
  return (
    <>
      <Topo conta={conta} em="galera" />
      <main className="conteudo">
        {ehVisita(conta.id) || !conta.ativo ? (
          <>
            <h1>Galera</h1>
            <Aviso><p>A Galera é só para quem já foi aprovado no grupo. Entre no app com a sua conta e peça para o wmxz ou o Zeeus ativarem. Enquanto isso, o resto do site funciona normalmente.</p></Aviso>
          </>
        ) : children(conta.id)}
      </main>
      <Rodape />
    </>
  );
}

export type Artes = { cards: Awaited<ReturnType<typeof cards>>; tiers: Awaited<ReturnType<typeof tiers>> };
export const artes = async (): Promise<Artes> => {
  const [c, t] = await Promise.all([cards(), tiers()]);
  return { cards: c, tiers: t };
};

export function CardMembro({ m, a, classe = "card-membro" }: { m: Membro; a: Artes; classe?: string }) {
  const url = a.cards[m.card?.toLowerCase() ?? ""]?.pequeno;
  return url ? <img src={url} alt="" className={classe} loading="lazy" /> : <span className={classe} />;
}

export function EloMembro({ m, a }: { m: Membro; a: Artes }) {
  const tem = temElo(m.tier), t = a.tiers[tem ? m.tier! : 0];
  return (
    <span className="elo-membro">
      {t?.imagem && <img src={t.imagem} alt="" loading="lazy" />}
      {tem ? <span>{t?.nome ?? "Elo"} <strong>{m.rr ?? 0} RR</strong></span> : <span className="fraco">Sem elo</span>}
    </span>
  );
}

export const NomeMembro = ({ m, eu }: { m: Membro; eu: string }) => <>{nomeMembro(m)}{m.id === eu && <span className="fraco"> (você)</span>}</>;

export const Lugar = ({ n }: { n: number }) => <span className={`lugar lugar-${n}`}>{n}º</span>;

export const linkMembro = (m: Membro, modo: string | null = null) => `/galera/${m.id}${modo ? `?modo=${modo}` : ""}`;

export const lerModo = (v?: string | string[]) => FILTROS.find((f) => f.modo === v)?.modo ?? null;

export const EscolherModo = ({ modo, href }: { modo: string | null; href: (modo: string | null) => string }) => (
  <Abas rotulo="Modo de jogo" classe="modos" atual={modo ?? "todos"} itens={[{ modo: null, rotulo: "Todos os modos" }, ...FILTROS].map((f) => ({ id: f.modo ?? "todos", nome: f.rotulo, href: href(f.modo) }))} />
);

export const AbasGalera = [{ id: "ranking", nome: "Ranking", href: "/galera" }, { id: "hall", nome: "Hall da fama", href: "/galera/hall" }];

export function CarregandoGalera({ texto }: { texto: string }) {
  return <div className="carregando" role="status"><p>{texto}</p>{[0, 1, 2, 3].map((i) => <div key={i} className="esqueleto linha-vazia" />)}</div>;
}

