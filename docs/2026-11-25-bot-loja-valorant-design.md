# Bot da Loja do Valorant — design curto

## Por quê
Ver todo dia as skins da loja diária de duas contas (a minha e a do meu irmão) sem abrir o jogo.

## O que faz
- Todo dia às **00:05 UTC (21:05 de Brasília)**, logo depois que a loja vira.
- Para cada conta: busca as 4 skins da loja diária.
- Manda num **grupo do WhatsApp** com os dois: um cabeçalho por conta ("🛒 Loja do Matheus") e as 4 skins com **foto, nome e preço em VP**.
- Se o login de uma conta expirar, manda um aviso no grupo explicando como renovar.

## Não faz (por enquanto)
- Mercado noturno, bundles, alertas de skin específica, comandos no WhatsApp.

## Como
- **Linguagem:** Python 3.10 (já instalado no servidor), só a biblioteca `requests`.
- **Onde roda:** no servidor Oracle (129.148.17.16), o mesmo do Wuzapi, disparado pelo `cron`.
- **WhatsApp:** Wuzapi já existente, usuário "Bot - Vava". Envio por `POST /chat/send/image` para o ID do grupo.
- **Loja:** API não oficial da Riot (a mesma do jogo). Região BR → shard `na`.
  Nomes e fotos das skins vêm de valorant-api.com, em português.
- **Login na Riot:** sem senha. Cada um faz login uma vez no navegador e copia o cookie `ssid`
  de auth.riotgames.com. O bot usa esse cookie para gerar o acesso de cada dia e guarda o cookie
  renovado. Ele dura semanas; quando expirar, o bot avisa no grupo.
- **Configuração:** arquivo `.env` (endereço e token do Wuzapi, ID do grupo) e `contas.json`
  (nome + cookie de cada conta), ambos fora do código e só no servidor.

## Abordagens consideradas
- whatsapp-web.js / CallMeBot / API oficial da Meta — descartadas: o Wuzapi já existe e manda imagens.
- Rodar no PC com Agendador do Windows — descartado: o servidor fica ligado 24h.

## Riscos
- API não oficial: pode quebrar se a Riot mudar algo, e é zona cinzenta nos termos de uso.
- Servidor tem pouca memória (~1 GB); o bot é leve e roda só alguns segundos por dia.
