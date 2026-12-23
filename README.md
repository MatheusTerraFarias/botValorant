# Bot da Loja do Valorant

Todo dia às 21:05 (Brasília) manda no grupo do WhatsApp uma imagem por conta com as 4 skins da loja diária (grade 2x2), com a lista em texto na legenda. A loja semanal de acessórios (em Créditos do Reino) também vai numa imagem, só quando muda; o botão "Enviar loja agora" do painel manda sempre.

## Como pegar o cookie `ssid` (cada pessoa faz na própria conta)

1. Abra no navegador (Chrome/Edge) este link e faça login na Riot:
   https://auth.riotgames.com/authorize?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in&client_id=play-valorant-web-prod&response_type=token%20id_token&nonce=1&scope=account%20openid
   Marque **"Manter conectado"**.
2. Depois do login, abra de novo `https://auth.riotgames.com` e aperte **F12**.
3. Vá em **Application** (ou "Aplicativo") → **Cookies** → `https://auth.riotgames.com`.
4. Copie o **valor** do cookie `ssid` (um texto longo começando com `ey...`).
5. Cole no painel de contas (https://havenhubb.vercel.app/admin), no campo do cookie da sua conta.

> O `ssid` dá acesso à sua conta Riot. Não mande em chat/grupo; cole só no painel.

## Configuração (no servidor, em `/home/ubuntu/botValorant`)

- `.env` — copie de `.env.example` e preencha `WUZAPI_TOKEN`, `GRUPO_ID`, `SUPABASE_URL` e `SUPABASE_KEY`.
- As contas ficam no Supabase e são gerenciadas pelo painel (https://havenhubb.vercel.app/admin). Para migrar uma única vez o `contas.json` antigo: `.venv/bin/python -m valorant_bot.migrar`.

## Quando o login expirar

O bot avisa no grupo e manda uma notificação para o celular do dono da conta. A pessoa abre o app HavenHub e entra de novo na Riot. Quem não usa o app: repita o passo a passo acima e troque o cookie da conta no painel.

## App de celular ("HavenHub")

App Android (pasta `app-android/`) em que cada pessoa vê a própria loja no celular. O login da Riot é feito dentro do app. Se o bot perder o login, o app mostra uma faixa vermelha; entrar de novo pelo app já atualiza o cookie no painel.

**Como gerar um convite (no painel):**

1. Abra o painel (https://havenhubb.vercel.app/admin) e vá até **Convites**.
2. Escolha **Conta nova** (digite o nome) ou **Conta existente** (escolha a conta) e clique em **Gerar convite**.
3. Mande o código e o APK para a pessoa. O código vale 7 dias e só pode ser usado uma vez.
4. No app, a pessoa digita o código e entra com e-mail e senha da Riot (login pelo Google/Apple não funciona).

**Como gerar o APK (no PC, Windows):**

```bat
cd app-android
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
gradlew.bat :app:assembleRelease
```

O APK sai em `app-android/app/build/outputs/apk/release/app-release.apk`. Para instalar, mande o arquivo para o celular e permita "instalar apps desconhecidos".

**Chave de assinatura — FAÇA BACKUP:**

- A chave fica em `%USERPROFILE%\lojavava-assinatura.jks` (fora do repositório) e a senha dela em `app-android/keystore.properties` (fora do git).
- Guarde **os dois arquivos juntos** num lugar seguro (pendrive, nuvem particular). Sem eles não dá para publicar atualizações: o Android recusa instalar por cima um APK assinado com outra chave, e cada pessoa teria que desinstalar e conectar de novo.
- Nunca mande esses arquivos para ninguém nem coloque no git.
- Sem o `keystore.properties`, o build de release sai sem assinatura (serve só para desenvolvimento).

**Como publicar uma atualização (o app avisa sozinho):**

1. Em `app-android/app/build.gradle.kts`, aumente `versionCode` (ex.: 2 → 3) e mude `versionName` (ex.: "1.1" → "1.2").
2. No Git Bash: `cd app-android && ./publicar.sh`. O script gera o APK de release e sobe `vitrine.apk` e `versao.json` para o bucket público `app` do Supabase (usa `../supabase.env`; só mostra os códigos HTTP).
3. Na próxima vez que a pessoa abrir o app, aparece a faixa "Atualização disponível"; ela toca, o app baixa o APK e abre o instalador do Android (na primeira vez o Android pede para permitir que o HavenHub instale apps).

Quem ainda está na versão 1.0 (sem essa faixa) precisa receber a 1.1 pelo jeito antigo, uma única vez.

Testes do app: `cd app-android && gradlew.bat :app:testDebugUnitTest`.

## Comandos úteis (no servidor)

```bash
cd ~/botValorant
.venv/bin/python -m valorant_bot   # rodar agora, à mão
tail -n 50 bot.log                 # ver o que aconteceu nas últimas execuções
crontab -l                         # ver o agendamento
.venv/bin/python -m valorant_bot.resumo   # mandar o resumo semanal agora, à mão
```

## Resumo semanal

A cada 10 minutos o bot busca, sem mandar nada ao grupo, a loja, o elo e as partidas de quem está em alguma galera própria e fora da principal. Espera até 50 s pela trava do bot (os pedidos usam a mesma a cada minuto) e pula a vez se a rodada das 21h01 ainda estiver rodando:

```cron
3-59/10 * * * * cd /home/ubuntu/botValorant && flock -w 50 /tmp/botvalorant.lock true && flock -n /tmp/botvalorant-coleta.lock .venv/bin/python -m valorant_bot.coleta >> coleta.log 2>&1
```

Todo domingo às 21h10 (Brasília) o bot manda no grupo uma imagem com os destaques da semana (segunda 00h → domingo): quem mais jogou, maior HS% e maior K/D (mínimo 3 partidas), quem mais subiu de RR (competitivas) e o ranking de elo. Semana sem partidas → "Ninguém jogou essa semana 😴". Linha do `crontab -e` (o servidor está em UTC; segunda 00h10 UTC = domingo 21h10 Brasília):

```cron
10 0 * * 1 cd /home/ubuntu/botValorant && flock -w 900 /tmp/botvalorant.lock .venv/bin/python -m valorant_bot.resumo >> resumo.log 2>&1
```

## Desenvolvimento

```bash
python -m venv .venv
.venv/bin/pip install -r requirements-dev.txt   # Windows: .venv\Scripts\pip
.venv/bin/python -m pytest -q
```
