# Painel de Contas — Plano de Implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Contas do bot passam a viver numa tabela Supabase, editáveis por um painel Next.js com senha na Vercel; o bot lê/atualiza essa tabela.

**Architecture:** `valorant_bot/contas.py` é o repositório (PostgREST via `requests`); `main.rodar` recebe o repositório em vez do caminho do JSON e grava status por conta. `painel/` é um app Next.js (App Router) só com código de servidor tocando o Supabase (fetch ao PostgREST) e sessão por cookie assinado com HMAC.

**Tech Stack:** Python 3.10 + requests (bot); Next.js 15 + TypeScript + Vitest (painel), sem libs de UI nem supabase-js.

**Spec:** `docs/2026-11-25-painel-contas-design.md`

## Global Constraints

- Tabela `public.contas`: `id uuid pk default gen_random_uuid()`, `nome text not null`, `ssid text not null`, `ativo boolean not null default true`, `status text not null default 'novo'` (check in `novo|ok|expirado|erro`), `status_msg text`, `ultimo_envio timestamptz`, `criado_em timestamptz not null default now()`. RLS habilitado, **sem políticas**.
- Acesso só com a chave `service_role`: headers `apikey: <KEY>` e `Authorization: Bearer <KEY>`; base `{SUPABASE_URL}/rest/v1/contas`.
- Variáveis: bot `.env` = `WUZAPI_URL`, `WUZAPI_TOKEN`, `GRUPO_ID`, `SUPABASE_URL`, `SUPABASE_KEY`. Vercel = `SUPABASE_URL`, `SUPABASE_KEY`, `PAINEL_SENHA`, `PAINEL_SEGREDO`.
- O `ssid` nunca é logado, nunca vai ao navegador (o painel nem seleciona a coluna para listar), nunca é commitado.
- Bot continua Python 3.10, sem dependências novas.
- Textos de interface em português.

## Review Focus

1. Supabase fora do ar ao listar contas → bot loga, avisa o grupo ("⚠️ Não consegui ler as contas hoje.") e retorna 1.
2. Falha ao gravar status de uma conta → loga e segue; não impede o envio das outras.
3. Cookie de sessão adulterado ou expirado → tratado como não logado (redirect `/login`); comparação em tempo constante.
4. Server Action chamada sem sessão (POST direto) → recusada.
5. Trocar o cookie de uma conta → status volta a `novo` e `status_msg` limpa.

---

### Task 1: SQL + repositório de contas no bot

**Files:**
- Create: `painel/supabase.sql`, `valorant_bot/contas.py`
- Test: `tests/test_contas.py`

**Interfaces:**
- Produces:
  - `class RepoContas(url: str, key: str)`:
    - `listar_ativas() -> list[dict]` — GET `?select=id,nome,ssid&ativo=eq.true&order=criado_em.asc`.
    - `atualizar(id: str, campos: dict) -> None` — PATCH `?id=eq.{id}`, header `Prefer: return=minimal`.
    - `inserir(nome: str, ssid: str) -> None` — POST `{"nome", "ssid"}` (usado pela migração).
  - Erros HTTP → `requests.HTTPError` (raise_for_status); timeout 15s; `url` com ou sem barra final.
- `painel/supabase.sql`: create table conforme Global Constraints + `alter table ... enable row level security;`.

- [ ] **Step 1: Testes** (`responses`) — `test_listar_ativas_filtra_e_envia_chave` (confere query string e os dois headers); `test_atualizar_faz_patch_por_id` (confere `id=eq.X`, corpo JSON, `Prefer`); `test_inserir_posta_nome_e_ssid`; `test_erro_http_levanta`.
- [ ] **Step 2:** FAIL. **Step 3:** implementar. **Step 4:** `.venv/Scripts/python -m pytest -q` PASS.
- [ ] **Step 5:** Commit `feat: repositório de contas no Supabase`.

### Task 2: Bot lê do Supabase e grava status

**Files:**
- Modify: `valorant_bot/main.py`, `valorant_bot/__main__.py`, `.env.example`, `README.md`
- Create: `valorant_bot/migrar.py`
- Test: `tests/test_main.py` (reescrever os testes de contas.json para um `FakeRepo`)

**Interfaces:**
- Consumes: `RepoContas` (Task 1).
- Produces:
  - `rodar(repo, wpp: Wuzapi, grupo: str) -> int` (substitui `contas_path`). `repo` tem `listar_ativas()` e `atualizar(id, campos)`.
  - Por conta, depois do processamento, `repo.atualizar(id, campos)` com:
    - sucesso: `{"ssid": <atual>, "status": "ok", "status_msg": None, "ultimo_envio": <ISO UTC agora>}`
    - `CookieExpirado`: `{"status": "expirado", "status_msg": "Login expirou"}`
    - outro erro: `{"status": "erro", "status_msg": f"{type(e).__name__}: {e}"[:300]}` (+ `ssid` se já renovado)
  - Falha em `atualizar` → `log.error` e segue (Review Focus 2).
  - Falha em `listar_ativas` → texto `"⚠️ Não consegui ler as contas hoje."` no grupo, retorna 1 (Review Focus 1).
  - Remove `_salvar_contas` e a leitura do JSON.
  - `python -m valorant_bot.migrar` lê `contas.json` na raiz e chama `inserir` para cada conta; imprime quantas inseriu.
  - `__main__`: exige também `SUPABASE_URL` e `SUPABASE_KEY` (faltando → exit 2).

