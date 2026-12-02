# Vitrine — novas funções (design)

## Por quê
O Matheus quer o Vitrine mais completo, para o pessoal abrir o app no dia a dia e não só ver a loja. Pediu: lista de desejos com aviso, saldo, vídeo/variações da skin, widget, compartilhar a loja, histórico da loja, coleção e, se der, elo e partidas. Ele delegou todas as decisões ("decida as coisas e pode começar"); só escolheu que o **histórico vem do bot**.

## Metas
- 8 funções, entregues em 3 levas, cada uma uma versão publicada pela atualização do app (1.2, 1.3, 1.4).
- Nada disso pode atrapalhar o que já existe: a loja abre igual, e o envio do bot no grupo não pode falhar por causa do histórico.

## Não-metas
- Ver loja/coleção de outras pessoas, comprar skins, notificação vinda do servidor (push), iPhone.

## Anti-metas
- Segredos (ssid, chave do app, chave do Supabase) em log, em imagem compartilhada ou no widget.
- O app ficar lento para abrir: cada função nova carrega sozinha, sem segurar a tela da loja.

## Decisões (todas do Claude, menos o histórico)
**Riot no app.** `RiotCliente` passa a abrir uma "sessão" (reauth + entitlements + puuid + versão) uma vez e reaproveitar para: loja, carteira (`/store/v1/wallet/{puuid}`), coleção (`/store/v1/entitlements/{puuid}/{tipo}`), elo (`/mmr/v1/players/{puuid}`) e partidas (`/match-history/v1/history/{puuid}` + `/match-details/v1/matches/{id}`), todos em `pd.na.a.pvp.net` com os mesmos cabeçalhos da loja. Cada chamada nova é independente: se falhar, só aquela parte mostra "não deu para carregar".

**Navegação.** Barra de abas embaixo: **Loja · Desejos · Coleção · Histórico · Perfil**. Perfil = elo, partidas e saldo detalhado.

**Leva 1 — 1.2**
- *Saldo*: no topo da Loja, VP · Radianita · Créditos do Reino, e a linha "Dá para comprar X de 4 skins de hoje" (conta gulosa pelas mais baratas).
- *Vídeo e variações*: tocar numa skin (loja, mercado, coleção, desejos, histórico) abre a tela da skin: imagem, níveis (com vídeo quando houver) e cores (chromas) com imagem e vídeo. Dados do catálogo pt-BR `weapons/skins` (mapa: id do nível 1 → skin). Vídeo com Media3/ExoPlayer, só toca quando a pessoa aperta play.
- *Compartilhar*: botão na Loja gera uma imagem da loja do dia (nome da pessoa, 4 skins com preço, mercado se aberto) e abre o "Compartilhar" do Android. Sem nenhum dado sensível.

**Leva 2 — 1.3**
- *Lista de desejos*: estrela na tela da skin e uma aba "Desejos" com busca no catálogo de skins. Guardada só no celular. Uma tarefa diária (WorkManager) logo após a virada da loja (21h00 de Brasília, com folga de alguns minutos e rede obrigatória) busca a loja e, se alguma skin desejada apareceu (loja diária ou mercado noturno), mostra notificação "⭐ {skin} está na sua loja hoje!". Pede permissão de notificação na primeira estrela (Android 13+).
- *Coleção*: aba com as skins que a pessoa tem (busca por nome, agrupadas por arma). Na loja, skin que a pessoa já tem ganha selo "Você já tem".
- *Widget*: widget de tela inicial (Glance) com as 4 skins do dia (nome + preço + miniatura) e o tempo até a virada; atualizado pela mesma tarefa diária e sempre que o app carrega a loja. Tocar abre o app.

**Leva 3 — 1.4**
- *Histórico (pelo bot — decisão do Matheus)*: a cada envio, o bot grava no Supabase a loja de cada conta: tabela `historico_loja(conta_id, data, diaria, mercado, acessorios)`, uma linha por conta por dia (data de Brasília; reenvio no mesmo dia sobrescreve). Falha ao gravar só gera log — nunca impede o envio. Painel ganha `POST /api/app/historico {chave}` → últimos 90 dias da conta da chave. Aba Histórico: lista por dia (toque abre a skin) e um resumo "mais apareceram". O Matheus roda o SQL novo antes do deploy.
- *Elo e partidas*: aba Perfil com elo atual (ícone e nome do tier pt-BR de `competitivetiers`, RR, maior elo do ato) e as últimas 10 partidas (mapa, agente, modo, vitória/derrota, K/D/A, placar), detalhes carregados aos poucos. Se a Riot recusar, a aba diz "Elo indisponível agora" e o resto do app segue.

## Restrições
- Kotlin/Compose, mesmo projeto `app-android/`, padrões existentes (interfaces em `dados/Fontes.kt`, testes com MockWebServer/fakes).
- Painel Next.js e bot Python seguem os padrões atuais; deploy do painel pela Vercel como antes; SQL rodado pelo Matheus.
- Publicação de cada leva com `app-android/publicar.sh` (versionCode 3/4/5).
- Nada de segredo em log; textos pt-BR.

## Deixado para quem constrói
Layout fino de cada tela, bibliotecas pequenas (Media3, WorkManager, Glance), formato exato do JSON do histórico, como a imagem compartilhada é desenhada.
