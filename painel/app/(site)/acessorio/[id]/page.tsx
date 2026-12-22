import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { cards, chaveiros, sprays, titulos } from "@/lib/catalogo";
import { exigirConta } from "@/lib/exigir-conta";
import { UUID } from "@/lib/riot-cliente";
import { Aviso } from "../../partes";
import { Rodape } from "../../rodape";
import { Topo } from "../../topo";
import { Voltar } from "../../voltar";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Acessório no HavenHub" };

export default async function Acessorio({ params }: { params: Promise<{ id: string }> }) {
  const conta = await exigirConta();
  const id = (await params).id.toLowerCase();
  if (!UUID.test(id)) notFound();
  const [ch, sp, ca, ti] = await Promise.all([chaveiros(), sprays(), cards(), titulos()]);
  const [tipo, nome, fotos] =
    ch[id] ? ["Chaveiro", ch[id].nome, [ch[id].imagem]]
    : sp[id] ? ["Spray", sp[id].nome, [sp[id].animacao ?? sp[id].imagem]]
    : ca[id] ? ["Card", ca[id].nome, [ca[id].alto, ca[id].largo, ca[id].pequeno]]
    : ti[id] ? ["Título", ti[id].nome, []] : [null, "", []];
  return (
    <>
      <Topo nome={conta.nome} />
      <main className="conteudo">
        <Voltar href="/loja" />
        {!tipo ? <Aviso><p>Esse item é novo e ainda não está no catálogo. Tente de novo amanhã.</p></Aviso> : (
          <div className="surge">
            <h1>{nome}</h1>
            <p className="fraco">{tipo}</p>
            {fotos.some(Boolean) && <div className="fotos">{fotos.map((f) => f && <img key={f} src={f} alt="" />)}</div>}
          </div>
        )}
      </main>
      <Rodape />
    </>
  );
}
