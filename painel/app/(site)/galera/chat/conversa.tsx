"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { Fragment, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { LIMITE_PUXADA, puxada, type CartaoPronto, type Mensagem, type Opcao, type Pagina, type Resposta, abreBloco, horaDe, juntar, outroDia, rotuloDoDia, trecho } from "@/lib/chat-lista";
import { marcar, pedacos, sugestoes } from "@/lib/mencao";
import { useGuardado } from "../../guardado";

export type Pessoa = { nome: string; voce: boolean; card: string | null; puuid: string | null; href: string };
type Campos = Record<string, string | number>;
/** O que foi mandado e ainda não voltou do servidor. `entregue`: ele já aceitou. */
type Envio = { chave: string; campos: Campos; resposta: Resposta | null; erro?: string; entregue?: boolean };

const MAXIMO = 300, PAGINA = 50; // PAGINA é a do ler_chat, no banco
const letras = (t: string) => [...t];
const avisoLido = (v: unknown) => (Array.isArray(v) ? v.filter((x) => x === 1) : []);

class Recusa extends Error { constructor(readonly status: number, msg: string) { super(msg); } }

export function Conversa({ galera, pessoas }: { galera: string | null; pessoas: Record<string, Pessoa> }) {
  const [mensagens, setMensagens] = useState<Mensagem[] | null>(null);
  const [envios, setEnvios] = useState<Envio[]>([]);
  const [modera, setModera] = useState(false);
  const [temMais, setTemMais] = useState(false);
  const [aviso, setAviso] = useState("");
  const [respondendo, setRespondendo] = useState<Resposta | null>(null);
  const [semConexao, setSemConexao] = useState(false);
  const [aceito, setAceito] = useGuardado("havenhub:chat-aviso", avisoLido);
  const atual = useRef<{ ultima?: number; entregues: Set<string>; movimento: number }>({ entregues: new Set(), movimento: 0 });
  const fila = useRef<Promise<unknown>>(Promise.resolve()), fim = useRef<HTMLDivElement>(null);
  const router = useRouter();
  const nomes = useMemo(() => Object.values(pessoas).map((p) => p.nome), [pessoas]);
  const outros = useMemo(() => Object.values(pessoas).filter((p) => !p.voce).map((p) => p.nome), [pessoas]);

  const pedir = useCallback(async <T,>(campos: object): Promise<T> => {
    const r = await fetch("/api/site/chat", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ ...(galera && { galera }), ...campos }) });
    const corpo = await r.json().catch(() => ({}));
    if (r.status === 401) router.replace("/entrar");
    if (r.status === 403) router.replace("/galera"); // saiu ou foi tirado da galera com o chat aberto
    if (!r.ok) throw new Recusa(r.status, corpo.erro ?? "Não deu certo agora. Tente de novo.");
    return corpo;
  }, [galera, router]);

  const buscar = useCallback(async () => {
    const a = atual.current, depois = a.ultima, jaLa = [...a.entregues];
    try {
      const p = await pedir<Pagina>({ acao: "ler", ...(depois !== undefined && { depois }) });
      const nova = p.mensagens.at(-1)?.id;
      if (nova !== undefined && nova > (a.ultima ?? -1)) { a.ultima = nova; a.movimento = Date.now(); }
      setMensagens((l) => juntar(l ?? [], p));
      if (depois === undefined) setTemMais(p.mensagens.length >= PAGINA);
      setModera(p.modera);
      // Já estavam no servidor antes desta leitura: a de verdade está na lista, ou alguém já apagou.
      setEnvios((es) => es.filter((e) => !jaLa.includes(e.chave)));
      setSemConexao(false);
    } catch (e) {
      if (e instanceof Recusa && (e.status === 401 || e.status === 403)) return false;
      setSemConexao(true);
    }
    return true;
  }, [pedir]);

  // De 4 em 4 s; parado há 2 minutos, de 15 em 15; com a aba escondida, nada.
  useEffect(() => {
    let vivo = true, espera: ReturnType<typeof setTimeout> | undefined, lendo = false;
    atual.current.movimento = Date.now();
    const rodar = async () => {
      if (lendo || document.hidden) return;
      lendo = true;
      const segue = await buscar();
      lendo = false;
      if (vivo && segue) espera = setTimeout(rodar, Date.now() - atual.current.movimento > 120_000 ? 15_000 : 4_000);
    };
    const visivel = () => { clearTimeout(espera); if (!document.hidden) rodar(); };
    rodar();
    document.addEventListener("visibilitychange", visivel);
    return () => { vivo = false; clearTimeout(espera); document.removeEventListener("visibilitychange", visivel); };
  }, [buscar]);

  const mandar = (e: Envio) => {
    atual.current.movimento = Date.now();
    // Uma de cada vez, para chegarem na ordem em que foram escritas.
    fila.current = fila.current.then(async () => {
      try {
        await pedir({ acao: "enviar", envio: e.chave, ...e.campos });
        atual.current.entregues.add(e.chave);
        setEnvios((es) => es.map((x) => (x.chave === e.chave ? { ...x, entregue: true } : x)));
        await buscar();
      } catch (falha) {
        const erro = falha instanceof Recusa ? falha.message : "Sem conexão.";
        setEnvios((es) => es.map((x) => (x.chave === e.chave ? { ...x, erro } : x)));
      }
    });
  };
  const enviar = (campos: Campos) => {
    const e = { chave: crypto.randomUUID(), campos: respondendo ? { ...campos, responde: respondendo.id } : campos, resposta: respondendo };
    setRespondendo(null);
    setEnvios((es) => [...es, e]);
    mandar(e);
    requestAnimationFrame(() => { if (fim.current) fim.current.scrollTop = 0; });
  };
  const tentar = (e: Envio) => {
    const nova = { chave: e.chave, campos: e.campos, resposta: e.resposta };
    setEnvios((es) => es.map((x) => (x.chave === e.chave ? nova : x)));
    mandar(nova);
  };
  const antigas = async () => {
    try {
      const p = await pedir<Pagina>({ acao: "ler", antes: mensagens![0].id });
      setTemMais(p.mensagens.length >= PAGINA);
      setMensagens((l) => juntar(l ?? [], p));
    } catch { setAviso("Não deu para buscar as mensagens antigas. Tente de novo."); }
  };
  const apagar = async (m: Mensagem) => {
    if (!confirm("Apagar esta mensagem para todos?")) return;
    try {
      await pedir({ acao: "apagar", id: m.id });
      setMensagens((l) => l && l.filter((x) => x.id !== m.id));
      setAviso("Mensagem apagada.");
    } catch (e) { setAviso(e instanceof Recusa ? e.message : "Sem conexão. A mensagem não foi apagada."); }
  };

  /** Rola até a mensagem respondida e a acende por um instante. */
  const irAte = (id: number) => {
    const fala = document.getElementById(`fala-${id}`);
    fala?.scrollIntoView({ block: "center" });
    fala?.querySelector(".fala-corpo")?.animate([{ filter: "brightness(1.7)" }, { filter: "none" }], 1200);
  };
  const citada = (r?: Resposta | null) => r && <Citada r={r} aoIr={mensagens?.some((x) => x.id === r.id) ? () => irAte(r.id) : undefined} />;

  return (
    <section className="conversa" aria-label="Conversa da galera">
      {/* A rolagem de baixo para cima mantém o fim à vista quando chega mensagem, e o lugar de quem está lendo as antigas. */}
      <div className="conversa-rola" ref={fim} tabIndex={0} role="group" aria-label="Mensagens">
        <div>
          {temMais && <button type="button" className="botao-quieto conversa-antigas" onClick={antigas}>Ver mensagens mais antigas</button>}
          {!mensagens ? <p className="fraco conversa-meio" role="status">{semConexao ? "Não deu para abrir a conversa. Tentando de novo…" : "Abrindo a conversa…"}</p>
            : !mensagens.length && !envios.length && <p className="fraco conversa-meio">Ninguém falou nada ainda. Comece a conversa.</p>}
          <ol role="log">
            {mensagens?.map((m, i) => {
              const antes = mensagens[i - 1];
              return (
                <Fragment key={m.id}>
                  {outroDia(antes, m) && <li className="fraco conversa-meio">{rotuloDoDia(m.em)}</li>}
                  {m.tipo === "sistema" ? <li className="fraco conversa-meio">{m.nome} {m.texto} às {horaDe(m.em)}</li>
                    : <Fala m={m} nomes={nomes} abre={abreBloco(antes, m)} de={pessoas[m.conta]} citada={citada(m.resposta)} aoResponder={() => setRespondendo({ id: m.id, nome: m.nome, voce: m.voce, tipo: m.tipo, texto: m.texto })} aoApagar={m.voce || modera ? () => apagar(m) : undefined} />}
                </Fragment>
              );
            })}
            {envios.map((e) => (
              <li key={e.chave} className="fala minha indo">
                <div className="fala-corpo">
                  {citada(e.resposta)}
                  <p>{e.campos.texto ?? "Cartão"}</p>
                  <span className="fala-hora">{e.erro ? "Não enviada" : "Enviando…"}</span>
                </div>
                {e.erro && (
                  <div className="fala-erro" role="alert">
                    <p className="ruim">{e.erro}</p>
                    <button type="button" className="botao-quieto" onClick={() => tentar(e)}>Tentar de novo</button>
                    <button type="button" className="botao-quieto" onClick={() => setEnvios((es) => es.filter((x) => x.chave !== e.chave))}>Descartar</button>
                  </div>
                )}
              </li>
            ))}
          </ol>
        </div>
      </div>
      <p className="so-leitor" role="status">{aviso}</p>
      {semConexao && mensagens && <p className="ruim conversa-queda" role="status">Sem conexão. Tentando de novo…</p>}
      {aceito && (aceito.length ? <Escrever nomes={outros} aoEnviar={enviar} pedir={pedir} respondendo={respondendo} aoDesistir={() => setRespondendo(null)} /> : (
        <div className="conversa-aviso">
          <strong>Antes de escrever</strong>
          <p>Todos da galera leem o que você mandar, e quem entrar depois também. As mensagens ficam 30 dias no servidor do HavenHub e não são cifradas de ponta a ponta: quem cuida do HavenHub consegue ler. Não mande senhas.</p>
          <button type="button" className="botao" onClick={() => setAceito([1])}>Entendi</button>
        </div>
      ))}
    </section>
  );
}

