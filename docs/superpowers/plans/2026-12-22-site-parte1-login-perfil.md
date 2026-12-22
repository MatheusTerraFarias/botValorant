# Site parte 1: login por QR code e Perfil — plano

> Execução: na própria sessão (superpowers:executing-plans), com testes primeiro.

**Goal:** entrar no site pelo app e ver o Perfil com os mesmos números do app.
**Architecture:** páginas do Next renderizadas no servidor; a linha de `sessoes_site` nasce como pedido de login e vira sessão quando o app aprova. Contas puras em TypeScript, portadas do Kotlin.
**Tech Stack:** Next 15, React 19, Supabase REST, vitest; Kotlin/Compose. Dependências novas: `qrcode` (site) e `play-services-code-scanner` (app, sem permissão de câmera).
**Spec:** docs/superpowers/specs/2026-12-22-site-tracker-design.md

## Global Constraints
- Segredos nunca em log, URL ou resposta. Textos em pt-BR. `/api/app/*` existente não muda.
- Código de 8 letras, 3 min; sessão 30 dias; cookie `conta_site`.

## Review Focus
- Código vencido ou já usado → "código vencido", sem criar sessão (Task 1).
- Conta inativa/removida com cookie válido → volta para `/entrar` (Task 1).
- `ssid` vencido → Perfil mostra o que o servidor tem e avisa para entrar no app (Task 3).
- Histórico da Riot responde 400 além do fim → para e fica com o que veio (Task 3).
- Partida sem rounds/sem time (Mata-mata) → sem placar "0–0" e sem divisão por zero (Task 2).

### Task 1: sessão e aprovação
Arquivos: `painel/supabase.sql` (tabela `sessoes_site`: `hash` pk, `codigo` unique null, `conta_id` fk cascade null, `expira_em`), `painel/lib/sessao-site.ts`, `lib/app-api.ts` (`loginSite`), rotas `api/app/login-site`, `api/site/login`. Testes `lib/sessao-site.test.ts`.
Produz: `criarPedido(): {segredo, codigo}`, `aprovar(codigo, contaId): boolean`, `contaDaSessao(segredo): ContaSite | null`, `encerrar(segredo)`.
- [ ] testes → falham → código → passam

### Task 2: contas puras
`painel/lib/perfil/partidas.ts`, `agregacoes.ts`, `elo.ts`, `maestria.ts` + testes com os mesmos casos dos testes Kotlin.
- [ ] testes → falham → código → passam

### Task 3: Riot e catálogo no servidor
`painel/lib/riot-cliente.ts` (`abrirSessao`, `get`, `nomes`; token em memória 45 min; reabre uma vez em 400/401), `lib/catalogo.ts`, `lib/perfil/dados.ts`.
- [ ] testes → falham → código → passam

### Task 4: páginas
`/entrar`, `/`, `/partida/[id]`, `api/site/temporada`; administração movida para `/admin`.
- [ ] build e conferência no navegador (computador e celular)

### Task 5: app
`PainelCliente.loginSite`, `SecaoEntrarNoSite` em Configurações, novidades. Versão 1.12.0.
- [ ] testes, emulador

### Task 6: auditoria de segurança e publicação
- [ ] skill `security-audit` nas mudanças; mostrar ao Matheus; SQL, site e app só com o ok dele, nesta ordem
