# HavenHub — nova UI — Plano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Paleta da logo, ícones novos, topo com nick+card, Coleção estilo Valorant, placar das partidas com mapa e desejos por pacote — versão 1.5.

**Architecture:** Tudo no app `app-android/` (Kotlin/Compose, pacote `br.lojavava`). Dados novos da Riot (`playerloadout`, `userinfo.acct`) entram pela sessão existente (`FonteRiot.get`); catálogos novos (`playercards`, `themes`, `bundles`, campos extras de `weapons`, `maps.splash/listViewIcon`, ícones de agentes) em `loja/Catalogo.kt` com o cache de 24h.

**Spec:** `docs/superpowers/specs/2026-12-03-havenhub-ui-design.md`

## Global Constraints
- Cores exatas do spec (seção 1). Vermelho `#FF4655` só para desconto e derrota.
- Toda chamada nova é independente: falha esconde só aquela parte; nunca atrasa a Loja.
- Riot: usar `FonteRiot.get(s, caminho)` com o padrão de reabrir sessão uma vez em 400/401 (como Coleção/Perfil); `CookieExpirado` → fluxo de reconectar existente.
- Nunca logar ssid/tokens/chave. Textos pt-BR.
- Build/test: `export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"`; em `app-android/`: `./gradlew :app:testDebugUnitTest` e `./gradlew :app:assembleRelease`.

## Review Focus
1. Conta sem card equipado / loadout falhou → topo mostra só o nick (ou nome do convite) sem quadrado vazio quebrado. (Task 2.)
2. Arma sem skin equipada conhecida (Padrão) → grade mostra a imagem padrão da arma (`displayIcon` da arma). (Task 3.)
3. Partida de Mata-mata (sem times) → placar lista todos os jogadores num grupo só, sem "Time inimigo". (Task 4.)
4. Skin cujo tema não tem bundle → vai para "Outras". (Task 5.)
5. Jogador sem `gameName` na partida → mostra nome do agente. (Task 4.)

---

### Task 1: Paleta e ícones
**Files:** `ui/Tema.kt`, todas as telas em `ui/` que usam `Vermelho`/`Verde`/cores soltas, `MainActivity.kt` (barra de abas), `widget/LojaWidget.kt`, notificação em `desejos/AvisoDesejos.kt` (cor), `build.gradle.kts` (`androidx.compose.material:material-icons-extended` pela BOM).
- [ ] `Tema.kt`: constantes `Fundo #0B0F14`, `Cartao #161C24`, `CartaoAlto #1E2630`, `Borda #2A333F`, `Destaque #2EE6C5`, `Texto #ECE8E1`, `TextoFraco #8A95A3`, `Perigo #FF4655`; `primary = Destaque`, `onPrimary = #0B0F14`, `error = Perigo`.
- [ ] Trocar todo uso de vermelho como destaque por `Destaque`; manter `Perigo` só em desconto (mercado) e derrota (partidas). Faixas de atualização/bot usam `Destaque` (bot perdeu login pode ficar `Perigo`).
- [ ] Abas: `Icon(Icons.Outlined.Storefront / StarBorder / GridView / History / Person)`, ativa `Destaque`, inativa `TextoFraco`, indicador sutil.
- [ ] Testes + build; commit `feat(app): paleta da logo e ícones novos`.

### Task 2: Topo com nick + card equipado
**Files:** Create `perfil/Jogador.kt`, `ui/TopoJogador.kt`; Modify `riot/RiotCliente.kt` (guardar `gameName` do userinfo na `SessaoRiot`), `loja/Catalogo.kt` (`cards(): Map<String,String>` uuid→smallArt), `ui/LojaTela.kt`, `ui/PerfilTela.kt`; Tests.
**Produces:** `SessaoRiot.nick: String?` (de `acct.game_name`); `data class Loadout(val cardId: String?, val armas: Map<String, ArmaEquipada>)` com `data class ArmaEquipada(val armaId: String, val skinId: String, val nivelId: String?, val chromaId: String?)`; `fun parseLoadout(json): Loadout` (de `playerloadout`: `Identity.PlayerCardID`, `Guns[].ID/SkinID/SkinLevelID/ChromaID`, ids minúsculos); `suspend fun carregarLoadout(...)` reaproveitável pela Task 3; composable `TopoJogador(nick, cardUrl, subtitulo)`.
- [ ] Testes: `parseLoadout` com fixture; userinfo com/sem `acct` → nick/null.
- [ ] Commit `feat(app): nick e card no topo`.