/** A mensagem respondida, dentro da resposta. Clicar leva até ela, se estiver na tela. */
function Citada({ r, aoIr }: { r: Resposta; aoIr?: () => void }) {
  const dentro = <>{r.tipo && <strong>{r.voce ? "Você" : r.nome}</strong>}<span>{trecho(r)}</span></>;
  return aoIr ? <button type="button" className="citada" onClick={aoIr}>{dentro}</button> : <div className="citada">{dentro}</div>;
}

function Fala({ m, nomes, abre, de, citada, aoResponder, aoApagar }: { m: Mensagem; nomes: string[]; abre: boolean; de?: Pessoa; citada: React.ReactNode; aoResponder: () => void; aoApagar?: () => void }) {
  const foto = de?.card ? <img src={de.card} alt="" className="card-membro" /> : <span className="card-membro" />;
  const toque = useRef<number | null>(null); // onde o dedo encostou
  const soltar = (e: React.PointerEvent<HTMLLIElement>) => {
    if (e.type === "pointerup" && toque.current !== null && puxada(e.clientX - toque.current) >= LIMITE_PUXADA) aoResponder();
    toque.current = null;
    e.currentTarget.style.removeProperty("--puxada");
    delete e.currentTarget.dataset.puxada;
  };
  return (
    <li id={`fala-${m.id}`} className={`fala${m.voce ? " minha" : ""}${abre ? " abre" : ""}`}
      onPointerDown={(e) => { if (e.pointerType === "touch" && e.isPrimary) toque.current = e.clientX; }}
      onPointerMove={(e) => {
        if (toque.current === null || !e.isPrimary) return;
        const x = puxada(e.clientX - toque.current);
        e.currentTarget.style.setProperty("--puxada", `${x}px`);
        e.currentTarget.dataset.puxada = x >= LIMITE_PUXADA ? "responde" : "";
      }}
      onPointerUp={soltar} onPointerCancel={soltar}
      onMouseDown={(e) => { if (e.detail > 1) e.preventDefault(); /* o segundo clique não seleciona a palavra */ }}
      onDoubleClick={(e) => { if (!(e.target as Element).closest("a, button")) aoResponder(); }}>
      {!m.voce && abre && foto}
      {abre && (m.voce ? <span className="so-leitor">Você:</span> : de ? <Link href={de.href} className="fala-nome">{m.nome}</Link> : <span className="fala-nome">{m.nome}</span>)}
      <div className="fala-corpo">
        {citada}
        {m.tipo === "texto" ? <p>{pedacos(m.texto ?? "", nomes).map((t, i) => (i % 2 ? <strong key={i} className="marcado">{t}</strong> : t))}</p> : m.cartao ? <Cartao c={m.cartao} de={m.voce ? null : de?.puuid} /> : <p className="fraco">Atualize a página para ver esta mensagem.</p>}
        <span className="fala-hora">{horaDe(m.em)}</span>
      </div>
      <div className="fala-acoes">
        <button type="button" onClick={aoResponder}>Responder</button>
        {aoApagar && <button type="button" className="apaga" onClick={aoApagar}>Apagar</button>}
      </div>
    </li>
  );
}

