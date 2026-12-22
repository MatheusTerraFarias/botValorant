import { Abas } from "./abas";
import { sairDoSite } from "./acoes";

const PAGINAS = [
  { id: "perfil", nome: "Perfil", href: "/" }, { id: "loja", nome: "Loja", href: "/loja" },
  { id: "colecao", nome: "Coleção", href: "/colecao" }, { id: "jogadores", nome: "Jogadores", href: "/jogadores" },
];

export function Topo({ nome, em }: { nome: string; em?: "perfil" | "loja" | "colecao" | "jogadores" }) {
  return (
    <header className="topo">
      <div className="topo-dentro">
        <span className="marca">HavenHub</span>
        <Abas itens={PAGINAS} atual={em} rotulo="Páginas" classe="topo-nav" rolar />
        <span className="topo-nome">{nome}</span>
        <form action={sairDoSite}>
          <button className="botao-quieto">Sair</button>
        </form>
      </div>
    </header>
  );
}
