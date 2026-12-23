# Galeras próprias — desenho

**Por quê:** o app vai ser compartilhado com muita gente, mas a Galera (e o grupo do WhatsApp) é só dos íntimos do Matheus e do Wallaf. Quem fica de fora encontra a aba fechada. Com uma galera própria, essa pessoa tem motivo para usar a aba e chamar os amigos dela.

## Decidido com o Matheus (23/12/2026)
- Cada pessoa pode criar a própria galera com quem já entrou no HavenHub.
- Convite que a pessoa aceita, em vez de ser adicionada direto.
- A Galera do Matheus e do Wallaf não muda: só os dois aprovam (⋮ > Solicitações), e só ela vai para o WhatsApp.

## Caminhos considerados
1. **Tabelas novas, e a galera principal continua em `contas.ativo` (escolhido):** nada do que já funciona muda; app antigo segue funcionando. Custo: o código trata "principal" como um caso à parte.
2. Passar tudo para o modelo novo, com a principal virando uma linha comum: mais uniforme, mas mexe no envio do WhatsApp, no login do site e na administração de uma vez. Risco alto sem ganho para quem usa.
3. Uma coluna `galera` em cada conta: o mais simples, mas cada pessoa só poderia estar em uma, e o Matheus não poderia estar na dele e na de um amigo.

## Como funciona (parte 1, no app)
**Sem galera nenhuma**, a aba mostra três opções:
- **Criar minha galera:** pede um nome (3 a 24 letras). Quem cria é o dono.
- **Tenho um convite:** digitar o código.
- **Pedir para entrar na do HavenHub:** o botão de hoje, com as mesmas regras.

**Com galera**, a aba é o ranking de hoje (pódio, semana, ato, modos, Hall da fama, perfil do membro, comparar). O nome fica no topo; quem está em mais de uma toca nele para trocar, e o app lembra a última.

**Convidar:** ⋮ > Convidar abre o compartilhar do celular com um link e o código de 8 letras. O link abre uma página do site com o nome da galera, o código, "Abrir no app" e "Baixar o app".

**Aceitar:** antes de entrar, o app mostra o nome da galera, o nick de quem criou e o aviso: "Todos desta galera vão ver a sua loja do dia, o seu elo e as suas partidas". Só entra quem toca em Entrar.

**Menu ⋮:** dono: Convidar, Trocar o código, Remover alguém, Apagar a galera. Membro: Sair. Na principal: o Solicitações de hoje, só para quem administra. Remover e Apagar pedem confirmação.

**Limites:** 10 pessoas por galera, 2 galeras criadas por conta, participar de até 5. A principal não conta e não tem limite.

## Dados
- `galeras`: id, nome, dona (conta), codigo (único), criada_em. Conta apagada leva junto as galeras dela.
- `galera_membros`: galera, conta, entrou_em; um par só aparece uma vez. O dono também é membro.
- `contas.coletada_em`: última tentativa do bot de buscar os dados sem enviar ao grupo.
- Entrar e criar passam por função no banco, que confere os limites e grava num passo só: dois convites aceitos ao mesmo tempo não passam de 10.

## Servidor
- `estado` passa a devolver a lista de galeras da pessoa (id, nome, dono ou não). O código só vai para o dono.
- `grupo` e `partidas-membro` ganham `galera` opcional. Sem ela, é a principal, como hoje.
- Uma rota nova, `galera`, com as ações criar, ver convite, entrar, sair, remover, trocar código e apagar.

## Bot
- A rodada das 21h01 da principal e o envio ao WhatsApp **não mudam**.
- **Coleta silenciosa**, tarefa separada, a cada 10 minutos, até 10 contas por vez: contas que estão em alguma galera, não estão na principal e ainda não têm os dados da loja atual. Grava loja, elo e partidas, sem mandar nada ao WhatsApp. Quem acabou de entrar é buscado primeiro, então os dados aparecem em até uns 10 minutos.
- Antes das 21h a loja da Riot ainda é a do dia anterior, e é nessa data que ela é gravada.
- Login vencido: para de tentar, marca "login expirou" e manda a notificação para a pessoa entrar de novo (hoje o bot só notifica quem está na principal: passa a incluir quem está em alguma galera). Outro erro: tenta de novo depois de 1 hora.
- Usa trava própria: a coleta não atrasa a loja do grupo nem os avisos de pedido. Pula a vez se a rodada das 21h01 estiver rodando.
- Medido no servidor em 22 e 23/12: 5 contas em 51 s e 65 s com imagens e WhatsApp; só a coleta de partidas dá de 2 a 4 s por conta. Com 10 a cada 10 minutos, 100 pessoas levam cerca de 1h40 para virar a loja depois das 21h. A primeira busca de cada pessoa é mais lenta, porque lê até 60 partidas antigas de uma vez.

## Regras de segurança
- Todo pedido confere no servidor se quem pede é da galera; para ver as partidas de alguém, os dois têm de estar na mesma galera. Não vale só esconder no app.
- Ser dono de uma galera não dá acesso à principal, ao WhatsApp, ao Avisar atualização nem à administração do site.
- Código aleatório de 8 letras; no máximo 10 tentativas a cada 10 minutos por conta. A página do convite no site é aberta, então limita as tentativas por conexão. Trocar o código mata o antigo.
- Quem sai ou é removido some do ranking e perde o acesso na hora. Quem foi removido só volta com um código que ainda valha: por isso, ao remover, o código é trocado junto.
- A página do convite mostra só o nome da galera e o código, nunca membros nem dados. Nome é sempre tratado como texto.
- Auditoria de segurança antes de publicar.

## Casos que precisam de teste
- Código errado, antigo, da própria galera ou de galera cheia: mensagem clara, sem entrar duas vezes.
- Pessoa em duas galeras, sai de uma: continua vendo só a outra.
- Dono apaga a galera com alguém olhando: o app volta para outra galera ou para a tela inicial, sem travar.
- Membro novo ainda sem dados: aparece com "buscando os dados", não com zeros.
- Pessoa aceita na principal que também tem galera própria: é buscada uma vez só, e a loja vai ao WhatsApp uma vez só.
- App antigo (1.15.1): continua funcionando igual.

## Partes
1. **App:** tudo acima, com a página do convite no site.
2. **Site e extras:** trocar de galera no site; passar a galera para outra pessoa; notificação quando alguém entra.

## Fora
Grupo de WhatsApp para as outras galeras; galera pública ou busca por galeras; convidar pesquisando nick (pode ser repetido); conversa dentro do app.

## Decisões minhas, para conferir
- Os números dos limites (10, 2 e 5).
- O dono não pode sair, só apagar, até a parte 2 trazer "passar para outra pessoa".
- Matheus e Wallaf não veem as galeras dos outros.
- Site fica para a parte 2: hoje quem não está na principal entra nele como visita, sem conta ligada.

## Parte 2 (decisões)

- **Site:** entra com conta quem está na principal ou em alguma galera própria (antes, só na principal); os demais continuam como visita. A galera aberta vai no endereço (`?g=`), e o servidor confere em toda página que a pessoa está nela. Criar, convidar e administrar continuam só no app.
- **Aliados (Perfil no site):** junta as galeras da pessoa, nunca a principal para quem não está nela.
- **Passar a galera:** quem criou escolhe um membro; vale o limite de 2 por pessoa. Quem passou continua como membro e pode sair.
- **Aviso de quem entrou:** só para quem criou, sem nome nem código na mensagem (ela passa pelo Google): "Alguém entrou na sua galera". Sai em até 1 minuto.
