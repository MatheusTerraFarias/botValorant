# Chat da galera — desenho

**Por quê:** ideia do Wallaf, aprovada pelo Matheus: "um chat por grupo; compartilhar status de partidas, KDs, maestria de agentes, armas da loja da pessoa; tipo o negócio de clã do Clash". Hoje a Galera é só um ranking: a pessoa olha e sai. Com conversa e cartões, ela tem motivo para voltar.

Estado: **proposta, esperando o ok do Matheus.** Nada foi construído.

## Como funciona
- Cada galera tem o seu chat, a principal também. Só quem está nela lê e escreve.
- Na aba Galera, no topo: **Ranking | Chat**, com um número de mensagens não lidas.
- Mensagem de texto de até 300 letras. Sem foto, áudio ou arquivo.
- Botão **+** ao lado do texto, com quatro cartões:
  - **Partida:** escolher uma das últimas; mostra mapa, agente, placar de abates, resultado, HS e RR. Tocar abre a partida.
  - **Meus números:** K/D, HS, vitórias e elo da semana.
  - **Maestria:** um agente e o nível dele.
  - **Loja:** uma skin da loja de hoje, com preço. Tocar abre a skin.
- Botão **Compartilhar** também na tela da partida, na loja e na maestria.
- Linhas automáticas pequenas, como no Clash: "Fulano entrou", "Fulano saiu".
- Tocar no nome abre o perfil da pessoa na galera.
- Segurar a própria mensagem: Apagar. Quem criou a galera apaga qualquer uma; na principal, quem administra.

## Caminhos para a mensagem chegar
1. **O app pergunta ao site a cada 4 s com o chat aberto (escolhido):** usa o que já existe, e a segurança fica toda no servidor. Custo: até 4 s de espera.
2. Conexão sempre aberta (Supabase Realtime): na hora, mas o app passaria a falar direto com o banco, que hoje é fechado; exige refazer as permissões.
3. Só notificação do Google: simples, mas atrasa ou falha com economia de bateria; não serve como única entrega.

Com o chat parado por 2 minutos, pergunta a cada 15 s; fora da tela, não pergunta. Conferir o limite do plano gratuito da Vercel antes de publicar.

## Notificação
- "Mensagem nova na sua galera", sem nome nem texto (ela passa pelo Google, como nas outras).
- No máximo uma a cada 15 minutos por galera, e nenhuma nova até a pessoa abrir o chat. Sai em até 1 minuto (o bot envia).
- **Silenciar** no ⋮ de cada galera.

## Dados
- `galera_mensagens`: id crescente, galera (vazia = principal), conta, tipo (texto, partida, numeros, maestria, loja, sistema), texto, cartao, criada_em, apagada_em. Apagar limpa o conteúdo.
- `galera_leituras`: conta, galera, última lida, silenciada, última notificação.
- Guardam-se 30 dias; o bot limpa as mais antigas.
- Conta ou galera apagada leva junto as mensagens.

## Servidor
- Uma rota nova, `chat`, com as ações ler (depois de um id, ou antes, para rolar), enviar, apagar, marcar como lida e silenciar. `estado` devolve quantas não lidas em cada galera.
- **O cartão é montado no servidor.** O app manda só qual partida ou qual skin; o servidor confere em `partida_conta` e `historico_loja` que é da pessoa. Assim ninguém inventa um 40/5.
- Exceção: a maestria não fica no nosso banco. O nível vem do celular; o servidor só confere se agente e nível existem. Um app adulterado poderia mentir.

## Regras de segurança
- Todo pedido confere no servidor se a pessoa está naquela galera agora. Quem sai ou é removido perde o acesso na hora.
- No máximo 10 mensagens a cada 30 s por pessoa.
- Texto é sempre tratado como texto; link não vira botão. Caracteres invisíveis são recusados.
- O conteúdo não aparece em registros do servidor nem na notificação.
- O texto não é cifrado de ponta a ponta: quem tem acesso ao banco (Matheus e Wallaf) consegue ler. O app avisa isso na primeira vez que a pessoa abre o chat.
- Auditoria de segurança antes de publicar.

## Casos que precisam de teste
- Duas pessoas enviam juntas: as duas aparecem, na mesma ordem para todos, sem repetir.
- Internet cai ao enviar: a mensagem fica marcada "não enviada", com tentar de novo, e não sai duplicada.
- Removido com o chat aberto: volta para o ranking, sem travar.
- Compartilhar partida que o bot ainda não buscou: mensagem clara, não cartão vazio.
- Mensagem apagada some para quem já estava com o chat aberto.
- Pessoa em duas galeras: a mensagem de uma nunca aparece na outra.
- App antigo continua igual.

## Partes
1. **Conversa no app:** texto, não lidas, apagar, entrou/saiu, notificação e silenciar.
2. **Cartões no app:** partida, números, maestria e loja, com os botões Compartilhar.
3. **Site:** ler e escrever no chat, com os cartões.

Cada parte é publicada sozinha e já serve sem a seguinte.

## Fora
Foto, áudio, figurinha, resposta, reação, "digitando", quem leu, conversa particular, e levar o chat ao grupo do WhatsApp ou o contrário.

## Decisões minhas, para conferir
- 300 letras, 30 dias guardados, uma notificação a cada 15 minutos.
- Quem entra vê as mensagens dos últimos 30 dias, inclusive as de antes dele.
- Compartilhar é sempre a pessoa que escolhe; nada vai sozinho para o chat.
