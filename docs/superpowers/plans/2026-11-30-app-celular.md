# App de celular (Android) — Plano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Convites no painel + app Android que conecta a conta Riot ao bot por login na página real da Riot e mostra a loja da pessoa.

**Architecture:** O painel Next.js (Vercel) ganha a tabela `convites`, uma seção de convites e três rotas públicas `/api/app/*` autenticadas por código de convite ou por uma "chave do app" (só o hash no banco). O app Kotlin (Compose) guarda `ssid` + chave criptografados, fala com a Riot direto do celular (mesma sequência de `valorant_bot/riot.py`) e só fala com o painel para conectar, atualizar e ver o estado.

**Tech Stack:** Next.js 15.5.29 / React 19.3.1 / Vitest (painel); Kotlin 2.x, AGP 8.x, Gradle 8.14.3 (já no cache `~/.gradle`), Jetpack Compose, OkHttp, kotlinx.serialization, Coil, androidx.security-crypto, JUnit4 (app). compileSdk/targetSdk 36, minSdk 26.

**Spec:** `docs/superpowers/specs/2026-11-30-app-celular-design.md`

## Global Constraints
- Nunca logar `ssid`, chave do app, código de convite completo, `SUPABASE_KEY` (painel, app e bot).
- O app não contém segredo do servidor; a única config embutida é `PAINEL_URL = "https://painel-valorant.vercel.app"`.
- Código de convite: 8 caracteres do alfabeto `ABCDEFGHJKMNPQRSTUVWXYZ23456789`, exibido como `XXXX-XXXX`; entrada aceita com/sem hífen, minúsculas, espaços. Vale 1 vez, expira em 7 dias.
- Chave do app: 32 bytes aleatórios (crypto), base64url; banco guarda `sha256` hex em `contas.chave_app_hash`.
- Erros das rotas `/api/app/*` genéricos: 400 `{erro:"dados inválidos"}`, 403 `{erro:"convite inválido"}`, 404 `{erro:"conta não encontrada"}`; nunca distinguir convite vencido/usado/inexistente.
- Textos em pt-BR. Shard Riot `na`. Sem logo da Riot no app.
- Painel: padrões existentes (`lib/supabase.ts` `chamar`, `exigirSessao()` em toda action, `normalizarSsid`).

## Review Focus
1. Mesmo código usado duas vezes em paralelo → só uma conta criada/assumida; o segundo recebe 403. (Teste em Task 2: PATCH condicional que retorna `[]` → 403 sem inserir.)
2. Convite de conta existente cuja conta foi apagada → 403, nada criado. (Task 2.)
3. Código digitado como `k7p2 qx9m` → aceito. (Task 1, `normalizarCodigo`.)
4. Riot devolve loja sem `BonusStore`/`AccessoryStore` ou com mercado vazio → app mostra só a loja diária, sem crash. (Task 4, fixtures.)
5. App aberto sem internet / painel fora → loja ainda carrega da Riot; aviso de estado simplesmente não aparece. (Task 6: `/estado` falhando não bloqueia a tela.)

---

### Task 1: Convites e chave do app no painel (lib + SQL)

**Files:**
- Modify: `painel/supabase.sql` (append)
- Create: `painel/lib/convites.ts`, `painel/lib/convites.test.ts`, `painel/lib/chave-app.ts`, `painel/lib/chave-app.test.ts`
- Modify: `painel/lib/contas.ts` (+ funções), `painel/lib/contas.test.ts`

**Interfaces — Produces:**
- `gerarCodigo(): string` (8 chars do alfabeto), `formatarCodigo(c: string): string` (`XXXX-XXXX`), `normalizarCodigo(entrada: string): string | null` (maiúsculas, remove espaço/hífen; null se não tiver 8 chars do alfabeto).
- `type Convite = { codigo: string; nome: string; expira_em: string; conta_id: string | null }`
- `criarConvite(nome: string, contaId: string | null): Promise<string>` (POST em `convites`, `expira_em` = agora+7d; devolve código)
- `listarConvitesPendentes(): Promise<Convite[]>` (`usado_em=is.null&expira_em=gt.<agora ISO>&order=criado_em.desc`)
- `apagarConvite(codigo: string): Promise<void>`
- `usarConvite(codigo: string): Promise<Convite | null>` — PATCH `?codigo=eq.X&usado_em=is.null&expira_em=gt.<agora>` com `{usado_em: agora}` e `Prefer: return=representation`; devolve a linha ou null se veio `[]`.
- `ligarConviteConta(codigo: string, contaId: string): Promise<void>`
- `gerarChaveApp(): { chave: string; hash: string }`, `hashChave(chave: string): string` (sha256 hex, `node:crypto`)
- Em `contas.ts`: `inserirContaApp(nome, ssid, hash): Promise<string>` (devolve id; `return=representation`), `assumirConta(id, ssid, hash): Promise<boolean>` (PATCH `{ssid, status:'novo', status_msg:null, chave_app_hash}`; false se `[]`), `contaPorChave(hash): Promise<{id:string; nome:string; status:Conta["status"]; ativo:boolean} | null>`, `atualizarSsidPorChave(hash, ssid): Promise<string | null>` (devolve nome ou null).
- `chamar` em `lib/supabase.ts` ganha opção `representation?: boolean` → header `Prefer: return=representation`.

