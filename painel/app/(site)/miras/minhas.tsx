"use client";

import { type FormEvent, useState } from "react";
import { codigoValido, salvasDe } from "@/lib/miras";
import { useGuardado } from "../guardado";
import { CartaoMira, Previa } from "./cartao";

export function Minhas() {
  const [salvas, guardar] = useGuardado("havenhub:miras", salvasDe);
  const [nome, setNome] = useState(""), [texto, setTexto] = useState(""), [erro, setErro] = useState("");
  const codigo = codigoValido(texto), ruim = texto.trim() !== "" && !codigo;
  const salvar = (e: FormEvent) => {
    e.preventDefault();
    if (!codigo || !salvas) return;
    // O mesmo código não entra duas vezes: o nome novo fica no lugar do antigo.
    if (!guardar([{ nome: nome.trim() || "Minha mira", codigo }, ...salvas.filter((m) => m.codigo !== codigo)])) return setErro("Este navegador não deixou guardar a mira.");
    setNome(""); setTexto(""); setErro("");
  };
  return (
    <>
      <form className="nova-mira" onSubmit={salvar}>
        <div className="nova-campos">
          <label>Código da mira<input value={texto} onChange={(e) => setTexto(e.target.value)} required maxLength={1000} autoComplete="off" spellCheck={false} aria-invalid={ruim} aria-describedby="mira-ajuda" /></label>
          <label>Nome (opcional)<input value={nome} onChange={(e) => setNome(e.target.value)} maxLength={40} autoComplete="off" /></label>
          <p id="mira-ajuda" className={ruim || erro ? "ruim" : "fraco"} role="status">{erro || (ruim ? "Código inválido. Copie de novo, sem espaços no meio." : "No jogo: Configurações, Mira, Exportar.")}</p>
          <button className="botao" disabled={!codigo}>Salvar mira</button>
        </div>
        {codigo ? <Previa codigo={codigo} nome="nova" /> : <div className="previa previa-vazia fraco">A prévia aparece aqui</div>}
      </form>
      {salvas?.length === 0 && <p className="aviso">Você ainda não salvou nenhuma mira neste navegador.</p>}
      <ul className="miras">
        {salvas?.map((m) => <CartaoMira key={m.codigo} {...m} remover={() => guardar(salvas.filter((x) => x.codigo !== m.codigo))} />)}
      </ul>
      <p className="fraco nota">Ficam guardadas só neste navegador. As que você salvou no app continuam no celular.</p>
    </>
  );
}
