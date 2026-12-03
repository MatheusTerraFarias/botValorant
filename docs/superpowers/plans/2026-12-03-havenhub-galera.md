# HavenHub 1.7 — Plano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Galera (ranking, loja dos amigos, comparar), resumo semanal no WhatsApp, estatísticas por agente/mapa, gráfico de RR, rounds, reais, quanto gastei, aviso do mercado, widgets extras e modo claro.

**Spec:** `docs/superpowers/specs/2026-12-03-havenhub-galera-design.md`

## Global Constraints
- Bot: nada novo pode fazer o envio da loja falhar; falhas → um WARNING só com o tipo do erro. pytest com `responses`/fakes (`.venv/Scripts/python -m pytest -q`).
- Painel: padrões de `painel/lib/app-api.ts` (chave → hash → conta; 400/404/500 genéricos); `npx vitest run`, `npx tsc --noEmit`, `npx next build`.
- App: `FonteRiot.get` com reabrir sessão em 400/401; cache 24h de catálogos; cores de `ui/Tema.kt`; falha só esconde a parte; `export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"`, `./gradlew :app:testDebugUnitTest` e `:app:assembleRelease` em `app-android/`.
- Nunca logar ssid/tokens/chaves. Textos pt-BR. Datas em Brasília.

## Review Focus
1. Conta do bot com login expirado → some do ranking com selo "login expirou", sem quebrar a lista. (Task 2/4.)
2. Semana sem partidas → resumo diz "Ninguém jogou essa semana 😴" em vez de imagem vazia. (Task 3.)
3. Partida sem `kills`/`roundResults` (modos estranhos) → aba Rounds mostra "Sem detalhes de rounds". (Task 6.)
4. Taxa R$/VP vazia ou zero → esconde os reais. (Task 7.)
5. Modo claro: textos e selos continuam legíveis (contraste). (Task 9.)

---

### Task 1: Bot coleta estatísticas
**Files:** Create `valorant_bot/stats.py`, `tests/test_stats.py`; Modify `valorant_bot/riot.py` (sessão reaproveitável: token/entitlements/puuid/versão + `get(caminho)`), `valorant_bot/main.py` (chamar coleta após cada conta, isolado), `painel/supabase.sql` (tabelas `elo_conta`, `partida_conta`, RLS on, grant service_role, `notify pgrst`).
- Coleta por conta: userinfo (nick), playerloadout v3 (card), mmr (tier/rr), competitiveupdates (rr por match), match-history (10) e detalhes só das partidas que ainda não estão em `partida_conta` (consulta `match_id` existentes antes). HS pelo `damage[]` do subject; ACS opcional.
- Upserts com `Prefer: resolution=merge-duplicates`.
- [ ] Testes: parse de mmr/partida/hs; não busca detalhe já gravado; falha da coleta não impede envio (FakeWpp recebe a imagem).
- [ ] Commit `feat(bot): coleta de elo e partidas`.

### Task 2: Painel — rotas do grupo
**Files:** Create `painel/lib/grupo.ts` (+test), `painel/app/api/app/grupo/route.ts`, `painel/app/api/app/partidas-membro/route.ts`; Modify `painel/lib/app-api.ts` (+test).
- `grupo`: todas as contas ativas: último `elo_conta`, agregados das partidas dos últimos 30 dias (K/D, HS ponderado, vitória %, agente/mapa top), `rrSemana`/`partidasSemana` (desde segunda 00h Brasília), `lojaHoje` (diária de hoje do `historico_loja`), `status` da conta (expirado → `loginExpirou: true`). Ordena por tier desc, rr desc.
- `partidas-membro {chave, conta}`: últimas 20 partidas do membro (conta tem de estar ativa).
- [ ] Vitest: agregação, semana, ordenação, chave inválida/404.
- [ ] Commit `feat(painel): rotas do grupo`.

### Task 3: Resumo semanal no WhatsApp
**Files:** Create `valorant_bot/resumo.py`, `tests/test_resumo.py`; Modify `valorant_bot/grade.py` (desenho do cartão de resumo reaproveitando fontes/cores), README (cron).
- `python -m valorant_bot.resumo`: lê `partida_conta`/`elo_conta` da semana, monta imagem 1200px (título "Resumo da semana · dd/mm–dd/mm", destaques e ranking) e envia `imagem_bytes` com legenda curta "📊 Resumo da semana". Sem partidas → texto "Ninguém jogou essa semana 😴".
- [ ] Testes: cálculo dos destaques, semana sem partidas, falha de desenho → texto.
- [ ] Commit `feat(bot): resumo semanal`.

