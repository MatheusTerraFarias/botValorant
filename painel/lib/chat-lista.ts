export type Tom = "" | "bom" | "ruim";
/** Cartão já com nomes e imagens; o navegador só desenha. `partida` e `skin` dizem o que abrir ao clicar. */
export type CartaoPronto = {
  titulo: string; tom: Tom; detalhe: string; imagem: string | null; fundo?: string | null; larga?: boolean;
  numeros: [rotulo: string, valor: string, tom: Tom][]; partida?: string; skin?: string;
};
/** A mensagem respondida. `tipo` null: apagada. */
export type Resposta = { id: number; nome: string | null; voce: boolean; tipo: string | null; texto: string | null };
export type Mensagem = { id: number; conta: string; nome: string; voce: boolean; tipo: string; texto: string | null; cartao: CartaoPronto | null; em: string; resposta?: Resposta | null };
export type Pagina = { mensagens: Mensagem[]; apagadas: number[]; modera: boolean; silenciada: boolean };
export type Opcao = { titulo: string; detalhe: string; imagem: string | null; campos: Record<string, string | number> };

export const juntar = (atual: Mensagem[], { mensagens, apagadas }: Pagina): Mensagem[] =>
  [...new Map([...atual, ...mensagens].map((m) => [m.id, m])).values()].filter((m) => !apagadas.includes(m.id)).sort((a, b) => a.id - b.id)
    .map((m) => (m.resposta?.tipo && apagadas.includes(m.resposta.id) ? { ...m, resposta: { id: m.resposta.id, nome: null, voce: false, tipo: null, texto: null } } : m));

const TRECHOS: Record<string, string> = { partida: "Partida", numeros: "Números da semana", maestria: "Maestria", loja: "Skin da loja" };
/** O que aparece da mensagem respondida. */
export const trecho = ({ tipo, texto }: Pick<Resposta, "tipo" | "texto">) => (tipo === null ? "Mensagem apagada" : tipo === "texto" ? texto ?? "" : TRECHOS[tipo] ?? "Mensagem");

const formato = (o: Intl.DateTimeFormatOptions) => new Intl.DateTimeFormat("pt-BR", { timeZone: "America/Sao_Paulo", ...o });
const DIA = formato({ day: "2-digit", month: "2-digit" }), HORA = formato({ hour: "2-digit", minute: "2-digit" });
const diaDe = (em: string | number) => DIA.format(new Date(em));
export const horaDe = (em: string) => HORA.format(new Date(em));
export const rotuloDoDia = (em: string, agora = Date.now()) => {
  const d = diaDe(em);
  return d === diaDe(agora) ? "Hoje" : d === diaDe(agora - 864e5) ? "Ontem" : d;
};
export const outroDia = (antes: Mensagem | undefined, m: Mensagem) => !antes || diaDe(antes.em) !== diaDe(m.em);

/** Mostra o nome e a foto: outra pessoa, outro dia ou mais de 5 minutos desde a anterior. */
export const abreBloco = (antes: Mensagem | undefined, m: Mensagem) =>
  !antes || antes.tipo === "sistema" || antes.conta !== m.conta || Date.parse(m.em) - Date.parse(antes.em) > 3e5 || outroDia(antes, m);

/** Quanto a mensagem precisa andar para responder, em px. */
export const LIMITE_PUXADA = 56;
/** Quanto ela anda com o dedo a [dx] px de onde tocou. */
export const puxada = (dx: number) => Math.min(Math.max(0, dx - 10), LIMITE_PUXADA + 16);
