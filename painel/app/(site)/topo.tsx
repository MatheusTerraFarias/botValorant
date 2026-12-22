import Link from "next/link";
import { sairDoSite } from "./acoes";

export function Topo({ nome, em }: { nome: string; em?: "perfil" | "jogadores" }) {
  return (
    <header className="topo">
      <div className="topo-dentro">
        <span className="marca">HavenHub</span>
        <nav className="topo-nav" aria-label="Páginas">
          <Link href="/" aria-current={em === "perfil" ? "page" : undefined}>Perfil</Link>
          <Link href="/jogadores" aria-current={em === "jogadores" ? "page" : undefined}>Jogadores</Link>
        </nav>
        <span className="topo-nome">{nome}</span>
        <form action={sairDoSite}>
          <button className="botao-quieto">Sair</button>
        </form>
      </div>
    </header>
  );
}
