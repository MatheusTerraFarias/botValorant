# Vitrine — novas funções — Plano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Saldo, vídeo/variações, compartilhar, lista de desejos com aviso, coleção, widget, histórico (pelo bot) e elo/partidas no app Vitrine, em 3 levas publicadas (1.2, 1.3, 1.4).

**Architecture:** O app (Kotlin/Compose, `app-android/`, pacote `br.lojavava`) ganha uma sessão Riot reaproveitável e novas fontes de dados atrás das interfaces de `dados/Fontes.kt`; telas novas em abas. O histórico vem do bot Python (grava no Supabase) e chega ao app por uma rota nova do painel Next.js.

**Tech Stack:** Kotlin 2.2, Compose BOM 2025.08, OkHttp 4.12, kotlinx.serialization, Coil 2.7, AndroidX Media3 (ExoPlayer), WorkManager, Glance; Python 3.10 + pytest; Next.js 15.5 + Vitest.

**Spec:** `docs/superpowers/specs/2026-12-02-vitrine-funcoes-design.md`

## Global Constraints
- Nunca logar/imprimir ssid, tokens, chave do app, SUPABASE_KEY, senha da keystore; nada sensível em imagem compartilhada ou widget.
- Riot: tudo em `https://pd.na.a.pvp.net` com os mesmos cabeçalhos da loja (`Authorization: Bearer`, `X-Riot-Entitlements-JWT`, `X-Riot-ClientVersion`, `X-Riot-ClientPlatform`). Moedas: VP `85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741`, Radianita `e59aa87c-4cbf-517a-5983-6e81511be9b7`, KC `85ca954a-41f2-ce94-9b45-8ca3dd39a00d`. Tipo entitlement skin (nível) `e7c63390-eda7-46e0-bb7a-a6abdacd2433`.
- Cada função nova carrega independente: falha mostra mensagem curta só naquela parte; nunca derruba ou atrasa a Loja.
- Textos pt-BR; cores do tema existente (`ui/Tema.kt`).
- Build/test: `export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"`; em `app-android/`: `./gradlew :app:testDebugUnitTest` e `./gradlew :app:assembleRelease`. Manter workarounds de `gradle.properties`.
- versionCode/versionName: leva 1 → 3/"1.2", leva 2 → 4/"1.3", leva 3 → 5/"1.4" (o último task de cada leva sobe a versão).
- Bot: o envio no grupo nunca falha por causa do histórico.

## Review Focus
1. Conta sem nenhuma skin / carteira com moeda ausente → Coleção vazia "Você ainda não tem skins" e saldo mostra 0, sem crash. (Testes em Tasks 1 e 5.)
2. Skin da loja sem entrada no catálogo `weapons/skins` (skin nova) → tela da skin mostra só nome/imagem, sem níveis/cores, sem crash. (Task 2.)
3. Notificação da lista de desejos com login vencido ou sem rede → a tarefa termina quieta (sem notificação falsa) e tenta no próximo dia. (Task 4.)
4. Bot sem tabela `historico_loja` (SQL não rodado) → envio no grupo segue igual, só um WARNING. (Task 7.)
5. Conta sem partidas competitivas / MMR sem temporada atual → Perfil mostra "Sem elo nesta temporada" e lista vazia. (Task 9.)

---

## Leva 1 (1.2)

### Task 1: Sessão Riot + carteira + saldo na Loja
**Files:** Modify `riot/RiotCliente.kt`, `dados/Fontes.kt`, `ui/LojaViewModel.kt`, `ui/LojaTela.kt`; Create `riot/Sessao.kt`, `loja/Carteira.kt`; Test `riot/RiotClienteTest.kt`, `loja/CarteiraTest.kt`, `ui/LojaViewModelTest.kt`.
**Interfaces — Produces:**
- `data class SessaoRiot(val token: String, val entitlements: String, val puuid: String, val versao: String, val ssid: String)` (ssid = renovado)
- `interface FonteRiot` ganha: `suspend fun abrirSessao(ssid: String): SessaoRiot` (CookieExpirado como hoje), `suspend fun loja(s: SessaoRiot): JsonObject`, `suspend fun carteira(s: SessaoRiot): JsonObject`, `suspend fun get(s: SessaoRiot, caminho: String): JsonObject` (GET em `pd.na.a.pvp.net/$caminho` com os cabeçalhos — usado pelas Tasks 5 e 9). `buscarLoja(ssid)` continua existindo (implementado via sessão) para o worker.
- `data class Carteira(val vp: Int, val radianita: Int, val kc: Int)`; `fun parseCarteira(json: JsonObject): Carteira` (`Balances`; moeda ausente = 0).
- `fun quantasCabem(vp: Int, precos: List<Int>): Int` (guloso pelos mais baratos).
- `EstadoLoja.Pronta` ganha `carteira: Carteira?` (null = ainda carregando/falhou) e o ViewModel guarda a `SessaoRiot` em `sessao: SessaoRiot?` para outras telas.
- [ ] Testes: `parseCarteira` com as 3 moedas e com `Balances` vazio → `Carteira(0,0,0)`; `quantasCabem(3000, listOf(1775, 875, 2175, 1275)) == 2`, `quantasCabem(0, …) == 0`; RiotCliente com MockWebServer: `abrirSessao` faz authorize+entitlements+userinfo+versão **uma vez**, depois `loja` e `carteira` reutilizam o token (contar requests); carteira 500 → ViewModel ainda emite `Pronta` com `carteira == null`.
- [ ] UI: faixa no topo da Loja "VP 1.234 · Radianita 20 · CR 3.000" e "Dá para comprar X de 4 skins de hoje" (ou "Saldo indisponível").
- [ ] FAIL → implementar → PASS; commit `feat(app): sessão Riot e saldo`.

