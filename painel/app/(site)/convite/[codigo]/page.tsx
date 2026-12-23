import type { Metadata } from "next";
import { headers } from "next/headers";
import { formatarCodigo, normalizarCodigo } from "@/lib/convites";
import { CONVITE_INVALIDO, conviteDe } from "@/lib/galeras";
import { MUITAS, ipDentroDoLimite } from "@/lib/limite";
import { Rodape } from "../../rodape";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Convite para uma galera no HavenHub" };

/** Aonde o link do convite leva. A página é aberta: mostra só o nome da galera e quem criou, nunca quem está nela. */
export default async function Convite({ params }: { params: Promise<{ codigo: string }> }) {
  const codigo = normalizarCodigo((await params).codigo);
  const podeVer = await ipDentroDoLimite(await headers(), "convite", 30);
  const convite = codigo && podeVer ? await conviteDe(codigo) : null;
  return (
    <>
      <main className="convite">
        <p className="marca"><img src="/icon.svg" alt="" width="40" height="40" /><span>Haven<b>Hub</b></span></p>
        {convite && codigo ? (
          <>
            <h1>{convite.nome}</h1>
            <p>{convite.dono} está te chamando para esta galera: o ranking de Valorant de vocês, com a loja do dia, o elo e as partidas de cada um.</p>
            <p className="codigo">{formatarCodigo(codigo)}</p>
            <div className="acoes">
              <a className="botao" href={`havenhub://convite/${codigo}`}>Abrir no app</a>
              <a className="botao" href="/baixar">Baixar o app para Android</a>
            </div>
            <p className="fraco">Acabou de baixar? Entre com a sua conta Riot, abra a aba Galera, toque em Tenho um convite e digite o código.</p>
          </>
        ) : (
          <>
            <h1>Convite</h1>
            <p>{podeVer ? CONVITE_INVALIDO : MUITAS}</p>
            <a className="botao" href="/baixar">Baixar o app para Android</a>
          </>
        )}
      </main>
      <Rodape />
    </>
  );
}
