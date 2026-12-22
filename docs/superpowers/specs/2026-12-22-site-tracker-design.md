# HavenHub no site (tipo tracker) — desenho

**Por quê:** o site virou só uma tela de administração sem uso. O Matheus quer ver nele tudo o que há no app, entrando com a conta Riot, "como se fosse o tracker, mas do nosso aplicativo".

## Decidido com o Matheus (22/12/2026)
- Login: **QR code pelo app** (escolha dele). Pedir a senha da Riot no site está fora.
- Desenho aprovado: Perfil como início; Loja; Coleção; Galera; Miras e Pixels. Só quem entrou vê. Administração em endereço separado. Widgets e notificações só no celular. Auditoria de segurança antes de publicar.
- Entrega em 3 partes: (1) login + Perfil, (2) Loja + Coleção, (3) Galera + Miras/Pixels. Este documento detalha a parte 1.

## Caminhos considerados
1. **QR code pelo app (escolhido):** o app já provou a conta Riot; o site só recebe a aprovação. Exige o app e uma atualização dele.
2. Colar o link da Riot: não exige o app, mas é chato, ensina a colar segredo e vale ~1 h para quem não está no servidor.

## Parte 1
**Entrar (`/entrar`):** QR code + o mesmo código de 8 letras embaixo, válido por 3 minutos, com botão para gerar outro. No app: Configurações › Entrar no site › ler o QR (ou digitar) › confirmar um aviso ("só confirme se VOCÊ abriu o site agora"). O site entra sozinho em até 2 s. Sessão de 30 dias, com botão Sair.

**Perfil (`/`):** nick, card e elo com RR; semana e ato; gráfico de RR; abas Partidas, Agentes, Mapas, Armas, Funções, Aliados, Temporada e Maestria; filtro por modo. **Placar (`/partida/[id]`):** dois times, K/D/A, ACS, HS% e rounds.

**Mesmos números do app:** as contas são portadas de `Partidas.kt`, `Estatisticas.kt`, `Agregacoes.kt`, `Elo.kt` e `Maestria.kt`. A Temporada busca na Riot as partidas que o servidor não tem, em lotes, com progresso.

**Administração:** a tela atual vai para `/admin` (senha em `/admin/login`), sem mudar o que faz. `/api/app/*` não muda para o app atual.

## Regras de segurança
- `ssid`, tokens da Riot e a chave do Supabase nunca saem do servidor nem entram em log.
- O navegador recebe só um segredo aleatório em cookie `httpOnly`, `secure`, `sameSite=lax`; o banco guarda o hash.
- O código do QR não é o segredo do navegador, vale uma vez e expira.
- Conta removida ou inativa perde o acesso na hora.
- O site só lê o `ssid` do banco; quem renova continua sendo o bot e o app.

## Fora desta parte
Loja, Coleção, Galera, Miras/Pixels, entrar sem o app, mudar qualquer regra do bot.
