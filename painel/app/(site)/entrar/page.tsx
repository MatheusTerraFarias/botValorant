import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { contaAtual } from "@/lib/exigir-conta";
import { AUTHORIZE_URL } from "@/lib/riot";
import { Rodape } from "../rodape";
import { Entrada } from "./entrada";
import { EntrarComRiot } from "./riot";

export const dynamic = "force-dynamic";
export const metadata: Metadata = { title: "Entrar no HavenHub" };

export default async function Entrar() {
  if (await contaAtual()) redirect("/");
  return (
    <>
    <main className="entrar">
      <div className="entrar-texto">
        <p className="marca"><img src="/icon.svg" alt="" width="40" height="40" /><span>Haven<b>Hub</b></span></p>
        <h1>Entre com o app</h1>
        <ol>
          <li>Abra o HavenHub no celular.</li>
          <li>Vá em Configurações e toque em Entrar no site.</li>
          <li>Aponte para o código, ou digite as letras.</li>
        </ol>
        <a className="botao" href="/baixar">Baixar o app para Android</a>
      </div>
      <Entrada />
      <EntrarComRiot login={AUTHORIZE_URL} />
    </main>
    <Rodape />
    </>
  );
}
