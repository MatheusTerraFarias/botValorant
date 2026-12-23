import { adicionar, apagarConviteAction, gerarConvite, alternar, enviarAgora, remover, sair, trocar } from "../actions";
import { exigirSessao } from "@/lib/exigir-sessao";
import { listarContas, type Conta } from "@/lib/contas";
import {
  formatarCodigo,
  listarConvitesPendentes,
  normalizarCodigo,
  type Convite,
} from "@/lib/convites";
import { pedidoEmAndamento, ultimoPedido, type Pedido } from "@/lib/pedidos";
import BotaoRemover from "../components/botao-remover";

export const dynamic = "force-dynamic";

const URL_RIOT =
  "https://auth.riotgames.com/authorize?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in&client_id=play-valorant-web-prod&response_type=token%20id_token&nonce=1&scope=account%20openid";

const SELOS: Record<Conta["status"], string> = {
  ok: "✅ ok",
  expirado: "⚠️ expirado",
  erro: "❌ erro",
  novo: "🕓 novo",
};

function formatarEnvio(v: string | null): string {
  if (!v) return "nunca";
  return new Date(v).toLocaleString("pt-BR", {
    timeZone: "America/Sao_Paulo",
    dateStyle: "short",
    timeStyle: "short",
  });
}

function formatarVence(v: string): string {
  return new Date(v).toLocaleDateString("pt-BR", {
    timeZone: "America/Sao_Paulo",
    day: "2-digit",
    month: "2-digit",
  });
}

function estadoPedido(p: Pedido | null, andamento: boolean): string | null {
  if (!p) return null;
  if (p.status === "pendente" || p.status === "rodando") {
    if (!andamento) return "⚠️ O servidor não respondeu a tempo. Tente de novo.";
    return p.status === "pendente"
      ? "⏳ Na fila — chega em até 1 minuto."
      : "🔄 Enviando…";
  }
  if (p.status === "feito") {
    return `✅ Enviado às ${formatarEnvio(p.terminado_em ?? p.criado_em)}.`;
  }
  return `❌ Deu erro: ${p.msg || "sem detalhes"}`;
}

