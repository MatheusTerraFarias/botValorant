import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import { type Imagem, armamento, cards, chaveiros, raridades, sprays, titulos } from "@/lib/catalogo";
import { temSkin } from "@/lib/colecao";
import { exigirConta } from "@/lib/exigir-conta";
import { hojeBrasilia } from "@/lib/grupo";
import { type ItemDiaria, historicoDaConta } from "@/lib/historico";
import { TIPOS, dataCurta, jaVieram, maisApareceram, milhar, quandoFoi, quantasCabem, reais, vezAnterior } from "@/lib/loja";
import { lojaDe } from "@/lib/loja-dados";
import { LoginExpirado, ehVisita } from "@/lib/riot-cliente";
import { Abas } from "../abas";
import { Contado } from "../contado";
import { CarregandoItens, CartaoItem } from "../itens";
import { Aviso } from "../partes";
import { Rodape } from "../rodape";
import { Topo } from "../topo";
import { Contagem } from "./contagem";
import { Pesquisa } from "./pesquisa";

export const dynamic = "force-dynamic";
export const maxDuration = 60;
export const metadata: Metadata = { title: "Sua loja no HavenHub" };

export default async function Loja({ searchParams }: { searchParams: Promise<{ ver?: string | string[] }> }) {
  const conta = await exigirConta();
  const temHistorico = !ehVisita(conta.id); // quem guarda o histórico é o bot, só para quem tem conta
  const historico = temHistorico && (await searchParams).ver === "historico";
  return (
    <>
      <Topo conta={conta} em="loja" />
      <main className="conteudo">
        <h1>Sua loja</h1>
        {temHistorico && <Abas rotulo="Partes da loja" atual={historico ? "historico" : "hoje"} itens={[{ id: "hoje", nome: "Hoje", href: "/loja" }, { id: "historico", nome: "Histórico", href: "/loja?ver=historico" }]} />}
        <div className="troca">
          <Suspense key={String(historico)} fallback={<CarregandoItens texto={historico ? "Buscando as lojas guardadas…" : "Buscando sua loja na Riot…"} />}>
            {historico ? <Historico contaId={conta.id} /> : <Hoje contaId={conta.id} />}
          </Suspense>
        </div>
      </main>
      <Rodape />
    </>
  );
}

