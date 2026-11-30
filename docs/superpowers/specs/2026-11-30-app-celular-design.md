# App de celular (Android) — Design

## Por quê
Hoje, para uma conta entrar no bot, alguém precisa copiar o cookie `ssid` da Riot na mão e o Matheus cola no painel. É chato e técnico demais para os amigos. A ideia é um app Android: a pessoa faz login na **página real da Riot** dentro do app, o app pega o cookie sozinho e a conta passa a ir para o grupo do WhatsApp. Além disso, a pessoa pode abrir o app quando quiser para ver a **própria loja** (como apps tipo SpikeHub). O envio diário no grupo continua exatamente como está.

## Metas
- Conectar uma conta ao bot sem copiar cookie: código de convite + login da Riot dentro do app.
- Ver a própria loja no app: loja diária (4 skins), mercado noturno quando aberto, loja de acessórios — com foto, nome, preço e tempo restante.
- Reconectar sozinho: se o login expirar (no app ou no bot), a pessoa entra de novo na Riot pelo app e o bot é atualizado.
- Matheus gera e gerencia os convites no painel.

## Não-metas
- iPhone, Play Store, atualização automática do app (versões novas são reenviadas pelo WhatsApp).
- Notificações no celular.
- Ver a loja de outras pessoas, comprar skins, mais de uma conta por celular.
- Contas de fora do servidor BR/NA (o app usa o shard `na`, igual ao bot).

## Anti-metas (seria fracasso mesmo funcionando)
- O app conter a chave do Supabase, a senha do painel ou qualquer segredo do servidor.
- O app ver ou guardar a **senha** da Riot: a pessoa digita só na página da Riot; o app não injeta script nela.
- `ssid` ou chaves aparecerem em log (app, painel ou bot).
- Qualquer pessoa sem convite conseguir colocar conta no grupo.

## Restrições
- Android nativo, Kotlin (escolha do Matheus). Build local com o Android Studio/SDK e Java já instalados no PC dele. APK assinado com chave gerada localmente, guardada fora do repositório (com cópia de segurança — sem ela não dá para lançar atualização instalável por cima).
- Login Google/Apple dentro da página da Riot provavelmente não funciona em WebView; só e-mail/senha Riot é suportado. O app avisa isso na tela de login.
- O painel (Next.js na Vercel) é o único servidor que o app conhece. Bot Python e Supabase não mudam de papel.

## Abordagens consideradas
1. **Kotlin nativo (escolhida).** Usa só o que já está instalado; `CookieManager` do Android lê o cookie `ssid` (inclusive HttpOnly) depois do login; app pequeno. Só Android — ninguém da turma usa iPhone.
2. React Native/Expo: abriria porta para iPhone, mas exige bibliotecas de terceiros para ler cookie, mais instalação, e iPhone fora da App Store exige conta Apple paga.
3. Flutter: mesmo trade-off do React Native, com instalação do SDK inteiro, sem ganho aqui.

Busca da loja: o app consulta a Riot **direto do celular** com o `ssid` guardado nele (como os apps do gênero), em vez de pedir ao servidor. Fica rápido e não depende do servidor. (Proposta do Claude, aceita.)

Controle de entrada: **código de convite** (escolha do Matheus), não aprovação posterior.

## Como funciona

### Convites (painel)
- Nova seção "Convites" no painel (protegida pela senha, como o resto). Ao gerar, o Matheus escolhe (decisão dele):
  - **Conta nova**: digita o **nome** (o que vai aparecer no grupo, ex. "Pedro").
  - **Conta que já existe**: escolhe da lista de contas. O app "assume" essa conta em vez de criar outra — serve para quem já está no bot (Matheus, Wallaf, Pedro) e para quem trocou de celular/reinstalou o app.
  - Botão "Gerar convite" → mostra o código.
- Código: 8 caracteres de um alfabeto sem ambiguidades (sem 0/O, 1/I/L), ex. `K7P2-QX9M`. Vale **uma vez** e **expira em 7 dias**.
- Lista de convites pendentes (nome, código, validade) com botão de apagar. Convites usados ou vencidos somem da lista.

### Ponto de entrada do app (painel, rotas de API públicas)
- `POST /api/app/conectar` `{codigo, ssid}`: valida o convite (existe, não usado, não vencido) e marca como usado com PATCH condicional (`usado_em=is.null`, `expira_em=gt.agora`) — só segue quem conseguiu marcar, então um código nunca vale duas vezes. Gera uma **chave do app** aleatória (32 bytes) e guarda só o hash (SHA-256).
  - Convite de **conta nova**: insere a conta (`nome` do convite, `ssid`, `status='novo'`, `chave_app_hash`) e grava `conta_id` no convite.
  - Convite de **conta existente**: atualiza essa conta (`ssid`, `status='novo'`, `status_msg=null`, `chave_app_hash` novo). A chave antiga deixa de valer — o celular antigo, se houver, cai para a tela de convite. `ativo` não muda. Se a conta foi apagada nesse meio tempo → erro de convite.
  - Devolve `{nome, chave}`.