export default async function Home({
  searchParams,
}: {
  searchParams: Promise<{ convite?: string | string[] }>;
}) {
  await exigirSessao();
  const { convite: conviteParam } = await searchParams;
  const novoCodigo = normalizarCodigo(
    typeof conviteParam === "string" ? conviteParam : "",
  );
  let contas: Conta[] = [];
  let falhou = false;
  try {
    contas = await listarContas();
  } catch {
    falhou = true;
  }

  let pedido: Pedido | null = null;
  try {
    pedido = await ultimoPedido();
  } catch {
    pedido = null;
  }
  let convites: Convite[] = [];
  let conviteFalhou = false;
  try {
    convites = await listarConvitesPendentes();
  } catch {
    conviteFalhou = true;
  }

  const andamento = pedidoEmAndamento(pedido);
  const estado = estadoPedido(pedido, andamento);

  return (
    <main className="pagina">
      <header className="topo">
        <h1>Contas</h1>
        <form action={sair}>
          <button type="submit" className="btn">Sair</button>
        </form>
      </header>

      <form action={enviarAgora} className="cartao enviar">
        <button type="submit" className="btn primario" disabled={andamento}>
          Enviar loja agora
        </button>
        {estado && (
          <p className="meta">
            {estado}
            {andamento && (
              <>
                {" "}
                <a href="/">Atualizar</a>
              </>
            )}
          </p>
        )}
      </form>

      <details className="cartao ajuda">
        <summary>Como pegar o cookie (ssid)</summary>
        <ol>
          <li>Entre na sua conta Riot pelo navegador, marcando &quot;Manter conectado&quot;.</li>
          <li>
            Abra{" "}
            <a href={URL_RIOT} target="_blank" rel="noreferrer">auth.riotgames.com</a>.
          </li>
          <li>Aperte F12 e vá em Application → Cookies → auth.riotgames.com.</li>
          <li>Copie o valor do cookie <code>ssid</code> e cole aqui.</li>
        </ol>
      </details>

      {falhou ? (
        <div className="cartao erro-box">Não consegui falar com o banco.</div>
      ) : contas.length === 0 ? (
        <p className="vazio">Nenhuma conta ainda.</p>
      ) : (
        contas.map((c) => (
          <section key={c.id} className="cartao conta">
            <div className="linha">
              <strong>{c.nome}</strong>
              <span className={`selo ${c.status}`}>{SELOS[c.status] ?? c.status}</span>
              {!c.ativo && <span className="selo pausada">{c.esperando ? "🕓 pediu para entrar" : "⏸ fora da Galera"}</span>}
            </div>
            {c.status_msg && <p className="msg">{c.status_msg}</p>}
            <p className="meta">Último envio: {formatarEnvio(c.ultimo_envio)}</p>
            <div className="acoes">
              <form action={alternar}>
                <input type="hidden" name="id" value={c.id} />
                <input type="hidden" name="ativo" value={String(!c.ativo)} />
                <button type="submit" className="btn">{c.ativo ? "Pausar" : "Ativar"}</button>
              </form>
              <form action={remover}>
                <input type="hidden" name="id" value={c.id} />
                <BotaoRemover nome={c.nome} />
              </form>
            </div>
            <form action={trocar} className="inline">
              <input type="hidden" name="id" value={c.id} />
              <input name="ssid" type="password" placeholder="Novo cookie (ssid)" autoComplete="off" required />
              <button type="submit" className="btn">Trocar cookie</button>
            </form>
          </section>
        ))
      )}

      <form action={adicionar} className="cartao adicionar">
        <h2>Adicionar conta</h2>
        <input name="nome" type="text" placeholder="Nome" autoComplete="off" required />
        <input name="ssid" type="password" placeholder="Cookie (ssid)" autoComplete="off" required />
        <button type="submit" className="btn primario">Adicionar</button>
      </form>

      <section className="cartao convites">
        <h2>Convites</h2>
        {novoCodigo && (
          <div className="codigo-novo">
            <p className="meta">Código:</p>
            <strong className="codigo">{formatarCodigo(novoCodigo)}</strong>
            <p className="meta">Vale 7 dias, uma vez. Mande o código e o app para a pessoa.</p>
          </div>
        )}
        <form action={gerarConvite} className="convite-form">
          <label className="opcao">
            <input type="radio" name="tipo" value="nova" defaultChecked />
            Conta nova
          </label>
          <input name="nome" type="text" placeholder="Nome da conta nova" autoComplete="off" />
          <label className="opcao">
            <input type="radio" name="tipo" value="existente" />
            Conta existente
          </label>
          <select name="conta_id" defaultValue="">
            <option value="" disabled>Escolha a conta</option>
            {contas.map((c) => (
              <option key={c.id} value={c.id}>{c.nome}</option>
            ))}
          </select>
          <button type="submit" className="btn primario">Gerar convite</button>
        </form>
        {conviteFalhou ? (
          <div className="cartao erro-box">Não consegui falar com o banco.</div>
        ) : convites.length === 0 ? (
          <p className="vazio">Nenhum convite pendente.</p>
        ) : (
          convites.map((cv) => (
            <div key={cv.codigo} className="linha convite-item">
              <strong>{cv.nome}</strong>
              <code>{formatarCodigo(cv.codigo)}</code>
              <span className="meta">vence {formatarVence(cv.expira_em)}</span>
              <form action={apagarConviteAction}>
                <input type="hidden" name="codigo" value={cv.codigo} />
                <BotaoRemover
                  nome={cv.nome}
                  rotulo="Apagar"
                  pergunta={`Apagar o convite de "${cv.nome}"?`}
                />
              </form>
            </div>
          ))
        )}
      </section>
    </main>
  );
}