- [ ] **Step 1: Testes** — adaptar todos os testes existentes de `rodar` para `FakeRepo`; novos: `test_sucesso_grava_status_ok_e_ssid`, `test_expirado_grava_status_expirado`, `test_erro_grava_status_erro_com_msg`, `test_falha_ao_gravar_status_nao_para_outras`, `test_falha_ao_listar_avisa_e_retorna_1`, `test_migrar_insere_contas_do_json`.
- [ ] **Step 2:** FAIL. **Step 3:** implementar; atualizar `.env.example` e README (contas agora pelo painel). **Step 4:** PASS.
- [ ] **Step 5:** Commit `feat: bot usa contas do Supabase`.

### Task 3: Painel Next.js

**Files:**
- Create: `painel/` (Next.js 15, TypeScript, App Router): `package.json`, `next.config.ts`, `tsconfig.json`, `vitest.config.ts`, `.gitignore`, `.env.example`,
  `lib/sessao.ts`, `lib/contas.ts`, `app/layout.tsx`, `app/globals.css`, `app/login/page.tsx`, `app/page.tsx`, `app/actions.ts`
- Test: `lib/sessao.test.ts`, `lib/contas.test.ts`

**Interfaces:**
- `lib/sessao.ts`:
  - `criarToken(segredo: string, agora = Date.now()): string` — `"<expMs>.<hmacSha256Hex(exp)>"`, validade 30 dias.
  - `tokenValido(token: string | undefined, segredo: string, agora = Date.now()): boolean` — `timingSafeEqual`, rejeita expirado/malformado.
  - `senhaCorreta(tentativa: string, senha: string): boolean` — tempo constante (comparar hashes SHA-256).
  - `exigirSessao(): Promise<void>` — lê cookie `sessao`, `redirect("/login")` se inválido.
- `lib/contas.ts` (só servidor, `import "server-only"`):
  - `type Conta = { id, nome, ativo, status, status_msg, ultimo_envio }` (sem ssid).
  - `listarContas(): Promise<Conta[]>` — select sem `ssid`, ordem `criado_em.asc`.
  - `adicionarConta(nome, ssid)`, `trocarCookie(id, ssid)` (também `status: "novo", status_msg: null`), `alternarAtivo(id, ativo)`, `removerConta(id)`.
- `app/actions.ts` (`"use server"`): `entrar(formData)`, `sair()`, e uma action por operação; **toda action de conta chama `exigirSessao()` primeiro**; valida nome/ssid não vazios (trim); `revalidatePath("/")`.
- UI: `/login` com campo senha; `/` lista contas em cartões (nome, selo de status ✅ ok / ⚠️ expirado / ❌ erro + msg / 🕓 novo, último envio em horário de Brasília, botões Pausar/Ativar, Trocar cookie (form inline com campo password), Remover com `confirm`), form "Adicionar conta" (nome + cookie, campo `type=password`), link para o passo a passo do cookie, botão Sair. Estilo escuro (#0f1923 / vermelho #ff4655), responsivo.

- [ ] **Step 1: Testes (Vitest)** — sessão: token recém-criado válido; adulterado inválido; expirado inválido; segredo errado inválido; `senhaCorreta` true/false. contas (mock `fetch`): `listarContas` não pede `ssid` e manda os dois headers; `trocarCookie` faz PATCH com `ssid`, `status:"novo"`, `status_msg:null`; `removerConta` faz DELETE `id=eq.X`.
- [ ] **Step 2:** `npm test` FAIL. **Step 3:** implementar. **Step 4:** `npm test` PASS e `npm run build` sem erros.
- [ ] **Step 5:** Commit `feat: painel de contas (Next.js)`.

### Task 4: Publicação (com o Matheus)

- [ ] Matheus cria projeto Supabase, roda `painel/supabase.sql`, cria `supabase.env` local (gitignored) com `SUPABASE_URL`/`SUPABASE_KEY`.
- [ ] Controller anexa ao `.env` do servidor, atualiza o código no servidor, roda `python -m valorant_bot.migrar`, confere com uma execução real.
- [ ] Deploy do `painel/` na Vercel (root directory `painel`); Matheus configura as 4 variáveis; testar login e listagem.
- [ ] Apagar `contas.json` do servidor depois que o painel mostrar as 2 contas.