### Task 4: App — aba Galera e navegação
**Files:** Create `galera/Galera.kt`, `ui/GaleraTela.kt`, `ui/MembroTela.kt`, `ui/CompararTela.kt`; Modify `painel/PainelCliente.kt` (`grupo(chave)`, `partidasMembro(chave, contaId)`), `MainActivity.kt`/`ui/Abas.kt` (abas Loja·Desejos·Coleção·Galera·Perfil; ícone `Groups`), `ui/PerfilTela.kt` (cartão "Histórico da loja" que abre a tela atual).
- [ ] Testes: parse da rota; comparação (quem ganha cada linha).
- [ ] Commit `feat(app): aba galera e comparar`.

### Task 5: App — estatísticas por agente/mapa e gráfico de RR
**Files:** Create `perfil/Estatisticas.kt`, `ui/EstatisticasTela.kt`, `ui/GraficoRr.kt` (Canvas); Modify `ui/PerfilTela.kt` (cartão "Estatísticas").
- Fonte: partidas da própria conta via `partidasMembro` (se disponível) + as carregadas no app; RR das últimas 20 competitivas.
- [ ] Testes: agregação por agente/mapa, série do gráfico.
- [ ] Commit `feat(app): estatísticas e gráfico de RR`.

### Task 6: App — rounds no placar
**Files:** Modify `perfil/Partidas.kt` (`rounds: List<RoundInfo>` com vencedor, fim (`roundResultCode`: Elimination/Detonate/Defuse/Surrendered/""), abates `kills[]` com matador/vítima/agente/round), `ui/PartidaTela.kt` (seção "Rounds", expansível).
- [ ] Testes: parse de rounds e abates; sem dados → vazio.
- [ ] Commit `feat(app): rounds da partida`.

### Task 7: App — reais e quanto gastei
**Files:** Create `loja/Reais.kt`, `ui/ConfiguracoesTela.kt` (taxa R$/VP, tema); Modify Loja/Pacote/Skin telas (mostrar "≈ R$ X"), `ui/PerfilTela.kt` (cartão "Quanto já gastei"), `loja/Catalogo.kt` (preço por skin: tier de conteúdo `contenttiers` → VP padrão: Select 875, Deluxe 1275, Premium 1775, Exclusive 2175, Ultra 2475; melee ×2 aprox.; marcado estimativa).
- [ ] Testes: conversão, taxa 0 → null, soma da coleção.
- [ ] Commit `feat(app): reais e quanto gastei`.

### Task 8: App — aviso do mercado noturno e widgets extras
**Files:** Modify `desejos/AvisoDesejos.kt` (aviso único por mercado), Create `widget/EloWidget.kt`, `widget/ViradaWidget.kt` + infos xml, Manifest.
- [ ] Testes: aviso uma vez por mercado; texto do maior desconto.
- [ ] Commit `feat(app): aviso do mercado e widgets`.

### Task 9: App — modo claro + versão 1.7
**Files:** Modify `ui/Tema.kt` (esquema claro), `ui/ConfiguracoesTela.kt`, `MainActivity.kt`, `build.gradle.kts` (versionCode 10, "1.7").
- [ ] Testes do mapeamento de preferência; build; commit `feat(app): modo claro (1.7)`.

### Adendo (pedido do Matheus): Desejos sem Champions
Na Task 4, também: excluir dos pacotes/busca dos Desejos toda skin cuja linha (tema) começa com "Champions" (case-insensitive, trim) — mesmo tratamento das skins de passe (continuam em "Suas marcadas"). Teste: tema "Champions 2023" → excluída.

### Task 3b (pedido do Matheus): Login livre, sem código de convite
**Files:** `painel/supabase.sql` (`alter table contas add column if not exists puuid text unique;`), `painel/lib/riot.ts` (reauth com ssid → access_token → `https://auth.riotgames.com/userinfo` → `sub` (puuid) e `acct.game_name`), `painel/lib/app-api.ts` + `painel/app/api/app/entrar/route.ts`, `valorant_bot/stats.py`/`main.py` (gravar `puuid` da conta quando ainda vazio), app: `MainActivity.kt` (primeira tela = Login Riot; tela de convite removida do fluxo), `painel/PainelCliente.kt` (`entrar(ssid): Conectado`).
- `POST /api/app/entrar {ssid}`: servidor valida o ssid na Riot (sem confiar em puuid vindo do app). puuid já existe em `contas` → assume a conta (ssid novo, status novo, nova chave; `ativo` não muda); senão cria conta `nome = game_name` (ou "Jogador"), `puuid`, ssid, chave. Devolve `{nome, chave}`. ssid inválido → 403 `{erro:"login inválido"}`; Riot fora → 503 `{erro:"tente de novo"}`. Nunca logar ssid/token.
- Convites continuam funcionando no painel (rota `conectar` fica), mas o app não pede mais código.
- Contas existentes sem puuid: o bot preenche na próxima coleta; o Claude roda um preenchimento único antes de publicar.
- Testes: Vitest da rota (mock de fetch para Riot e Supabase: novo, existente, ssid inválido, Riot fora); pytest do preenchimento de puuid; app: fluxo sem convite.
