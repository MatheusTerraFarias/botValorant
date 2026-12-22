import { redirect } from "next/navigation";
import { entrar } from "../../actions";
import { temSessao } from "@/lib/exigir-sessao";

export const dynamic = "force-dynamic";

export default async function Login({
  searchParams,
}: {
  searchParams: Promise<{ erro?: string }>;
}) {
  if (await temSessao()) redirect("/admin");
  const { erro } = await searchParams;
  return (
    <main className="centro">
      <form action={entrar} className="cartao login">
        <h1>Haven<span style={{ color: "#2EE6C5" }}>Hub</span></h1>
        <label htmlFor="senha">Senha</label>
        <input id="senha" name="senha" type="password" autoComplete="current-password" required autoFocus />
        {erro ? <p className="erro">{erro === "2" ? "Muitas tentativas. Espere 15 minutos." : "Senha incorreta."}</p> : null}
        <button type="submit" className="btn primario">Entrar</button>
      </form>
    </main>
  );
}
