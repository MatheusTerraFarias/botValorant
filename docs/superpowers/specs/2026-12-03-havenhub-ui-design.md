# HavenHub — nova UI (design curto)

**Por quê:** o Matheus achou a UI feia: as cores do app (vermelho Valorant) brigam com a logo (verde-água), os ícones das abas são emojis, e ele quer a Coleção como no Valorant, o nick do jogo com o card no topo, placar completo das partidas com o mapa de fundo e desejos agrupados por pacote. Prévias aprovadas na conversa.

**Decisões (aprovadas nas prévias):**
1. **Cores:** fundo `#0B0F14`, cartão `#161C24`, cartão elevado `#1E2630`, borda `#2A333F`, destaque verde-água `#2EE6C5`, texto `#ECE8E1`, texto fraco `#8A95A3`. Vermelho `#FF4655` só para desconto do mercado noturno e derrota. Faixa "atualização disponível" e selos usam o verde-água. Widget e notificação seguem a mesma paleta.
2. **Ícones das abas (mantidos, só melhores):** ícones Material de linha (Outlined) — Loja = Storefront, Desejos = StarBorder/Star, Coleção = GridView, Histórico = History, Perfil = Person. Aba ativa verde-água, inativas cinza.
3. **Topo com nick + card:** Loja e Perfil mostram o card equipado pequeno (quadrado, borda verde-água, arte `smallArt` de `playercards`) e o **nick do jogo só (sem #tag)**, de `userinfo.acct.game_name`. Card vem de `personalization/v2/players/{puuid}/playerloadout` → `Identity.PlayerCardID`. Falhou → sem card / nome do convite.
4. **Coleção estilo Valorant:** grade de armas agrupada por categoria (Rifles, SMGs, Escopetas, Pesadas, Snipers, Pistolas, Corpo a corpo), cada uma com a imagem da skin equipada (do mesmo `playerloadout` → `Guns[].SkinID`/`ChromaID`) e "N skins". Toque abre a arma: skin equipada em destaque ("Equipada") + grade das skins que a pessoa tem dessa arma (inclui a padrão). Toque na skin abre a tela da skin. Não dá para equipar pelo app.
5. **Placar da partida:** toque numa partida abre: faixa com a arte do mapa (`maps.splash`) escurecida, nome do mapa + modo + horário em cima, resultado + placar de rounds embaixo; depois os dois times (o seu primeiro) com ícone do agente, nick (fallback: nome do agente), K/D/A e ACS (score / rounds jogados), ordenados por ACS; sua linha destacada. Lista de partidas do Perfil ganha a faixa do mapa (`listViewIcon`) ao fundo.
6. **Desejos por pacote:** a busca vira cartões de pacotes (imagem do bundle, nome, "N armas · M marcadas"); skin → linha via `weapons/skins` `themeUuid` → `themes` (nome) → `bundles` com mesmo nome (imagem `displayIcon2`/`displayIcon`). Sem pacote → grupo "Outras". Toque abre as armas do pacote com estrela + "Desejar o pacote todo". "Suas marcadas" continua no topo.

**Não-metas:** equipar skins, trocar card, ver perfil de outros jogadores.
**Anti-metas:** nada pode atrasar a Loja; qualquer dado novo que falhar só some daquela parte.
**Entrega:** versão 1.5 (versionCode 6) publicada com `publicar.sh`.
7. **Inspecionar acessórios** (pedido depois): tocar num acessório da loja abre a tela dele — spray animado quando houver, card nas 3 artes, chaveiro grande, título em texto.