### Task 2: Tela da skin (níveis, cores, vídeo)
**Files:** Modify `loja/Catalogo.kt`, `dados/Fontes.kt`, `MainActivity.kt` (rota), `ui/LojaTela.kt` (toque); Create `ui/SkinTela.kt`, `loja/SkinDetalhe.kt`; Test `loja/CatalogoTest.kt`.
**Interfaces — Produces:**
- `data class Variacao(val nome: String, val imagem: String?, val video: String?)`; `data class SkinDetalhe(val nivel1: String, val nome: String, val imagem: String?, val niveis: List<Variacao>, val cores: List<Variacao>)`.
- `FonteCatalogo.detalhes(): Map<String, SkinDetalhe>` — de `weapons/skins?language=pt-BR`, chave = uuid do **nível 1** em minúsculas (é o id que a loja/coleção/histórico usam); cache 24h como os outros.
- Rota/tela `SkinTela(nivel1: String)` acessível de qualquer lista via `aoAbrirSkin(nivel1: String)`.
- [ ] Testes: fixture `weapons_skins.json` (1 skin com 2 níveis — um com `streamedVideo` — e 2 chromas) → mapa com a chave do nível 1, 2 níveis, 2 cores; skin sem levels → ignorada sem crash.
- [ ] UI: imagem grande, nome, lista de níveis e cores (miniatura + nome); vídeo com Media3 `PlayerView` só ao tocar play; skin sem detalhe → só nome/imagem e "Sem variações". Dependência `androidx.media3:media3-exoplayer` + `media3-ui`.
- [ ] Commit `feat(app): tela da skin com níveis, cores e vídeo`.

### Task 3: Compartilhar a loja + versão 1.2
**Files:** Create `compartilhar/ImagemLoja.kt`; Modify `ui/LojaTela.kt`, `res/xml/*` (paths do FileProvider: `cache-path name="compartilhar" path="compartilhar/"`), `app/build.gradle.kts` (versionCode 3, "1.2"); Test `compartilhar/ImagemLojaTest.kt` (só a parte pura).
**Interfaces — Produces:** `fun textoCompartilhar(nome: String, data: String): String` = "Loja de {nome} · {dd/MM} — via Vitrine"; `suspend fun gerarImagemLoja(ctx, nome, loja, skins): File` (Bitmap desenhado com Canvas: título, 4 skins com miniatura/nome/preço, mercado se houver; PNG em `cache/compartilhar/loja.png`).
- [ ] Teste de `textoCompartilhar`. Botão "Compartilhar" na Loja → `Intent.ACTION_SEND` image/png com URI do FileProvider + texto.
- [ ] Testes + `assembleRelease` ok; commit `feat(app): compartilhar loja (1.2)`.

## Leva 2 (1.3)

