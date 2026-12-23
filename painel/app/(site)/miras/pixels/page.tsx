import type { Metadata } from "next";
import Image from "next/image";
import Link from "next/link";
import { type AgenteInfo, agentes, mapas } from "@/lib/catalogo";
import { exigirConta } from "@/lib/exigir-conta";
import { VIDEOS } from "@/lib/miras-listas";
import { type Lado, buscaNoYoutube, lerVideos, mapasDePixel, videosDe, videosPorAgente } from "@/lib/pixels";
import { Abas } from "../../abas";
import { Aviso } from "../../partes";
import { Rodape } from "../../rodape";
import { Topo } from "../../topo";
import { ABAS_MIRAS } from "../abas-miras";
import { MeusPixels } from "./meus";
import { Videos } from "./videos";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Pixels no HavenHub" };

type Busca = { mapa?: string | string[]; agente?: string | string[]; lado?: string | string[] };
const endereco = (mapa: string, agente?: string, lado?: Lado) =>
  `/miras/pixels?${new URLSearchParams({ mapa: mapa.toLowerCase(), ...(agente && { agente: agente.toLowerCase() }), ...(lado === "defesa" && { lado }) })}`;

export default async function Pixels({ searchParams }: { searchParams: Promise<Busca> }) {
  const [conta, busca, ms, as] = await Promise.all([exigirConta(), searchParams, mapas(), agentes()]);
  const opcoes = mapasDePixel(ms), todos = lerVideos(VIDEOS);
  const jogaveis = Object.values(as).filter((a) => a.classe); // o catálogo repete agente que não é jogável, sem função
  const mapa = opcoes.find((m) => m.nome.toLowerCase() === busca.mapa);
  const agente = mapa && jogaveis.find((a) => a.nome.toLowerCase() === busca.agente);
  const lado: Lado = busca.lado === "defesa" ? "defesa" : "ataque";
  return (
    <>
      <Topo conta={conta} em="miras" />
      <main className="conteudo">
        <h1>Pixels</h1>
        <Abas rotulo="Partes das miras" atual="pixels" itens={ABAS_MIRAS} />
        <div className="troca">
          {mapa && (
            <nav className="trilha" aria-label="Onde você está">
              <Link href="/miras/pixels" scroll={false}>Trocar mapa</Link>
              {agente && <Link href={endereco(mapa.nome)} scroll={false}>Trocar agente</Link>}
            </nav>
          )}
          <div key={`${mapa?.nome}:${agente?.nome}`} className="surge-uma">
            {!mapa ? <EscolherMapa opcoes={opcoes} /> : !agente ? <EscolherAgente mapa={mapa.nome} agentes={jogaveis} quantos={videosPorAgente(todos, mapa.nome)} /> : (
              <>
                <h2 className="pixel-titulo">{agente.icone && <img src={agente.icone} alt="" />}{agente.nome} em {mapa.nome}</h2>
                <Abas rotulo="Lado" classe="modos" atual={lado} itens={(["ataque", "defesa"] as const).map((l) => ({ id: l, nome: l === "ataque" ? "Ataque" : "Defesa", href: endereco(mapa.nome, agente.nome, l) }))} />
                <div className="troca">
                  <Videos videos={videosDe(todos, mapa.nome, agente.nome, lado)} />
                  <a className="botao" href={buscaNoYoutube(agente.nome, mapa.nome, lado)} target="_blank" rel="noopener noreferrer">Buscar mais no YouTube</a>
                  <MeusPixels mapa={mapa.nome} agente={agente.nome} lado={lado} />
                </div>
              </>
            )}
          </div>
        </div>
      </main>
      <Rodape />
    </>
  );
}

function EscolherMapa({ opcoes }: { opcoes: ReturnType<typeof mapasDePixel> }) {
  if (!opcoes.length) return <Aviso><p>Não deu para carregar os mapas agora. Tente de novo daqui a pouco.</p></Aviso>;
  return (
    <>
      <h2>Escolha o mapa</h2>
      <ul className="grade-mapas surge">
        {opcoes.map((m) => <li key={m.nome}><Link href={endereco(m.nome)} scroll={false}><Image src={m.splash!} alt="" width={640} height={360} sizes="(max-width: 700px) 50vw, 320px" /><span>{m.nome}</span></Link></li>)}
      </ul>
    </>
  );
}

function EscolherAgente({ mapa, agentes, quantos }: { mapa: string; agentes: AgenteInfo[]; quantos: Map<string, number> }) {
  const n = (a: AgenteInfo) => quantos.get(a.nome.toLowerCase()) ?? 0;
  const ordem = [...agentes].sort((a, b) => a.nome.localeCompare(b.nome));
  const grade = (lista: AgenteInfo[]) => (
    <ul className="grade-agentes surge">
      {lista.map((a) => (
        <li key={a.nome}>
          <Link href={endereco(mapa, a.nome)} scroll={false}>
            {a.icone && <img src={a.icone} alt="" loading="lazy" />}
            <strong>{a.nome}</strong>
            {n(a) > 0 && <span className="fraco">{n(a) === 1 ? "1 vídeo" : `${n(a)} vídeos`}</span>}
          </Link>
        </li>
      ))}
    </ul>
  );
  const sem = ordem.filter((a) => !n(a));
  return (
    <>
      <h2>Escolha o agente em {mapa}</h2>
      {grade(ordem.filter(n))}
      {sem.length > 0 && <><h2>Sem vídeo escolhido, só a busca</h2>{grade(sem)}</>}
    </>
  );
}
