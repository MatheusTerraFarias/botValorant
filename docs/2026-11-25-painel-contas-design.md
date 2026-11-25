# Painel de contas — design curto

## Por quê
Adicionar/trocar contas do bot sem mexer em arquivo no servidor. Só o Matheus usa.

## O que faz
- Site na **Vercel** (HTTPS), protegido por **uma senha** (variável de ambiente na Vercel).
- Lista as contas: nome, ativo/pausado, estado do login (✅ ok / ⚠️ expirado / ❌ erro), último envio.
- Ações: **adicionar** (nome + cookie ssid), **trocar cookie**, **pausar/ativar**, **remover**.
- O cookie nunca é mostrado de volta depois de salvo.

## Não faz
- Login para outras pessoas, convites, histórico de lojas, mudar horário/grupo pelo site.

## Como
- **Banco:** Supabase numa **conta nova do Matheus** (projeto só do bot). Tabela `contas`
  (`id`, `nome`, `ssid`, `ativo`, `status`, `status_msg`, `ultimo_envio`, `criado_em`).
  RLS ligado sem políticas: só a chave `service_role` acessa (usada no servidor da Vercel e no bot).
  O SQL fica em `painel/supabase.sql`; o Matheus roda no SQL Editor.
- **Site:** Next.js (App Router) na pasta `painel/` do mesmo repositório. Tudo no servidor
  (Server Actions); o navegador nunca recebe a chave do Supabase nem os cookies.
  Login: compara a senha com `PAINEL_SENHA` e grava um cookie de sessão assinado (HMAC com `PAINEL_SEGREDO`), httpOnly, 30 dias.
- **Bot:** troca o `contas.json` por leitura do Supabase (REST via `requests`, sem dependência nova):
  lê contas `ativo = true`, e grava de volta `ssid` renovado, `status`, `status_msg`, `ultimo_envio`.
  Variáveis novas no `.env` do servidor: `SUPABASE_URL`, `SUPABASE_KEY`.
- **Migração:** as 2 contas atuais do `contas.json` são inseridas no banco uma vez.
- **Deploy:** projeto novo na Vercel apontando para `painel/`; variáveis `SUPABASE_URL`,
  `SUPABASE_KEY`, `PAINEL_SENHA`, `PAINEL_SEGREDO` configuradas pelo Matheus no painel da Vercel.

## Abordagens consideradas
- Redis (Upstash) pela Vercel — menos prático para estado/listagem.
- API no servidor Oracle — descartada: só HTTP, o cookie trafegaria sem criptografia.
- Esquema dentro de um projeto Supabase existente — o Matheus preferiu conta nova.

## Riscos
- O banco guarda cookies que dão acesso às contas Riot: a chave `service_role` não pode vazar
  (nunca no navegador, nunca no git).
- Senha única sem limite de tentativas: aceitável para uso pessoal; usar senha longa.
