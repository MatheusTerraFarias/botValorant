import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { armamento, raridades } from "@/lib/catalogo";
import { temSkin } from "@/lib/colecao";
import { exigirConta } from "@/lib/exigir-conta";
import { milhar, precoEstimado, reais } from "@/lib/loja";
import { posseDe } from "@/lib/loja-dados";
import { UUID } from "@/lib/riot-cliente";
import { Aviso } from "../../partes";
import { Rodape } from "../../rodape";
import { Topo } from "../../topo";
import { Voltar } from "../../voltar";
import { Vitrine } from "./vitrine";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Skin no HavenHub" };

export default async function PaginaSkin({ params }: { params: Promise<{ id: string }> }) {
  const conta = await exigirConta();
  const id = (await params).id.toLowerCase();
  if (!UUID.test(id)) notFound();
  const [{ skins, armas }, rs, posse] = await Promise.all([armamento(), raridades(), posseDe(conta.id).catch(() => null)]);
  const skin = skins[id];
  const preco = skin && precoEstimado(skin, rs, armas[skin.arma]?.categoria);
  const raridade = skin && rs[skin.tier];
  return (
    <>
      <Topo nome={conta.nome} />
      <main className="conteudo">
        <Voltar href="/loja" />
        {!skin ? <Aviso><p>Essa skin é nova e ainda não está no catálogo. Tente de novo amanhã.</p></Aviso> : (
          <div className="surge">
            <header className="cabeca-skin">
              {raridade?.icone && <img src={raridade.icone} alt="" />}
              <div>
                <h1>{skin.nome}</h1>
                <p className="fraco">
                  {skin.nomeArma}
                  {preco ? `, cerca de ${milhar(preco)} VP (${reais(preco)}), preço estimado pela raridade` : ""}
                </p>
              </div>
              {posse && temSkin(posse, skin) && <span className="selo">Você já tem</span>}
            </header>
            <Vitrine nome={skin.nome} imagem={skin.skin === armas[skin.arma]?.padrao ? armas[skin.arma].imagem : skin.imagem} niveis={skin.niveis} cores={skin.cores} />
          </div>
        )}
      </main>
      <Rodape />
    </>
  );
}