- `POST /api/app/atualizar` `{chave, ssid}`: acha a conta pelo hash da chave; troca o `ssid` e volta `status='novo'`, `status_msg=null`; se a conta tinha sido desativada no painel, **continua desativada**. Devolve `{nome}`. Se a conta foi apagada no painel → 404, e o app volta para a tela de convite.
- `POST /api/app/estado` `{chave}`: devolve `{nome, status, ativo}` da conta (404 se a chave não vale mais). O app chama ao abrir; se `status='expirado'`, mostra o aviso "O bot perdeu seu login — entre de novo" com botão que leva ao login da Riot e depois a `/atualizar`. (Decisão do Claude, para cumprir a meta de reconexão quando quem perde o login é o bot.)
- Respostas de erro genéricas (não dizer se o código existe mas venceu vs. não existe). `ssid` normalizado com o `normalizarSsid` existente. Nada de `ssid`/chave em log.
- O painel **não** testa o `ssid` contra a Riot (o IP da Vercel pode ser bloqueado); quem testa é o app, antes de mandar.

### Banco (Supabase)
- Tabela `convites`: `codigo text pk`, `nome text not null`, `criado_em timestamptz default now()`, `expira_em timestamptz not null`, `usado_em timestamptz`, `conta_id uuid references contas(id) on delete cascade` (preenchido na criação quando o convite é para conta existente; preenchido no uso quando é conta nova). RLS ligado, sem políticas, grant só ao service_role (igual às outras).
- `contas` ganha `chave_app_hash text unique` (nulo para contas cadastradas à mão).
- SQL entra em `painel/supabase.sql`; o Matheus roda no Supabase antes do deploy.

### App
Telas:
1. **Convite** (primeira abertura): campo do código → "Continuar". Ainda não chama o painel; só guarda o código e vai para o login.
2. **Login Riot**: WebView abre a mesma URL de autorização que o bot usa (`auth.riotgames.com/authorize?...redirect_uri=https://playvalorant.com/opt_in...`), com cookies limpos antes. Aviso no topo: "Entre com e-mail e senha da Riot (login pelo Google/Apple não funciona aqui)". Quando a WebView for redirecionada para `playvalorant.com/opt_in#access_token=...`, o app intercepta, lê o `ssid` de `https://auth.riotgames.com` no `CookieManager`, testa buscando a loja e então chama `/api/app/conectar` (primeira vez) ou `/api/app/atualizar` (reconexão). Erro de convite → volta à tela 1 com mensagem.
3. **Loja**: título "Loja de {nome}". Seções: Loja diária (4 skins, contador até a virada), Mercado noturno (só se aberto: preço antigo riscado, novo, % desconto, "até dd/mm"), Acessórios (tipo, nome, preço em Créditos do Reino; card mostra arte em pé e banner). Puxar para baixo atualiza. Menu: "Entrar de novo na Riot" e "Desconectar deste celular" (só apaga os dados locais; a conta continua no bot).

Riot no app: mesma sequência do `valorant_bot/riot.py` (reauth com cookie `ssid` → entitlements → userinfo → versão em valorant-api.com → `pd.na.a.pvp.net/store/v3/storefront/{puuid}`), e mesmo parse de `valorant_bot/skins.py` (ids de moeda VP/KC, tipos de acessório). Nomes/imagens dos catálogos pt-BR de valorant-api.com, guardados em cache por 1 dia. Se o reauth vier sem `access_token` → "Seu login expirou" com botão para entrar de novo (tela 2, depois `/atualizar`). Ao conectar/reconectar, o app manda ao painel o `ssid` mais novo que tiver (o devolvido pelo teste). Depois disso, celular e bot renovam cada um a sua cópia; se a Riot devolver um `ssid` renovado ao app, ele guarda localmente e não manda ao painel. (Decisão do Claude: pelo que se sabe, cópias da mesma sessão Riot convivem; se não convivessem, o aviso de `/estado` ou o "login expirou" do próprio app mostram na hora, e a reconexão resolve.)

Guardado no celular (armazenamento criptografado do Android): `ssid`, chave do app, nome, URL do painel fixa no build.

## Deixado para quem constrói
- Bibliotecas (sugestão: Jetpack Compose, OkHttp, kotlinx.serialization, Coil), estrutura do projeto Android, visual (seguir as cores do bot: fundo azul-escuro, vermelho Valorant), nome e ícone do app (não usar logo da Riot).
- Onde ficam o projeto (`app-android/` no repo) e a chave de assinatura (fora do repo, caminho documentado no README).
- Testes: unitários para parse da loja e para as rotas do painel; o fluxo de login na WebView é testado à mão no celular do Matheus.