- [ ] **Step 1: SQL** — append em `painel/supabase.sql`:
```sql
create table if not exists public.convites (
  codigo text primary key,
  nome text not null,
  criado_em timestamptz not null default now(),
  expira_em timestamptz not null,
  usado_em timestamptz,
  conta_id uuid references public.contas(id) on delete cascade
);
alter table public.convites enable row level security;
grant select, insert, update, delete on public.convites to service_role;
alter table public.contas add column if not exists chave_app_hash text unique;
notify pgrst, 'reload schema';
```
- [ ] **Step 2: Testes falhando** (estilo de `lib/pedidos.test.ts`, `fetch` mockado):
  - `gerarCodigo` 200 vezes: sempre `/^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{8}$/`.
  - `normalizarCodigo("k7p2 qx9m") === "K7P2QX9M"`, `normalizarCodigo("K7P2-QX9M") === "K7P2QX9M"`, `normalizarCodigo("K7P2QX9")` e `("K7P2QX90")` (tem `0`) → `null`. `formatarCodigo("K7P2QX9M") === "K7P2-QX9M"`.
  - `usarConvite`: URL contém `codigo=eq.K7P2QX9M`, `usado_em=is.null`, `expira_em=gt.`; método PATCH; header `Prefer` = `return=representation`; resposta `[]` → `null`; resposta `[linha]` → linha.
  - `criarConvite("Ana", null)`: POST em `convites` com `nome`, `codigo` válido, `expira_em` ≈ agora+7d (±1min), `conta_id: null`.
  - `hashChave("abc")` = `"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"`; `gerarChaveApp()` → `hash === hashChave(chave)` e `Buffer.from(chave,"base64url").length === 32`.
  - `contaPorChave`: filtra `chave_app_hash=eq.<hash>`; `[]` → null. `assumirConta` `[]` → false. `atualizarSsidPorChave` envia `{ssid, status:"novo", status_msg:null}` e não envia `ativo`.
- [ ] **Step 3:** `cd painel && npx vitest run` → FAIL.
- [ ] **Step 4:** Implementar.
- [ ] **Step 5:** `npx vitest run` → PASS (todos, incl. os 23 antigos). `npx tsc --noEmit` sem erro.
- [ ] **Step 6:** Commit `feat(painel): convites e chave do app`.

### Task 2: Rotas `/api/app/*`

**Files:**
- Create: `painel/lib/app-api.ts` (lógica pura testável), `painel/lib/app-api.test.ts`, `painel/app/api/app/conectar/route.ts`, `painel/app/api/app/atualizar/route.ts`, `painel/app/api/app/estado/route.ts`

**Interfaces:**
- Consumes: Task 1.
- Produces (cada uma devolve `{ status: number; corpo: object }`; a `route.ts` só faz `req.json()` (JSON inválido → 400) e `NextResponse.json(corpo, {status})`, `export const dynamic = "force-dynamic"`):
  - `conectar(entrada: unknown)` → 200 `{nome, chave}`
  - `atualizar(entrada: unknown)` → 200 `{nome}`
  - `estado(entrada: unknown)` → 200 `{nome, status, ativo}`

Regras: `codigo` via `normalizarCodigo`, `ssid` via `normalizarSsid`, `chave` string 20–100 chars; falhou → 400. `conectar`: `usarConvite` null → 403; convite com `conta_id` → `assumirConta` (false → 403); senão `inserirContaApp` + `ligarConviteConta`. Erro inesperado (Supabase) → 500 `{erro:"tente de novo"}` com `console.error` só do tipo do erro.

