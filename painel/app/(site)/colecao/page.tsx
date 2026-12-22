import type { Metadata } from "next";
import { Suspense } from "react";
import { armamento, cards, chaveiros, niveisDePasse, pacotes, raridades, temas, titulos } from "@/lib/catalogo";
import { itensDoTipo, montarColecao, montarLinhas } from "@/lib/colecao";
import { exigirConta } from "@/lib/exigir-conta";
import { TIPOS } from "@/lib/loja";
import { loadoutDe, posseDe } from "@/lib/loja-dados";
import { LoginExpirado } from "@/lib/riot-cliente";
import { Abas } from "../abas";
import { CarregandoItens } from "../itens";
import { Aviso } from "../partes";
import { Rodape } from "../rodape";
import { Topo } from "../topo";
import { Armas } from "./armas";
import { Itens } from "./itens";
import { Linhas } from "./linhas";

export const dynamic = "force-dynamic";
export const maxDuration = 60;
export const metadata: Metadata = { title: "Sua coleção no HavenHub" };

const ABAS = [["armas", "Armas"], ["chaveiros", "Chaveiros"], ["cards", "Cards"], ["titulos", "Títulos"], ["linhas", "Linhas"]] as const;
type Aba = (typeof ABAS)[number][0];
const tipoDe = (nome: string) => Object.keys(TIPOS).find((t) => TIPOS[t] === nome)!;

export default async function Colecao({ searchParams }: { searchParams: Promise<{ ver?: string | string[] }> }) {
  const conta = await exigirConta();
  const ver = (await searchParams).ver;
  const aba: Aba = ABAS.find(([id]) => id === ver)?.[0] ?? "armas";
  return (
    <>
      <Topo nome={conta.nome} em="colecao" />
      <main className="conteudo">
        <h1>Sua coleção</h1>
        <Abas rotulo="Partes da coleção" atual={aba} itens={ABAS.map(([id, nome]) => ({ id, nome, href: id === "armas" ? "/colecao" : `/colecao?ver=${id}` }))} />
        <div className="troca">
          <Suspense key={aba} fallback={<CarregandoItens texto="Buscando sua coleção na Riot…" />}>
            <Conteudo contaId={conta.id} aba={aba} />
          </Suspense>
        </div>
      </main>
      <Rodape />
    </>
  );
}

const SemCatalogo = () => <Aviso><p>Não deu para carregar o catálogo do jogo agora. Tente de novo daqui a pouco.</p></Aviso>;

async function Conteudo({ contaId, aba }: { contaId: string; aba: Aba }) {
  try {
    if (aba === "armas") {
      const [posse, loadout, tudo, rs] = await Promise.all([posseDe(contaId), loadoutDe(contaId), armamento(), raridades()]);
      const grupos = montarColecao(posse, tudo, loadout ?? {});
      if (!grupos.length) return <SemCatalogo />;
      return <Armas raridades={rs} grupos={grupos.map((g) => ({
        categoria: g.categoria,
        armas: g.armas.map((a) => ({
          id: a.arma.id, nome: a.arma.nome, imagem: a.imagem, equipada: a.equipada?.nome ?? null, tier: a.equipada?.tier ?? "",
          skins: a.skins.map((s) => ({ id: s.id, nome: s.nome, imagem: s.imagem, tier: s.tier })),
        })),
      }))} />;
    }
    if (aba === "linhas") {
      const [posse, tudo, ts, ps, passe] = await Promise.all([posseDe(contaId), armamento(), temas(), pacotes(), niveisDePasse()]);
      if (!Object.keys(tudo.skins).length || !Object.keys(ts).length) return <SemCatalogo />;
      const curta = (tem: boolean) => (s: (typeof tudo.skins)[string]) => ({ id: s.id, nome: s.nome, arma: s.nomeArma, imagem: s.imagem, tem });
      return <Linhas linhas={montarLinhas(posse, tudo.skins, ts, ps, passe).map((l) => ({
        nome: l.nome, imagem: l.imagem, banner: l.banner, tenho: l.tenho.length, skins: [...l.tenho.map(curta(true)), ...l.faltam.map(curta(false))],
      }))} />;
    }
    if (aba === "cards") {
      const [posse, cat] = await Promise.all([posseDe(contaId, tipoDe("Card")), cards()]);
      return Object.keys(cat).length ? <Itens tipo="cards" itens={itensDoTipo(posse, cat).map((c) => ({ id: c.id, nome: c.nome, imagem: c.largo }))} /> : <SemCatalogo />;
    }
    const [posse, cat] = await Promise.all([posseDe(contaId, tipoDe(aba === "titulos" ? "Título" : "Chaveiro")), aba === "titulos" ? titulos() : chaveiros()]);
    return Object.keys(cat).length ? <Itens tipo={aba} itens={itensDoTipo(posse, cat)} /> : <SemCatalogo />;
  } catch (e) {
    return <Aviso><p>{e instanceof LoginExpirado ? "Seu login da Riot expirou. Entre de novo para ver a coleção." : "A Riot não respondeu agora. Tente de novo daqui a pouco."}</p></Aviso>;
  }
}
