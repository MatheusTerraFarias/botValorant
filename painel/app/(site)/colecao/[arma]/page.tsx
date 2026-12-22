import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { armamento, raridades } from "@/lib/catalogo";
import { montarColecao, porRaridade } from "@/lib/colecao";
import { exigirConta } from "@/lib/exigir-conta";
import { loadoutDe, posseDe } from "@/lib/loja-dados";
import { LoginExpirado, UUID } from "@/lib/riot-cliente";
import { CarregandoItens, CartaoItem, CartaoSkin } from "../../itens";
import { Aviso } from "../../partes";
import { Rodape } from "../../rodape";
import { Topo } from "../../topo";
import { Voltar } from "../../voltar";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Sua coleção no HavenHub" };

export default async function PaginaArma({ params }: { params: Promise<{ arma: string }> }) {
  const conta = await exigirConta();
  const arma = (await params).arma.toLowerCase();
  if (!UUID.test(arma)) notFound();
  return (
    <>
      <Topo nome={conta.nome} em="colecao" />
      <main className="conteudo">
        <Voltar href="/colecao" />
        <Suspense fallback={<CarregandoItens texto="Buscando suas skins na Riot…" />}><Conteudo contaId={conta.id} id={arma} /></Suspense>
      </main>
      <Rodape />
    </>
  );
}

async function Conteudo({ contaId, id }: { contaId: string; id: string }) {
  let posse;
  try {
    posse = await posseDe(contaId);
  } catch (e) {
    return <Aviso><p>{e instanceof LoginExpirado ? "Seu login da Riot expirou. Entre de novo para ver a coleção." : "A Riot não respondeu agora. Tente de novo daqui a pouco."}</p></Aviso>;
  }
  const [loadout, tudo, rs] = await Promise.all([loadoutDe(contaId), armamento(), raridades()]);
  const a = montarColecao(posse, tudo, loadout ?? {}).flatMap((g) => g.armas).find((x) => x.arma.id === id);
  if (!a) return <Aviso><p>Não achamos essa arma no catálogo do jogo.</p></Aviso>;
  return (
    <div className="surge">
      <h1>{a.arma.nome}</h1>
      {loadout && (
        <section>
          <h2>Equipada agora</h2>
          <ul className="equipada">
            {a.equipada ? <CartaoSkin skin={a.equipada} raridades={rs} imagem={a.imagem} /> : <CartaoItem href={`/skin/${Object.values(tudo.skins).find((s) => s.skin === a.arma.padrao)?.id ?? ""}`} nome="Padrão" imagem={a.imagem} />}
          </ul>
        </section>
      )}
      {!a.skins.length && <Aviso><p>Você ainda não tem skins desta arma.</p></Aviso>}
      {porRaridade(a.skins, rs).map((g) => (
        <section key={g.nome}>
          <h2 className="raridade">{g.raridade?.icone && <img src={g.raridade.icone} alt="" />}{g.nome}</h2>
          <ul className="itens">
            {g.skins.map((s) => <CartaoSkin key={s.id} skin={s} raridades={rs} marcado={loadout && s.id === a.equipada?.id ? "Equipada" : undefined} />)}
          </ul>
        </section>
      ))}
    </div>
  );
}
