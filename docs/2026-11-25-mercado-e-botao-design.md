# Mercado noturno + botão "Enviar loja agora" — design curto

## Por quê
Ver o mercado noturno junto com a loja, e poder testar o envio pelo painel a qualquer hora.

## Mercado noturno
- Vem no mesmo storefront v3 da loja, em `BonusStore` (só existe quando o mercado está ativo):
  `BonusStoreOffers[]` com `Offer.Rewards[0].ItemID`, `Offer.Cost[VP]` (original), `DiscountCosts[VP]`
  (com desconto), `DiscountPercent`; e `BonusStoreRemainingDurationInSeconds`.
- Enquanto ativo, cada conta recebe uma 2ª imagem logo depois da loja diária: grade 3×2,
  título `Mercado noturno · {nome} · até dd/mm`, cada quadrado com foto, nome, preço antigo riscado,
  preço com desconto e selo `-NN%`. Legenda:
  `🌙 Mercado noturno de {nome} (até dd/mm)` + linhas `• Nome — 1.775 → 1.154 VP (-35%)`.
- Vai todo dia enquanto estiver aberto. Falha ao ler/montar o mercado não derruba a loja diária
  (loga e manda só texto, ou pula se não der nem para ler).

## Botão "Enviar loja agora"
- Tabela nova `pedidos_envio` no Supabase (status `pendente|rodando|feito|erro`, datas, msg).
- Painel: botão grava um pedido `pendente`; mostra o último pedido ("⏳ na fila — chega em até 1 minuto",
  "🔄 enviando…", "✅ enviado às HH:MM", "❌ deu erro: …"); botão desabilitado se houver pedido
  pendente/rodando com menos de 10 min.
- Servidor: cron a cada minuto roda `python -m valorant_bot.pedidos` (com `flock` para não sobrepor);
  pega o pedido pendente mais antigo, marca `rodando` (só se ainda estiver pendente), roda o envio
  normal e marca `feito` ou `erro`. Sem pedido → sai em silêncio.
- O envio diário das 21:05 usa o mesmo lock (espera até 2 min).

## Abordagens consideradas
- API no servidor / SSH a partir da Vercel — descartadas: exporiam o servidor (só HTTP).
- Pedido no banco + checagem por minuto — escolhida (sem porta nova, até 1 min de espera).