- [ ] **Step 1: Testes falhando** (mockar o módulo de convites/contas com `vi.mock`):
  - `conectar({codigo:"k7p2-qx9m", ssid:"x".repeat(40)})` com convite novo → chama `inserirContaApp("Ana", ssid, hash)` e `ligarConviteConta`; 200 com `nome:"Ana"` e `chave` tal que `hashChave(chave)===hash` passado.
  - Convite com `conta_id:"c1"` → `assumirConta("c1", ...)` e **não** chama `inserirContaApp`; 200.
  - `usarConvite` → null ⇒ 403 `{erro:"convite inválido"}`, nada inserido.
  - `assumirConta` → false ⇒ 403.
  - `codigo` inválido / `ssid` vazio / entrada `null` ⇒ 400.
  - `atualizar` chave desconhecida ⇒ 404 `{erro:"conta não encontrada"}`; conhecida ⇒ 200 `{nome}`.
  - `estado` ⇒ 200 `{nome, status:"expirado", ativo:false}` repassando a conta; desconhecida ⇒ 404.
  - Supabase lança ⇒ 500, e `console.error` chamado sem o ssid no texto.
- [ ] **Step 2:** `npx vitest run lib/app-api.test.ts` → FAIL.
- [ ] **Step 3:** Implementar `lib/app-api.ts` e as 3 `route.ts`.
- [ ] **Step 4:** `npx vitest run` → PASS; `npx tsc --noEmit` ok; `npx next build` ok.
- [ ] **Step 5:** Commit `feat(painel): rotas do app`.

### Task 3: Seção "Convites" no painel

**Files:** Modify `painel/app/page.tsx`, `painel/app/actions.ts`, `painel/app/globals.css`

**Interfaces:** Consumes Task 1. Actions (todas começam com `await exigirSessao()`): `gerarConvite(fd)` — campos `tipo` (`"nova"|"existente"`), `nome`, `conta_id`; para `existente` o nome vem da conta escolhida (buscar em `listarContas()`); redireciona para `/?convite=<CODIGO>` para mostrar o código recém-criado; `apagarConviteAction(fd)` — campo `codigo`.

- [ ] **Step 1:** Página: bloco "Convites" abaixo das contas, com form (radio Conta nova + input nome | Conta existente + select das contas), botão "Gerar convite"; se `?convite=` presente e válido (`normalizarCodigo`), caixa destacada "Código: K7P2-QX9M — vale 7 dias, uma vez" e texto "Mande o código e o app para a pessoa". Lista de pendentes: nome, código formatado, "vence dd/mm", botão Apagar (reusar `BotaoRemover` ou equivalente com confirmação). Falha ao listar → mensagem como a das contas.
- [ ] **Step 2:** `npx tsc --noEmit`, `npx vitest run`, `npx next build` → ok.
- [ ] **Step 3:** Commit `feat(painel): tela de convites`.

### Task 4: Projeto Android + cliente Riot + parse da loja