/** [de]: puuid de quem mandou; null = você; undefined = sem dado, e a partida não abre. */
function Cartao({ c, de }: { c: CartaoPronto; de?: string | null }) {
  const href = c.partida && de !== undefined ? `/partida/${c.partida}${de ? `?de=${de}` : ""}` : c.skin ? `/skin/${c.skin}` : null;
  const dentro = (
    <>
      <span className={c.fundo ? "cartao-chat-topo com-mapa" : c.larga ? "cartao-chat-topo larga" : "cartao-chat-topo"}>
        {c.fundo && <img src={c.fundo} alt="" className="cartao-chat-fundo" />}
        {c.imagem && <img src={c.imagem} alt="" className="cartao-chat-imagem" />}
        <span><strong className={c.tom}>{c.titulo}</strong><span>{c.detalhe}</span></span>
      </span>
      {c.numeros.length > 0 && <span className="cartao-chat-numeros">{c.numeros.map(([rotulo, valor, tom]) => <span key={rotulo}><strong className={tom}>{valor}</strong><span>{rotulo}</span></span>)}</span>}
    </>
  );
  return href ? <Link href={href} className="cartao-chat" prefetch={false}>{dentro}</Link> : <div className="cartao-chat">{dentro}</div>;
}

const TIPOS = [["partida", "Partida", "Uma das suas últimas"], ["numeros", "Meus números", "K/D, HS, vitórias e elo da semana"], ["maestria", "Maestria", "O nível de um agente"], ["loja", "Loja", "Uma skin da sua loja de hoje"]] as const;
const VAZIO: Record<string, string> = { partida: "Nenhuma partida sua chegou ao HavenHub ainda.", maestria: "A Riot não mostrou a sua maestria agora.", loja: "A sua loja de hoje ainda não chegou ao HavenHub." };