### Task 4: Abas, lista de desejos e aviso diário
**Files:** Create `ui/Abas.kt`, `ui/DesejosTela.kt`, `desejos/Desejos.kt`, `desejos/AvisoDesejos.kt` (Worker); Modify `MainActivity.kt`, `ui/SkinTela.kt` (estrela), `AndroidManifest.xml` (`POST_NOTIFICATIONS`), `build.gradle.kts` (`androidx.work:work-runtime-ktx`); Test `desejos/DesejosTest.kt`, `desejos/AvisoDesejosTest.kt`.
**Interfaces — Produces:**
- Abas: `Loja · Desejos · Coleção · Histórico · Perfil` (Coleção/Histórico/Perfil mostram "Em breve" até suas tasks).
- `class Desejos(prefs)`: `fun lista(): Set<String>`, `fun alternar(nivel1: String)`, `fun contem(nivel1): Boolean`.
- `fun desejosNaLoja(desejos: Set<String>, loja: Loja): List<String>` (ids da diária + mercado presentes nos desejos).
- `fun proximaExecucao(agoraUtc: Instant): Duration` = até a próxima 00:10 UTC (21h10 Brasília).
- Worker `AvisoDesejos`: lê ssid do `Guardado`, `buscarLoja`, `desejosNaLoja`; para cada → notificação "⭐ {nome} está na sua loja hoje!" (toque abre o app); `CookieExpirado`/rede → `Result.success()` sem notificar. Agendado como trabalho único reencadeado (`OneTimeWorkRequest` com `setInitialDelay(proximaExecucao)`, rede obrigatória) ao abrir o app e ao final de cada execução.
- [ ] Testes: `desejosNaLoja` (diária, mercado, nenhum); `proximaExecucao` às 23:00 UTC → 1h10, às 00:20 UTC → 23h50; worker com fakes: login vencido → sem notificação.
- [ ] UI: estrela na SkinTela (pede permissão de notificação na 1ª vez, Android 13+); aba Desejos = lista + busca no catálogo `detalhes()` por nome; toque abre a skin; na Loja, skin desejada ganha selo "⭐ Desejo".
- [ ] Commit `feat(app): abas e lista de desejos com aviso`.

### Task 5: Coleção
**Files:** Create `colecao/Colecao.kt`, `ui/ColecaoTela.kt`; Modify `ui/Abas.kt`, `ui/LojaTela.kt` (selo); Test `colecao/ColecaoTest.kt`.
**Interfaces:** Consumes `FonteRiot.get(s, "store/v1/entitlements/{puuid}/e7c63390-eda7-46e0-bb7a-a6abdacd2433")` e `detalhes()`. Produces `fun parseColecao(json): Set<String>` (`Entitlements[].ItemID` minúsculo); `fun agruparPorArma(ids, detalhes): Map<String, List<SkinDetalhe>>` (arma = última palavra do nome? **não** — usar o campo do catálogo: incluir `arma: String` em `SkinDetalhe` vindo do `displayName` da arma em `weapons?language=pt-BR`; ajuste `Catalogo.detalhes()` para preencher). IDs sem detalhe ficam em "Outras".
- [ ] Testes: parse (2 itens, vazio → vazio), agrupamento com id desconhecido → "Outras".
- [ ] UI: aba Coleção com contagem, busca, grupos por arma, toque abre a skin; vazio → "Você ainda não tem skins"; selo "Você já tem" na Loja.
- [ ] Commit `feat(app): coleção`.

### Task 6: Widget + versão 1.3
**Files:** Create `widget/LojaWidget.kt` (Glance), `widget/UltimaLoja.kt`, `res/xml/loja_widget_info.xml`; Modify `AndroidManifest.xml` (receiver), `ui/LojaViewModel.kt` e `desejos/AvisoDesejos.kt` (salvar última loja + atualizar widget), `build.gradle.kts` (`androidx.glance:glance-appwidget`, versionCode 4, "1.3"); Test `widget/UltimaLojaTest.kt`.
**Interfaces:** `data class ItemWidget(val nome: String, val preco: String, val imagemArquivo: String?)`; `data class UltimaLoja(val nome: String, val itens: List<ItemWidget>, val viraEm: Long)` (epoch s); `fun salvar(ctx, UltimaLoja)` / `fun ler(ctx): UltimaLoja?` em JSON no `filesDir` + miniaturas PNG baixadas (Coil) em `filesDir/widget/`. Widget: título "Loja de {nome}", 4 linhas com miniatura/nome/preço e "Vira em Xh". Sem dados → "Abra o Vitrine uma vez".
- [ ] Testes de serialização de `UltimaLoja` (ida e volta; arquivo corrompido → null).
- [ ] Testes + `assembleRelease`; commit `feat(app): widget da loja (1.3)`.

## Leva 3 (1.4)