async function Hoje({ contaId }: { contaId: string }) {
  // O histórico é extra: sem ele, a loja aparece igual.
  const guardadas = ehVisita(contaId) ? [] : historicoDaConta(contaId).catch(() => []);
  let dados;
  try {
    dados = await lojaDe(contaId);
  } catch (e) {
    return <Aviso><p>{e instanceof LoginExpirado ? "Seu login da Riot expirou. Entre de novo para ver a loja." : "A Riot não respondeu agora. Tente de novo daqui a pouco."}</p></Aviso>;
  }
  const { loja, carteira, posse } = dados;
  const [{ skins }, rs, ch, sp, ca, ti] = await Promise.all([armamento(), raridades(), chaveiros(), sprays(), cards(), titulos()]);
  const dias = await guardadas;
  const Antes = ({ id }: { id: string }) => {
    const texto = vezAnterior(dias, id, hojeBrasilia());
    return texto && <span className="cabe fraco">{texto}</span>;
  };
  const acessorio = (id: string): Imagem | undefined => ch[id] ?? sp[id] ?? (ca[id] && { nome: ca[id].nome, imagem: ca[id].largo }) ?? ti[id];
  const daSkin = (id: string) => ({
    href: `/skin/${id}`, nome: skins[id]?.nome || "Skin nova", imagem: skins[id]?.imagem, raridade: rs[skins[id]?.tier], tem: skins[id] ? temSkin(posse, skins[id]) : posse.has(id),
  });
  return (
    <div className="surge">
      {carteira ? (
        <section className="saldo" aria-label="Seu saldo">
          <dl>
            <div><dt>VP</dt><dd><Contado texto={milhar(carteira.vp)} /></dd></div>
            <div><dt>Radianita</dt><dd><Contado texto={milhar(carteira.radianita)} /></dd></div>
            <div><dt>Créditos</dt><dd><Contado texto={milhar(carteira.kc)} /></dd></div>
          </dl>
          <p className="fraco">Dá para comprar {quantasCabem(carteira.vp, loja.diaria.itens.map((o) => o.preco))} de {loja.diaria.itens.length} skins de hoje.</p>
        </section>
      ) : <p className="fraco saldo">Não deu para ver seu saldo agora.</p>}

      <section>
        <Titulo nome="Loja diária" fim={loja.diaria.fim} />
        <ul className="itens surge">
          {loja.diaria.itens.map((o) => (
            <CartaoItem key={o.id} {...daSkin(o.id)}><Preco vp={o.preco} saldo={daSkin(o.id).tem ? undefined : carteira?.vp} /><Antes id={o.id} /></CartaoItem>
          ))}
        </ul>
      </section>

      {loja.mercado && (
        <section>
          <Titulo nome="Mercado noturno" fim={loja.mercado.fim} />
          <ul className="itens surge">
            {loja.mercado.itens.map((o) => (
              <CartaoItem key={o.id} {...daSkin(o.id)} desconto={o.desconto}><Preco vp={o.preco} original={o.original} saldo={daSkin(o.id).tem ? undefined : carteira?.vp} /><Antes id={o.id} /></CartaoItem>
            ))}
          </ul>
        </section>
      )}

      {loja.acessorios && (
        <section>
          <Titulo nome="Acessórios" fim={loja.acessorios.fim} />
          <ul className="itens surge">
            {loja.acessorios.itens.map((o) => (
              <CartaoItem key={o.id} href={`/acessorio/${o.id}`} nome={acessorio(o.id)?.nome || "Item novo"} imagem={acessorio(o.id)?.imagem} selo={TIPOS[o.tipo]}>
                <span className="preco"><strong>{milhar(o.preco)} CR</strong></span>
              </CartaoItem>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}

const Titulo = ({ nome, fim }: { nome: string; fim: number }) => <div className="titulo-loja"><h2>{nome}</h2><Contagem fim={fim} /></div>;

/** [saldo]: seus VP; undefined = você já tem a skin, ou a Riot não mostrou o saldo. */
const Preco = ({ vp, original, saldo }: { vp: number; original?: number; saldo?: number }) => (
  <>
    <span className="preco">
      <strong>{milhar(vp)} VP</strong>
      {original !== undefined && <s className="fraco"><span className="so-leitor">Antes: </span>{milhar(original)}</s>}
      <span className="fraco">{reais(vp)}</span>
    </span>
    {saldo !== undefined && (saldo >= vp ? <span className="cabe bom">Cabe no seu saldo</span> : <span className="cabe fraco">Faltam {milhar(vp - saldo)} VP</span>)}
  </>
);

const DIAS_NA_TELA = 30;

async function Historico({ contaId }: { contaId: string }) {
  const [dias, { skins }, rs] = await Promise.all([historicoDaConta(contaId).catch(() => null), armamento(), raridades()]);
  if (!dias) return <Aviso><p>Não deu para carregar o histórico agora. Tente de novo daqui a pouco.</p></Aviso>;
  if (!dias.length) return <Aviso><p>Ainda não há lojas guardadas. O bot guarda a sua uma vez por dia.</p></Aviso>;
  const Miniaturas = ({ itens }: { itens: (ItemDiaria & { desconto?: number })[] }) => (
    <ul className="miniaturas">
      {itens.map((o) => (
        <li key={o.id}>
          <Link href={`/skin/${o.id}`} prefetch={false}>
            {skins[o.id]?.imagem && <img src={skins[o.id].imagem!} alt="" loading="lazy" />}
            <span>{skins[o.id]?.nome || "Skin nova"}</span>
            <span className="fraco">{milhar(o.preco)} VP{!!o.desconto && ` (−${o.desconto}%)`}</span>
          </Link>
        </li>
      ))}
    </ul>
  );
  const hoje = hojeBrasilia();
  const vistas = jaVieram(dias).map(({ id, vezes, ultima }) => {
    const nome = skins[id]?.nome || "Skin nova";
    return {
      id, nome, cartao: (
        <CartaoItem key={id} href={`/skin/${id}`} nome={nome} imagem={skins[id]?.imagem} raridade={rs[skins[id]?.tier]}>
          <span>Última vez: {quandoFoi(ultima, hoje)}</span>
          <span className="fraco">{vezes === 1 ? "Apareceu 1 vez" : `Apareceu ${vezes} vezes`}</span>
        </CartaoItem>
      ),
    };
  });
  return (
    <div className="surge">
      <Pesquisa vistas={vistas} desde={dataCurta(dias.at(-1)!.data)}>
      <section>
        <h2>Mais apareceram</h2>
        <ol className="itens">
          {maisApareceram(dias).map(([id]) => vistas.find((v) => v.id === id)!.cartao)}
        </ol>
      </section>
      <section>
        <h2>Últimos dias</h2>
        <ul className="dias">
          {dias.slice(0, DIAS_NA_TELA).map((d) => (
            <li key={d.data}>
              <div><h3>{dataCurta(d.data)}</h3><p className="fraco">{milhar(d.diaria.reduce((n, o) => n + o.preco, 0))} VP</p></div>
              <div>
                <Miniaturas itens={d.diaria} />
                {!!d.mercado?.length && <><p className="fraco">Mercado noturno</p><Miniaturas itens={d.mercado} /></>}
              </div>
            </li>
          ))}
        </ul>
      </section>
      </Pesquisa>
    </div>
  );
}
