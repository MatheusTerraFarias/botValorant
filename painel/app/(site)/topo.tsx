import Link from "next/link";
import { Suspense } from "react";
import { cards, tiers } from "@/lib/catalogo";
import { ultimoElo } from "@/lib/grupo";
import { ehVisita } from "@/lib/riot-cliente";
import type { ContaSite } from "@/lib/sessao-site";
import { Abas } from "./abas";
import { sairDoSite } from "./acoes";
import { Icone } from "./icones";

const PAGINAS = [
  { id: "perfil", nome: "Perfil", href: "/" }, { id: "loja", nome: "Loja", href: "/loja" },
  { id: "colecao", nome: "Coleção", href: "/colecao" }, { id: "galera", nome: "Galera", href: "/galera" },
  { id: "miras", nome: "Miras", href: "/miras" }, { id: "jogadores", nome: "Jogadores", href: "/jogadores" },
] as const;
const ITENS = PAGINAS.map((p) => ({ ...p, icone: <Icone nome={p.id} /> }));

/** No celular a navegação vira a barra de baixo, como no app. */
export function Topo({ conta, em }: { conta: ContaSite; em?: (typeof PAGINAS)[number]["id"] }) {
  return (
    <header className="topo">
      <div className="topo-dentro">
        <Link href="/" className="marca">
          <img src="/icon.svg" alt="" width="40" height="40" />
          <span>Haven<b>Hub</b></span>
        </Link>
        <Abas itens={ITENS} atual={em} rotulo="Páginas" classe="topo-nav" rolar />
        <div className="topo-conta">
          <Suspense fallback={<span className="topo-nome">{conta.nome}</span>}><Quem conta={conta} /></Suspense>
          <button className="topo-sair" popoverTarget="sair" aria-label="Sair" title="Sair"><Icone nome="sair" /></button>
          <form action={sairDoSite} id="sair" popover="auto" className="sair">
            <button className="botao-quieto">Sair deste aparelho</button>
            {!ehVisita(conta.id) && (
              <>
                <button className="botao-quieto" name="todos" value="1">Sair de todos os aparelhos</button>
                <p className="fraco">Fecha o site em todos os navegadores. O app no celular continua conectado.</p>
              </>
            )}
          </form>
        </div>
      </div>
    </header>
  );
}

/** Nick, card e elo que o bot guardou por último; sem eles, só o nome. */
async function Quem({ conta }: { conta: ContaSite }) {
  const [elo, cs, ts] = await Promise.all([ehVisita(conta.id) ? null : ultimoElo(conta.id).catch(() => null), cards(), tiers()]);
  const arte = cs[elo?.card?.toLowerCase() ?? ""]?.pequeno;
  const n = elo?.tier ?? 0, tem = n >= 3, tier = elo ? ts[tem ? n : 0] : undefined;
  return (
    <>
      {arte && <img src={arte} alt="" className="topo-card" width="40" height="40" />}
      <span className="topo-nome">
        <strong>{elo?.nick?.split("#")[0] || conta.nome}</strong>
        {tier?.nome && <span className="topo-elo">{tier.imagem && <img src={tier.imagem} alt="" width="18" height="18" />}{tem ? tier.nome : "Sem elo"}</span>}
      </span>
    </>
  );
}