function Escrever({ nomes, aoEnviar, pedir, respondendo, aoDesistir }: { nomes: string[]; respondendo: Resposta | null; aoDesistir: () => void; aoEnviar: (campos: Campos) => void; pedir: <T>(campos: object) => Promise<T> }) {
  const [texto, setTexto] = useState("");
  const [cursor, setCursor] = useState(0);
  const campo = useRef<HTMLTextAreaElement>(null);
  const [tipo, setTipo] = useState<string | null>(null);
  const [opcoes, setOpcoes] = useState<Opcao[] | string | null>(null);
  const janela = useRef<HTMLDialogElement>(null), pedido = useRef("");
  const n = letras(texto).length;
  useEffect(() => { if (respondendo) campo.current?.focus(); }, [respondendo]);
  const sugeridos = sugestoes(texto, cursor, nomes);
  const marcarPessoa = (nome: string) => {
    const [novo, onde] = marcar(texto, cursor, nome);
    setTexto(letras(novo).slice(0, MAXIMO).join("")); setCursor(onde);
    requestAnimationFrame(() => { campo.current?.focus(); campo.current?.setSelectionRange(onde, onde); });
  };
  const mandar = () => {
    if (!texto.trim()) return;
    aoEnviar({ texto });
    setTexto("");
  };
  const escolher = (campos: Campos) => { aoEnviar(campos); janela.current?.close(); };
  const abrirTipo = async (t: string) => {
    if (t === "numeros") return escolher({ tipo: t });
    pedido.current = t;
    setTipo(t); setOpcoes(null);
    const chegou = await pedir<{ opcoes: Opcao[] }>({ acao: "opcoes", tipo: t }).then((r) => r.opcoes, (e) => (e instanceof Recusa ? e.message : "Sem conexão. Tente de novo."));
    if (pedido.current === t) setOpcoes(chegou);
  };
  return (
    <form className="escrever" onSubmit={(e) => { e.preventDefault(); mandar(); }}>
      {respondendo && (
        <div className="respondendo">
          <Citada r={respondendo} />
          <button type="button" className="botao-quieto" aria-label="Não responder mais" onClick={() => { aoDesistir(); campo.current?.focus(); }}>
            <svg className="icone" viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" /></svg>
          </button>
        </div>
      )}
      {sugeridos.length > 0 && <div className="marcar" role="group" aria-label="Marcar alguém">{sugeridos.map((nome) => <button key={nome} type="button" className="botao-quieto" onClick={() => marcarPessoa(nome)}>@{nome}</button>)}</div>}
      <button type="button" className="botao-quieto escrever-mais" aria-label="Mandar partida, números, maestria ou loja" onClick={() => { setTipo(null); janela.current?.showModal(); }}>
        <svg className="icone" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg>
      </button>
      <label>
        <span className="so-leitor">Mensagem</span>
        <textarea ref={campo} onSelect={(e) => setCursor(e.currentTarget.selectionEnd)} value={texto} rows={1} placeholder="Mensagem" onChange={(e) => { setTexto(letras(e.target.value).slice(0, MAXIMO).join("")); setCursor(e.target.selectionEnd); }}
          onKeyDown={(e) => { if (e.key === "Escape") aoDesistir(); if (e.key === "Enter" && !e.shiftKey && !e.nativeEvent.isComposing) { e.preventDefault(); mandar(); } }} />
        {n > MAXIMO - 50 && <span className="fraco">{n}/{MAXIMO}</span>}
      </label>
      <button className="botao" aria-disabled={!texto.trim()}>Enviar</button>
      <dialog ref={janela} className="anexar" aria-label="Mandar no chat" onClose={() => { pedido.current = ""; }} onClick={(e) => e.target === e.currentTarget && janela.current?.close()}>
        <div>
          <h2>{tipo ? TIPOS.find(([t]) => t === tipo)![1] : "Mandar no chat"}</h2>
          {!tipo ? <Lista itens={TIPOS.map(([t, titulo, detalhe]) => ({ titulo, detalhe, imagem: null, campos: { tipo: t } }))} aoEscolher={(o) => abrirTipo(o.campos.tipo as string)} />
            : !opcoes ? <p className="fraco" role="status">Buscando…</p>
              : typeof opcoes === "string" ? <p role="alert">{opcoes}</p>
                : opcoes.length ? <Lista itens={opcoes} aoEscolher={(o) => escolher(o.campos)} /> : <p className="fraco">{VAZIO[tipo]}</p>}
          <button type="button" className="botao-quieto" onClick={() => janela.current?.close()}>Cancelar</button>
        </div>
      </dialog>
    </form>
  );
}

const Lista = ({ itens, aoEscolher }: { itens: Opcao[]; aoEscolher: (o: Opcao) => void }) => (
  <ul>
    {itens.map((o, i) => (
      <li key={i}>
        <button type="button" onClick={() => aoEscolher(o)}>
          {o.imagem && <img src={o.imagem} alt="" />}
          <span><strong>{o.titulo}</strong><span className="fraco">{o.detalhe}</span></span>
        </button>
      </li>
    ))}
  </ul>
);
