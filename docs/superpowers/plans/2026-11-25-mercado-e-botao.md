# Mercado Noturno + Botão Enviar Agora — Plano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enviar o mercado noturno (quando ativo) e permitir disparar o envio pelo painel.

**Architecture:** `skins.parse_mercado` lê `BonusStore`; `grade.montar_grade` ganha colunas e preço antigo/desconto; `main` manda a 2ª imagem. Pedidos: tabela `pedidos_envio`, `valorant_bot/pedidos.py` (cron/minuto) e botão no painel (`painel/lib/pedidos.ts`).

**Tech Stack:** Python 3.10 + requests + Pillow; Next.js 15 (painel existente).

**Spec:** `docs/2026-11-25-mercado-e-botao-design.md`

## Global Constraints

- Python 3.10, sem dependências novas; textos em português; nunca logar ssid/chaves.
- Moeda VP `85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741`. Horário de Brasília = UTC-3.
- Tabela `public.pedidos_envio`: `id bigint generated always as identity primary key`, `criado_em timestamptz not null default now()`, `status text not null default 'pendente' check (status in ('pendente','rodando','feito','erro'))`, `iniciado_em timestamptz`, `terminado_em timestamptz`, `msg text`. RLS on, sem políticas, `grant select, insert, update, delete ... to service_role`.
- PostgREST com headers `apikey` + `Authorization: Bearer` (service_role), como `RepoContas`.

## Review Focus

1. Storefront sem `BonusStore` (ou lista vazia) → nenhuma 2ª mensagem, conta `ok`.
2. Erro ao interpretar/montar o mercado → loja diária já enviada continua valendo; conta não vira `erro` por isso (manda texto se possível; senão loga e pula).
3. Dois processos pegando o mesmo pedido → o PATCH só marca `rodando` se ainda `pendente` (filtro `status=eq.pendente`, `Prefer: return=representation`); se voltar vazio, não roda.
4. Pedido preso em `pendente`/`rodando` há mais de 10 min → painel volta a permitir novo pedido.
5. Action do botão sem sessão → recusada.

---

### Task 1: Mercado noturno no bot

**Files:** Modify `valorant_bot/skins.py`, `valorant_bot/grade.py`, `valorant_bot/main.py`; Test `tests/test_skins.py`, `tests/test_grade.py`, `tests/test_main.py`

**Interfaces:**
- `@dataclass OfertaNoturna(skin_id: str, preco: int, preco_original: int, desconto: int)`
- `parse_mercado(storefront: dict) -> tuple[list[OfertaNoturna], int] | None` — `None` se `BonusStore` ausente/vazio; int = segundos restantes.
- `ItemGrade` ganha `preco_antigo: str | None = None` e `desconto: str | None = None` (com default, sem quebrar chamadas atuais).
- `montar_grade(titulo, itens, colunas: int = 2) -> bytes` — largura total 1200; tile = 1200/colunas; com 3 colunas fontes menores; `preco_antigo` cinza com risco; `desconto` em selo vermelho no canto do quadrado.
- `main`: depois da loja diária, `_enviar_mercado(conta, storefront, cat, wpp, grupo)`; título `Mercado noturno · {nome} · até {dd/mm}`, legenda conforme spec; `formatar_legenda_mercado(skin, oferta) -> "Nome — 1.775 → 1.154 VP (-35%)"`.

- [ ] Testes: `test_parse_mercado_le_seis_ofertas`, `test_parse_mercado_sem_bonus_store_none`; grade: `test_grade_tres_colunas_tamanho` (altura = título + 2×tile para 6 itens) e item com preco_antigo/desconto não quebra; main: `test_mercado_ativo_envia_segunda_imagem` (legenda exata), `test_sem_mercado_envia_uma_imagem`, `test_erro_no_mercado_nao_marca_conta_erro`.
- [ ] FAIL → implementar → PASS (suíte toda). Commit `feat: mercado noturno`.

### Task 2: Pedidos no bot + SQL

**Files:** Modify `painel/supabase.sql`; Create `valorant_bot/pedidos.py`; Test `tests/test_pedidos.py`

**Interfaces:**
- `class RepoPedidos(url, key)`: `proximo_pendente() -> dict | None` (GET `pedidos_envio?status=eq.pendente&order=criado_em.asc&limit=1`); `reivindicar(id) -> bool` (PATCH `?id=eq.X&status=eq.pendente` body `{status:'rodando', iniciado_em}` com `Prefer: return=representation`; True se voltou 1 linha); `concluir(id, ok: bool, msg: str | None)` (PATCH status `feito`/`erro`, `terminado_em`, `msg`).
- `processar(repo_pedidos, executar: Callable[[], int]) -> bool` — sem pendente → False sem log; reivindica; chama `executar()`; rc 0 → `feito`, senão `erro` com msg `"Alguma conta falhou — veja o painel."`; exceção → `erro` com `"{Tipo}: {msg}"[:300]` e relança? Não: loga e conclui erro.
- `main()` carrega `.env`, monta Wuzapi/RepoContas/RepoPedidos e chama `processar(rp, lambda: rodar(repo, wpp, grupo))`.
- SQL: anexar `create table if not exists public.pedidos_envio ...` + RLS + grant (Global Constraints).

- [ ] Testes (`responses` para RepoPedidos; fake para processar): sem pendente; reivindicação perdida (resposta `[]`) não executa; rc 0 → feito; rc 1 → erro com msg; exceção → erro.
- [ ] FAIL → implementar → PASS. Commit `feat: pedidos de envio pelo painel (bot)`.

### Task 3: Botão no painel

**Files:** Create `painel/lib/pedidos.ts`, `painel/lib/pedidos.test.ts`; Modify `painel/app/actions.ts`, `painel/app/page.tsx`, `painel/app/globals.css`

**Interfaces:**
- `type Pedido = { id: number; criado_em: string; status: 'pendente'|'rodando'|'feito'|'erro'; terminado_em: string | null; msg: string | null }`
- `ultimoPedido(): Promise<Pedido | null>`; `criarPedido(): Promise<void>`; `pedidoEmAndamento(p: Pedido | null, agora = Date.now()): boolean` (pendente/rodando e criado há < 10 min).
- Action `enviarAgora()` — `exigirSessao()` primeiro; se `pedidoEmAndamento(await ultimoPedido())` não cria; `revalidatePath("/")`.
- UI: cartão no topo "Enviar loja agora" (botão primário, `disabled` se em andamento) + linha de estado conforme spec, horário de Brasília. Falha ao ler pedidos não derruba a página.

- [ ] Testes Vitest: `pedidoEmAndamento` (pendente recente true, pendente velho false, feito false, null false); `criarPedido` faz POST em `/rest/v1/pedidos_envio`; `ultimoPedido` ordena `criado_em.desc&limit=1`.
- [ ] FAIL → implementar → `npm test` e `npm run build` PASS. Commit `feat: botão enviar loja agora`.

### Task 4: Publicar (controller + Matheus)

- [ ] Matheus roda o SQL novo no Supabase.
- [ ] Servidor: atualizar código; cron: `* * * * * cd /home/ubuntu/botValorant && flock -n /tmp/botvalorant.lock .venv/bin/python -m valorant_bot.pedidos >> pedidos.log 2>&1` e trocar o diário por `flock -w 120 /tmp/botvalorant.lock ...`.
- [ ] Deploy do painel na Vercel; clicar no botão e conferir o envio.
