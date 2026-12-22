import Link from "next/link";
import type { CSSProperties, ReactNode } from "react";
import type { Raridade, Skin } from "@/lib/catalogo";

/** Cartão de skin ou acessório; a borda tem a cor da raridade e as raras (Exclusiva, Ultra) ganham brilho. */
export function CartaoItem({ href, nome, imagem, raridade, selo, desconto, tem, marcado, children }: {
  href: string; nome: string; imagem?: string | null; raridade?: Raridade; selo?: string; desconto?: number; tem?: boolean; marcado?: string; children?: ReactNode;
}) {
  const rara = raridade?.dev === "Exclusive" || raridade?.dev === "Ultra";
  return (
    <li>
      <Link href={href} prefetch={false} className={`item${rara ? " rara" : ""}`} style={raridade?.cor ? ({ "--raridade": raridade.cor } as CSSProperties) : undefined}>
        <span className="item-dentro">
          <span className="item-imagem">
            {imagem ? <img src={imagem} alt="" loading="lazy" /> : <span className="fraco" aria-hidden="true">{nome}</span>}
          </span>
          {(selo || desconto || tem) && (
            <span className="selos">
              {tem && <span className="selo">Você já tem</span>}
              {selo && <span className="selo quieto">{selo}</span>}
              {!!desconto && <span className="selo oferta">−{desconto}%</span>}
            </span>
          )}
          <strong className="item-nome">{nome}</strong>
          {marcado && <span className="bom">{marcado}</span>}
          {children}
        </span>
      </Link>
    </li>
  );
}

export const CartaoSkin = ({ skin, raridades, ...resto }: { skin: Skin; raridades: Record<string, Raridade>; imagem?: string | null; marcado?: string; tem?: boolean }) => (
  <CartaoItem href={`/skin/${skin.id}`} nome={skin.nome} imagem={skin.imagem} raridade={raridades[skin.tier]} {...resto} />
);

export function CarregandoItens({ texto }: { texto: string }) {
  return (
    <div className="carregando" role="status">
      <p>{texto}</p>
      <div className="itens">{[0, 1, 2, 3].map((i) => <div key={i} className="esqueleto item-vazio" />)}</div>
    </div>
  );
}
