# Bot da Loja do Valorant

Todo dia às 21:05 (Brasília) manda no grupo do WhatsApp uma imagem por conta com as 4 skins da loja diária (grade 2x2), com a lista em texto na legenda. A loja semanal de acessórios (em Créditos do Reino) também vai numa imagem, só quando muda; o botão "Enviar loja agora" do painel manda sempre.

## Como pegar o cookie `ssid` (cada pessoa faz na própria conta)

1. Abra no navegador (Chrome/Edge) este link e faça login na Riot:
   https://auth.riotgames.com/authorize?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in&client_id=play-valorant-web-prod&response_type=token%20id_token&nonce=1&scope=account%20openid
   Marque **"Manter conectado"**.
2. Depois do login, abra de novo `https://auth.riotgames.com` e aperte **F12**.
3. Vá em **Application** (ou "Aplicativo") → **Cookies** → `https://auth.riotgames.com`.
4. Copie o **valor** do cookie `ssid` (um texto longo começando com `ey...`).
5. Cole no painel de contas (https://painel-valorant.vercel.app), no campo do cookie da sua conta.

> O `ssid` dá acesso à sua conta Riot. Não mande em chat/grupo; cole só no painel.

## Configuração (no servidor, em `/home/ubuntu/botValorant`)

- `.env` — copie de `.env.example` e preencha `WUZAPI_TOKEN`, `GRUPO_ID`, `SUPABASE_URL` e `SUPABASE_KEY`.
- As contas ficam no Supabase e são gerenciadas pelo painel (https://painel-valorant.vercel.app). Para migrar uma única vez o `contas.json` antigo: `.venv/bin/python -m valorant_bot.migrar`.

## Quando o login expirar

O bot avisa no grupo ("⚠️ O login de ... expirou. Troque o cookie dessa conta no painel", com o link se `PAINEL_URL` estiver definida). Repita o passo a passo acima e troque o cookie da conta no painel.

## Comandos úteis (no servidor)

```bash
cd ~/botValorant
.venv/bin/python -m valorant_bot   # rodar agora, à mão
tail -n 50 bot.log                 # ver o que aconteceu nas últimas execuções
crontab -l                         # ver o agendamento
```

## Desenvolvimento

```bash
python -m venv .venv
.venv/bin/pip install -r requirements-dev.txt   # Windows: .venv\Scripts\pip
.venv/bin/python -m pytest -q
```
