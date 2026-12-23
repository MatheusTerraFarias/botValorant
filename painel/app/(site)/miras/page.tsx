import type { Metadata } from "next";
import { exigirConta } from "@/lib/exigir-conta";
import { lerPopulares, lerPros } from "@/lib/miras";
import { POPULARES, PROS } from "@/lib/miras-listas";
import { Abas } from "../abas";
import { Rodape } from "../rodape";
import { Topo } from "../topo";
import { ABAS_MIRAS } from "./abas-miras";
import { CartaoMira } from "./cartao";
import { FundoMira } from "./fundo";
import { Minhas } from "./minhas";
import { Pros } from "./pros";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Miras no HavenHub" };

export default async function Miras({ searchParams }: { searchParams: Promise<{ ver?: string | string[] }> }) {
  const conta = await exigirConta();
  const pedida = (await searchParams).ver;
  const ver = pedida === "populares" || pedida === "minhas" ? pedida : "pros";
  return (
    <>
      <Topo conta={conta} em="miras" />
      <main className="conteudo">
        <h1>Miras</h1>
        <Abas rotulo="Partes das miras" atual={ver} itens={ABAS_MIRAS} />
        <div className="troca">
          <div key={ver} className="surge-uma">
            <FundoMira>
            {ver === "pros" && (
              <>
                <Pros pros={lerPros(PROS)} />
                <p className="fraco nota">Códigos de listas públicas (Dexerto e PCGamesN). Jogadores trocam de mira, então alguns podem estar desatualizados. A prévia é aproximada.</p>
              </>
            )}
            {ver === "populares" && (
              <>
                <ul className="miras">{lerPopulares(POPULARES).map((m) => <CartaoMira key={m.nome} {...m} />)}</ul>
                <p className="fraco nota">Formas que a comunidade mais usa (TheSpike, set/2023). A Riot não publica quantas pessoas usam cada mira.</p>
              </>
            )}
            {ver === "minhas" && <Minhas />}
            </FundoMira>
          </div>
        </div>
      </main>
      <Rodape />
    </>
  );
}