### Task 3: Coleção estilo Valorant
**Files:** Modify `colecao/*`, `ui/ColecaoTela.kt`; Create `ui/ArmaTela.kt`; Modify `loja/Catalogo.kt` (armas: uuid → nome, categoria pt-BR, displayIcon, e uuid da skin padrão; skins com `uuid` da skin além do nível 1).
**Interfaces:** Consumes `Loadout` (Task 2). `data class ArmaColecao(val armaId, val nome, val categoria, val imagemEquipada: String?, val nomeEquipada: String, val skins: List<SkinDetalhe>)`; `fun montarColecao(ids, detalhes, armas, loadout): List<Pair<String, List<ArmaColecao>>>` (categorias na ordem Rifles, SMGs, Escopetas, Pesadas, Snipers, Pistolas, Corpo a corpo).
- [ ] Testes: equipada achada pelo SkinID; padrão quando não achar; contagem; ordem das categorias.
- [ ] Commit `feat(app): coleção estilo valorant`.

### Task 4: Placar da partida com mapa
**Files:** Modify `perfil/Partidas.kt`, `ui/PerfilTela.kt`, `loja/Catalogo.kt` (mapas: splash + listViewIcon; agentes: displayIcon); Create `ui/PartidaTela.kt`.
**Interfaces:** `data class JogadorPartida(val nick: String, val agente: String, val agenteIcone: String?, val k: Int, val d: Int, val a: Int, val acs: Int, val time: String, val voce: Boolean)`; `Partida` ganha `id`, `mapaSplash`, `mapaFaixa`, `jogadores: List<JogadorPartida>`, `meuTime: String?`, `rounds: Int`; ACS = score / max(rounds,1).
- [ ] Testes: ACS; ordenação; seu time primeiro; mata-mata (grupo único); nick ausente → agente.
- [ ] Commit `feat(app): placar da partida com mapa`.

### Task 5: Desejos por pacote
**Files:** Modify `ui/DesejosTela.kt`, `desejos/Desejos.kt`, `loja/Catalogo.kt` (themes, bundles; `SkinDetalhe.tema`); Create `desejos/Pacotes.kt`, `ui/PacoteTela.kt`.
**Interfaces:** `data class Pacote(val nome: String, val imagem: String?, val skins: List<SkinDetalhe>)`; `fun agruparPacotes(detalhes, temas: Map<String,String>, bundles: Map<String,String?>): List<Pacote>` (nome do tema = nome do bundle, case-insensitive; sem bundle → "Outras" no fim); `Desejos.adicionarTodos(ids)`.
- [ ] Testes: agrupamento, "Outras", desejar pacote todo.
- [ ] Commit `feat(app): desejos por pacote`.

### Task 6: Inspecionar acessórios + versão 1.5
**Files:** Create `ui/AcessorioTela.kt`; Modify `loja/Catalogo.kt` (acessórios guardam também: spray `animationGif`/`fullTransparentIcon`, card `smallArt`/`wideArt`/`largeArt`, chaveiro `displayIcon`, título `titleText`), `MainActivity.kt` (rota `aoAbrirAcessorio(id, tipo)`), `ui/LojaTela.kt` (toque nos cartões de acessório), `build.gradle.kts` versionCode 6 / "1.5", Coil GIF (`io.coil-kt:coil-gif`).
**Interfaces:** `data class AcessorioDetalhe(val id: String, val tipo: String, val nome: String, val imagens: List<Pair<String,String>>, val animacao: String?, val texto: String?)` (rótulo pt-BR → url; ex. card: "Em pé", "Deitado", "Pequeno"); `FonteCatalogo.acessorioDetalhe(id): AcessorioDetalhe?`.
- [ ] Tela: nome, tipo, preço quando vier da loja; spray animado (GIF via Coil) quando houver; card nas 3 artes; chaveiro grande; título como texto estilizado. Sem detalhe → só nome.
- [ ] Testes do parse por tipo; build; commit `feat(app): inspecionar acessórios (1.5)`.
