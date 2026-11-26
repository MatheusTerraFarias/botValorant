# Loja de acessórios — design curto

## Por quê
Ver a loja semanal de acessórios (Créditos do Reino) de cada conta, sem repetir a mesma imagem todo dia.

## O que faz
- Lê `AccessoryStore` do mesmo storefront v3: `AccessoryStoreOffers[].Offer.Cost[KC]` e
  `Offer.Rewards[0].{ItemTypeID, ItemID}`, mais `AccessoryStoreRemainingDurationInSeconds`.
  KC (Créditos do Reino) = `85ca954a-41f2-ce94-9b45-8ca3dd39a00d`.
- Tipos: Chaveiro `dd3bf334-87f3-40bd-b043-682a57a8dc3a` (ItemID = nível do chaveiro, `/v1/buddies/levels`),
  Spray `d5f120f8-ff8c-4aac-92ea-f2b5acbe9475` (`/v1/sprays`), Card `3f296c07-64c3-494c-923b-fe692a4fa1bd`
  (`/v1/playercards`), Título `de7caa6b-adf7-4588-bbd1-143831e786c6` (`/v1/playertitles`, sem imagem).
  Nomes/imagens de valorant-api.com em pt-BR.
- Terceira imagem por conta (depois da loja diária e do mercado), grade 2×2: título
  `Acessórios · {nome} · até dd/mm`; cada quadrado com foto, nome, preço `4.000 CR` e selo com o tipo.
  Legenda: `🎁 Loja de acessórios de {nome} (até dd/mm) — preços em Créditos do Reino` + linhas
  `• Tipo — Nome — 4.000 CR`.
- **Só envia quando muda**: coluna `contas.acessorios_enviados text` guarda os ItemIDs enviados
  (ordenados, separados por vírgula). No envio diário, manda só se diferente; grava após enviar.
  No botão "Enviar loja agora", manda sempre.
- Falha ao ler/montar acessórios (ou ao baixar o catálogo de acessórios) não derruba a loja diária
  nem marca a conta como erro.

## Sua parte
`alter table public.contas add column if not exists acessorios_enviados text;`
