import type { ReactNode } from "react";
import { cards, tiers } from "@/lib/catalogo";
import { exigirConta } from "@/lib/exigir-conta";
import { nomeMembro, temElo } from "@/lib/galera";
import type { Membro } from "@/lib/grupo";
import { FILTROS } from "@/lib/perfil/agregacoes";
import { resumoDosChats } from "@/lib/chat";
import { galerasDaConta } from "@/lib/galeras";
import { ehVisita } from "@/lib/riot-cliente";
import type { ContaSite } from "@/lib/sessao-site";
import { Abas } from "../abas";
import { Aviso } from "../partes";
import { Rodape } from "../rodape";
import { Topo } from "../topo";

type Opcao = { id: string | null; nome: string };
/** A galera aberta (id null = a principal, do WhatsApp) e as outras em que a pessoa está. */
export type Aberta = { conta: ContaSite; id: string | null; nome: string; todas: Opcao[]; naoLidas: number };

/** Endereço com só os parâmetros que têm valor. */
export const endereco = (caminho: string, q: Record<string, string | null | false>) => {
  const s = new URLSearchParams(Object.entries(q).filter((x): x is [string, string] => !!x[1])).toString();
  return s ? `${caminho}?${s}` : caminho;
};

/** Moldura das páginas da Galera: abre a pedida em `?g=`, se a pessoa está nela; senão, a primeira dela. */
export async function PaginaGalera({ g, children }: { g?: string | string[]; children: (aberta: Aberta) => ReactNode }) {
  const conta = await exigirConta();
  const [proprias, chats] = ehVisita(conta.id) ? [[], []] : await Promise.all([galerasDaConta(conta.id), resumoDosChats(conta.id)]);
  const todas: Opcao[] = [...(conta.ativo ? [{ id: null, nome: "HavenHub" }] : []), ...proprias.map(({ id, nome }) => ({ id, nome }))];
  const aberta = todas.find((x) => x.id !== null && x.id === g) ?? todas[0];
  return (
    <>
      <Topo conta={conta} em="galera" />
      <main className="conteudo">
        {!aberta ? (
          <>
            <h1>Galera</h1>
            <Aviso><p>Você ainda não está em nenhuma galera. No app, abra a Galera para criar a sua ou entrar com um convite; depois, entre de novo aqui. O resto do site funciona normalmente.</p></Aviso>
          </>
        ) : children({ conta, ...aberta, todas, naoLidas: chats.find((c) => c.galera === aberta.id)?.naoLidas ?? 0 })}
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

export const linkMembro = (m: Membro, g: string | null, modo: string | null = null) => endereco(`/galera/${m.id}`, { g, modo });

export const lerModo = (v?: string | string[]) => FILTROS.find((f) => f.modo === v)?.modo ?? null;

export const EscolherModo = ({ modo, href }: { modo: string | null; href: (modo: string | null) => string }) => (
  <Abas rotulo="Modo de jogo" classe="modos" atual={modo ?? "todos"} itens={[{ modo: null, rotulo: "Todos os modos" }, ...FILTROS].map((f) => ({ id: f.modo ?? "todos", nome: f.rotulo, href: href(f.modo) }))} />
);

/** Título, troca de galera (só para quem está em mais de uma) e as abas. */
export const TopoGalera = ({ aberta: { id: g, nome, todas, naoLidas }, em, href }: { aberta: Aberta; em: "ranking" | "chat" | "hall"; href: (g: string | null) => string }) => (
  <>
    <h1>{g ? nome : "Galera"}</h1>
    {todas.length > 1 && <Abas rotulo="Trocar de galera" classe="modos" atual={g ?? "principal"} itens={todas.map((x) => ({ id: x.id ?? "principal", nome: x.nome, href: href(x.id) }))} />}
    <Abas rotulo="Partes da galera" atual={em} itens={[{ id: "ranking", nome: "Ranking", href: endereco("/galera", { g }) }, { id: "chat", nome: em === "chat" || !naoLidas ? "Chat" : `Chat (${naoLidas > 99 ? "99+" : naoLidas})`, href: endereco("/galera/chat", { g }) }, { id: "hall", nome: "Hall da fama", href: endereco("/galera/hall", { g }) }]} />
  </>
);

export function CarregandoGalera({ texto }: { texto: string }) {
  return <div className="carregando" role="status"><p>{texto}</p>{[0, 1, 2, 3].map((i) => <div key={i} className="esqueleto linha-vazia" />)}</div>;
}