**Files:** Create `app-android/` (settings.gradle.kts, build.gradle.kts, gradle wrapper 8.14.3, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml` com INTERNET), pacote `br.lojavava`:
- `riot/RiotCliente.kt`, `loja/Loja.kt` (modelos + parse), `loja/Catalogo.kt`
- Test: `app/src/test/java/br/lojavava/loja/LojaTest.kt`, `riot/RiotClienteTest.kt` (MockWebServer), fixtures em `app/src/test/resources/`

**Interfaces — Produces:**
- `class CookieExpirado : Exception()`
- `class RiotCliente(http: OkHttpClient, base: RiotUrls = RiotUrls())` com `suspend fun buscarLoja(ssid: String): Pair<JsonObject, String>` — mesma sequência e cabeçalhos de `valorant_bot/riot.py` (User-Agent, `X-Riot-ClientPlatform`, `X-Riot-ClientVersion`, `X-Riot-Entitlements-JWT`), `followRedirects(false)` no authorize, sem `Location`/`access_token` → `CookieExpirado`, devolve `ssid` renovado do `Set-Cookie` ou o mesmo. `RiotUrls` tem as URLs (para teste apontar ao MockWebServer).
- Modelos/parse (`Loja.kt`), espelhando `valorant_bot/skins.py` (mesmos ids VP/KC e TIPOS):
  - `data class Oferta(val id: String, val preco: Int)`; `data class OfertaNoturna(val id: String, val preco: Int, val precoOriginal: Int, val desconto: Int)`; `data class OfertaAcessorio(val id: String, val tipo: String, val preco: Int)`
  - `data class Loja(val diaria: List<Oferta>, val diariaSegundos: Long, val mercado: List<OfertaNoturna>?, val mercadoSegundos: Long, val acessorios: List<OfertaAcessorio>?, val acessoriosSegundos: Long)`
  - `fun parseLoja(json: JsonObject): Loja` — `diariaSegundos` de `SkinsPanelLayout.SingleItemOffersRemainingDurationInSeconds`; mercado/acessórios null quando ausentes ou vazios; ids em minúsculas; desconto `round`.
- `Catalogo`: `data class Item(val nome: String, val imagem: String?, val imagemVertical: String? = null)`; `class Catalogo(http, cacheDir)` com `suspend fun skins(): Map<String, Item>` e `suspend fun acessorios(): Map<String, Item>` (mesmos endpoints/campos de `skins.py`, pt-BR), cache em arquivo por 24h.

- [ ] **Step 1:** Scaffold Gradle; `./gradlew.bat :app:assembleDebug` (com `JAVA_HOME` = JBR do Android Studio, `local.properties` com `sdk.dir`, **não** commitado) → BUILD SUCCESSFUL.
- [ ] **Step 2: Testes falhando:**
  - Fixture `storefront_completo.json` (4 skins, BonusStore com 2 ofertas `DiscountPercent: 35.4`, AccessoryStore com 4) → `parseLoja`: 4 diárias com preço VP, mercado 2 com `desconto == 35`, acessórios 4 com `tipo` em minúsculas e preço KC.
  - Fixture `storefront_minimo.json` (só SkinsPanelLayout) → `mercado == null && acessorios == null`. `BonusStore` com lista vazia → `mercado == null`.
  - `RiotCliente` com MockWebServer: authorize 303 com `Location: ...#access_token=TOK&...` e `Set-Cookie: ssid=NOVO` → requisição de loja leva `Authorization: Bearer TOK`; retorno `.second == "NOVO"`. Authorize 303 sem `access_token` → `CookieExpirado`.
- [ ] **Step 3:** `./gradlew.bat :app:testDebugUnitTest` → FAIL; implementar; → PASS.
- [ ] **Step 4:** Adicionar ao `.gitignore`: `app-android/local.properties`, `app-android/.gradle/`, `app-android/build/`, `app-android/app/build/`, `*.jks`, `app-android/keystore.properties`.
- [ ] **Step 5:** Commit `feat(app): projeto Android e leitura da loja`.

### Task 5: Painel no app, armazenamento seguro, telas Convite e Login

**Files:** Create `painel/PainelCliente.kt`, `dados/Guardado.kt`, `ui/ConviteTela.kt`, `ui/LoginTela.kt`, `MainActivity.kt`, `ui/Tema.kt`; Test `painel/PainelClienteTest.kt`

**Interfaces:**
- Consumes: `RiotCliente.buscarLoja`, `CookieExpirado` (Task 4); rotas da Task 2.
- Produces:
  - `class PainelCliente(http, base: String = BuildConfig.PAINEL_URL)`: `suspend fun conectar(codigo, ssid): Conectado` (`data class Conectado(val nome: String, val chave: String)`), `suspend fun atualizar(chave, ssid): String` (nome), `suspend fun estado(chave): Estado?` (`data class Estado(val nome: String, val status: String, val ativo: Boolean)`; null em falha de rede). Erros: `class ConviteInvalido`, `class ContaNaoEncontrada` (403/404).
  - `class Guardado(context)` sobre `EncryptedSharedPreferences`: `ssid`, `chave`, `nome` (String?), `fun limpar()`.
- Fluxo `LoginTela(aoObterSsid: (String) -> Unit)`: limpa cookies (`CookieManager.removeAllCookies`), abre a URL de autorização (a mesma de `riot.py`); em `shouldOverrideUrlLoading`/`onPageStarted` com host `playvalorant.com` → lê `CookieManager.getCookie("https://auth.riotgames.com")`, extrai `ssid`, chama `aoObterSsid`. Aviso fixo no topo: "Entre com e-mail e senha da Riot (login pelo Google/Apple não funciona aqui)". JavaScript habilitado; nenhum script injetado.
- `MainActivity`: sem `chave` guardada → ConviteTela → LoginTela → `buscarLoja(ssid)` (teste) → `conectar(codigo, ssidRenovado)` → salva → Loja (Task 6). `ConviteInvalido` → volta à ConviteTela com "Código inválido ou vencido. Peça outro ao Matheus." Reconexão (vinda da Task 6) usa `atualizar`; `ContaNaoEncontrada` → `limpar()` e ConviteTela.

- [ ] **Step 1: Testes falhando** (`PainelClienteTest`, MockWebServer): `conectar` faz POST `/api/app/conectar` com JSON `{codigo, ssid}` e devolve `Conectado`; 403 → `ConviteInvalido`; `atualizar` 404 → `ContaNaoEncontrada`; `estado` com servidor fora (porta fechada) → `null`.
- [ ] **Step 2:** FAIL → implementar → `:app:testDebugUnitTest` PASS; `:app:assembleDebug` ok.
- [ ] **Step 3:** Commit `feat(app): convite e login da Riot`.

### Task 6: Tela da loja, aviso de estado, build assinado, deploy

**Files:** Create `ui/LojaTela.kt`, `ui/LojaViewModel.kt`; Modify `app/build.gradle.kts` (signingConfig lendo `app-android/keystore.properties`), `README.md` (seção "App de celular": como gerar convite, como gerar APK, onde fica a chave de assinatura e que precisa de backup); Test `ui/LojaViewModelTest.kt`

**Interfaces:** Consumes Tasks 4–5. `LojaViewModel(riot, catalogo, painel, guardado)` com `StateFlow<EstadoLoja>`: `Carregando | Pronta(loja: Loja, skins: Map<String,Item>, acessorios: Map<String,Item>, botPerdeuLogin: Boolean) | LoginExpirou | Erro(msg)`. `fun recarregar()`. Ao carregar: `buscarLoja(guardado.ssid)` (salva ssid renovado só local); em paralelo `painel.estado(chave)` — `null` não afeta nada; `status=="expirado"` → `botPerdeuLogin=true`; 404 → `limpar()` e volta ao convite.

- [ ] **Step 1: Testes falhando** (fakes de riot/painel): estado `"expirado"` → `Pronta(botPerdeuLogin=true)`; `estado` null → `Pronta(botPerdeuLogin=false)`; `buscarLoja` lança `CookieExpirado` → `LoginExpirou`; ssid renovado é salvo em `guardado` e **não** enviado ao painel.
- [ ] **Step 2:** FAIL → implementar ViewModel → PASS.
- [ ] **Step 3:** `LojaTela`: título "Loja de {nome}"; faixa vermelha clicável "O bot perdeu seu login — toque para entrar de novo" quando `botPerdeuLogin`; seções Loja diária (contador até a virada), Mercado noturno (preço antigo riscado, novo, selo "-35%", "até dd/mm") e Acessórios (selo do tipo; card com arte em pé + banner lado a lado; preço "X CR"), imagens com Coil, nome desconhecido "Skin nova"/"Item novo"; pull-to-refresh; menu ⋮ "Entrar de novo na Riot" e "Desconectar deste celular" (confirmação, `limpar()`). `LoginExpirou` → tela "Seu login expirou" com botão para LoginTela → `atualizar`. Cores: fundo `#0F1923`, cartão `#1F2731`, vermelho `#FF4655`, texto `#ECE8E1`. Nome do app "Loja do Grupo" e ícone próprio simples (vetor), sem marca da Riot.
- [ ] **Step 4:** Gerar keystore com `keytool` (JBR) em `%USERPROFILE%\lojavava-assinatura.jks` (senha aleatória gerada, gravada só em `app-android/keystore.properties`, gitignored, e nunca mostrada no chat); `./gradlew.bat :app:assembleRelease` → APK em `app/build/outputs/apk/release/` (não commitado; informar o caminho ao usuário).
- [ ] **Step 5:** Commit `feat(app): tela da loja e build assinado`.
- [ ] **Step 6 (com o usuário):** Matheus roda o SQL novo no Supabase (pedir e esperar). Conferir via REST que `convites` responde 200. Deploy do painel na Vercel (mesmo método de antes: `create_deployment` com arquivos inline, node 22.x). Testar `POST /api/app/estado` com chave inventada → 404.
- [ ] **Step 7 (com o usuário):** Matheus instala o APK, gera convite para a própria conta (conta existente "Matheus"), conecta, e confere a loja no app e que a conta continua `ok` no painel.