### Task 7: Histórico no bot + rota do painel
**Files:** Modify `painel/supabase.sql` (append), `valorant_bot/main.py`; Create `valorant_bot/historico.py`, `tests/test_historico.py`, `painel/lib/historico.ts`, `painel/lib/historico.test.ts`, `painel/app/api/app/historico/route.ts`; Modify `painel/lib/app-api.ts` (+ teste).
**SQL:**
```sql
create table if not exists public.historico_loja (
  conta_id uuid not null references public.contas(id) on delete cascade,
  data date not null,
  diaria jsonb not null default '[]',
  mercado jsonb,
  acessorios jsonb,
  primary key (conta_id, data)
);
alter table public.historico_loja enable row level security;
grant select, insert, update, delete on public.historico_loja to service_role;
notify pgrst, 'reload schema';
```
**Interfaces:**
- Python `class RepoHistorico(url, key)`: `def gravar(conta_id: str, data: str, diaria: list[dict], mercado: list[dict] | None, acessorios: list[dict] | None) -> None` (POST upsert `Prefer: resolution=merge-duplicates`, `on_conflict=conta_id,data`). Itens: diária `{"id","preco"}`, mercado `{"id","preco","preco_original","desconto"}`, acessórios `{"id","tipo","preco"}`. `main._processar_conta` chama após montar as seções (data de Brasília `YYYY-MM-DD`), dentro de try/except → `log.warning` sem detalhes sensíveis. `rodar(...)` recebe `historico=None` opcional; `__main__`/`pedidos` passam o repo.
- Painel `historicoDaConta(contaId: string, dias = 90)`; `historico(entrada: unknown)` em `app-api.ts` → 200 `{dias: [{data, diaria, mercado, acessorios}]}` ordenado desc | 400 | 404 | 500 (mesmo padrão de `estado`).
- [ ] pytest: gravação com o payload/URL/headers exatos; erro do Supabase não impede o `imagem_bytes` (FakeWpp recebe a imagem) e gera WARNING; mercado ausente → `null`. Vitest: rota com chave válida/desconhecida/inválida.
- [ ] `pytest`, `npx vitest run`, `npx tsc --noEmit`, `npx next build` ok; commit `feat: histórico da loja (bot + painel)`.

### Task 8: Aba Histórico
**Files:** Create `ui/HistoricoTela.kt`, `historico/Historico.kt`; Modify `painel/PainelCliente.kt` (+ `dados/Fontes.kt`), `ui/Abas.kt`; Test `historico/HistoricoTest.kt`, `painel/PainelClienteTest.kt`.
**Interfaces:** `PainelCliente.historico(chave): List<DiaHistorico>?` (null em falha; 404 → `ContaNaoEncontrada`); `data class DiaHistorico(val data: String, val diaria: List<Oferta>, val mercado: List<OfertaNoturna>?, val acessorios: List<OfertaAcessorio>?)`; `fun maisApareceram(dias: List<DiaHistorico>, n: Int = 5): List<Pair<String, Int>>` (só diária+mercado, desc por contagem, empate por id).
- [ ] Testes: parse do JSON da rota; `maisApareceram` com repetição e empate; falha → null.
- [ ] UI: resumo "Mais apareceram" no topo + lista de dias (data dd/MM, 4 miniaturas, mercado se houver); toque abre a skin; vazio → "O histórico começa a aparecer a partir do próximo envio do bot".
- [ ] Commit `feat(app): aba histórico`.

### Task 9: Perfil — elo e partidas + versão 1.4
**Files:** Create `perfil/Elo.kt`, `perfil/Partidas.kt`, `ui/PerfilTela.kt`; Modify `loja/Catalogo.kt` (tiers, mapas, agentes), `ui/Abas.kt`, `build.gradle.kts` (versionCode 5, "1.4"); Test `perfil/EloTest.kt`, `perfil/PartidasTest.kt`.
**Interfaces:** Consumes `FonteRiot.get`. Elo: `get(s,"mmr/v1/players/{puuid}")` → `data class Elo(val tier: Int, val rr: Int, val maiorTier: Int?)?` via `fun parseElo(json, temporadaAtual: String?): Elo?` (usa `LatestCompetitiveUpdate.TierAfterUpdate`/`RankedRatingAfterUpdate`; maior do ato de `QueueSkills.competitive.SeasonalInfoBySeasonID[temporada].CompetitiveTier`; sem dados → null). Partidas: `get(s,"match-history/v1/history/{puuid}?startIndex=0&endIndex=10")` → ids; detalhes `get(s,"match-details/v1/matches/{id}")` → `data class Partida(val mapa: String, val agente: String, val modo: String, val venceu: Boolean?, val k: Int, val d: Int, val a: Int, val placar: String)` via `fun parsePartida(json, puuid, mapas, agentes): Partida`. Catálogo ganha `tiers()` (competitivetiers último episódio: número → nome pt-BR + ícone), `mapas()` (`mapUrl` → nome) e `agentes()` (uuid → nome).
- [ ] Testes com fixtures: elo normal, sem temporada → null; partida vitória/derrota, jogador ausente → `venceu=null`.
- [ ] UI: aba Perfil: saldo completo (da Task 1), cartão do elo (ícone, nome, RR, maior do ato) ou "Sem elo nesta temporada"/"Elo indisponível agora"; lista das 10 partidas carregadas uma a uma.
- [ ] Testes + `assembleRelease`; commit `feat(app): perfil com elo e partidas (1.4)`.

## Depois de cada leva (controller)
Revisão final da leva; `./publicar.sh`; instalar no celular conectado (`adb install -r`) e conferir telas. Leva 3: Matheus roda o SQL, deploy do painel, atualizar o bot no servidor (`git archive` como antes).
