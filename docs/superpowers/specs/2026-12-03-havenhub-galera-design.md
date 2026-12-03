# HavenHub 1.7 — Galera, estatísticas e extras (design)

**Por quê:** o Matheus pediu todas as ideias da lista: ranking da galera, loja da galera, resumo semanal no WhatsApp, estatísticas por agente e mapa, gráfico de RR, detalhe por round, calculadora de VP, aviso do mercado noturno, quanto já gastou, comparar com amigo, mais widgets e modo claro. Ele delegou as decisões ("pode fazer todos", padrão de "decida as coisas" da conversa).

## Decisões (do Claude)
- **Dados do grupo vêm do bot:** o bot já tem o login de todas as contas. Uma vez por dia (junto do envio das 21h05) ele também busca, para cada conta, o elo atual (MMR) e as partidas novas, e grava no Supabase. O app lê pelo painel. Assim o ranking/comparação valem para todos do grupo, mesmo quem não usa o app.
- **Privacidade:** a loja de cada um já é enviada no grupo do WhatsApp, então a "loja da galera" mostra a de todos do bot, sem opt-in. Estatísticas mostradas são as mesmas que o grupo já veria (elo, K/D, HS, agentes).
- **Navegação:** abas viram **Loja · Desejos · Coleção · Galera · Perfil**. O **Histórico da loja** sai da barra e vira um cartão "Histórico da loja" no Perfil (abre a mesma tela de hoje).
- **Reais:** VP → R$ usa uma taxa editável no app (padrão R$ 0,0374 por VP ≈ R$ 199,90 / 5.350 VP), marcada como "estimativa"; dá para corrigir nas configurações.
- **Resumo semanal:** domingo às 21h10 (Brasília) o bot manda no grupo uma imagem (no estilo das lojas) com: quem mais jogou, maior HS%, maior K/D, quem mais subiu de RR na semana, e o ranking de elo. Só conta partidas da semana (segunda 00h → domingo).

## Servidor (bot + Supabase + painel)
- Tabelas novas (SQL que o Matheus roda):
  - `elo_conta(conta_id, data, tier, rr, nick, card)` — uma linha por conta por dia (upsert).
  - `partida_conta(conta_id, match_id, inicio, fila, mapa, agente, venceu, k, d, a, score, rounds, hs_cabeca, hs_total, rr)` — PK (conta_id, match_id).
- Bot: `valorant_bot/stats.py` coleta (mmr, competitiveupdates, match-history últimas 10, detalhes só das novas), grava; falha de uma conta só gera WARNING e nunca afeta o envio da loja. `valorant_bot/resumo.py` monta e envia o resumo semanal (cron domingo).
- Painel: `POST /api/app/grupo {chave}` → `{membros:[{nome, nick, card, tier, rr, rrSemana, partidasSemana, kd, hs, agenteTop, lojaHoje:[ids]}]}` (últimos 30 dias de partidas para agregados; loja de hoje do `historico_loja`). `POST /api/app/partidas-membro {chave, conta}` → últimas 20 partidas resumidas de um membro (para comparar).

## App
1. **Aba Galera:** ranking por elo (card, nick, ícone do tier, RR, "+N RR na semana"); toque num membro → perfil do membro (estatísticas resumidas + loja de hoje dele) com botão **Comparar comigo** (lado a lado: elo, HS, K/D, vitória %, agente/mapa favorito).
2. **Perfil > Estatísticas:** por agente (partidas, vitória %, K/D, HS) e por mapa (partidas, vitória %), a partir das partidas que o app já carrega + as do servidor da própria conta (até 30 dias). **Gráfico de RR** (linha das últimas 20 competitivas, de competitiveupdates).
3. **Placar > Rounds:** lista de rounds (vencedor, como terminou: eliminação/spike/defuse/tempo), e para cada round os abates (matador → vítima, com agente). Dados de `roundResults` e `kills` do detalhe.
4. **Loja:** valor em reais ao lado do VP (estimativa) nas skins do dia, mercado e pacotes; **Quanto já gastei** no Perfil (soma do preço das skins da coleção pelo catálogo de ofertas valorant-api `bundles`/`offers` quando houver, senão pela tier de preço; marcado estimativa).
5. **Aviso do mercado noturno:** a tarefa diária, quando o mercado estiver aberto e ainda não avisado, notifica "🌙 Mercado noturno aberto — maior desconto: X (-Y%)".
6. **Widgets extras:** "Elo" (tier, RR, última variação) e "Virada da loja" (contagem até a virada).
7. **Modo claro:** opção Claro/Escuro/Sistema nas configurações (⋮), paleta clara com o mesmo verde-água.

## Não-metas
Push do servidor, chat, apostas, qualquer coisa que exija login de outras pessoas no app.

## Anti-metas
Envio diário da loja quebrar por causa das estatísticas; app atrasar a Loja; nick/loja de alguém aparecer para quem não está no bot.

## Entrega
SQL novo (Matheus roda) → bot no servidor → painel na Vercel → app 1.7 publicado.
