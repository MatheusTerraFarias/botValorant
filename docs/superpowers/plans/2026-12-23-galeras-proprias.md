# Galeras próprias, parte 1 — roteiro

**Spec:** `docs/superpowers/specs/2026-12-23-galeras-proprias-design.md`

**Restrições:** app 1.15.1 continua funcionando sem mudança (rotas antigas iguais quando falta `galera`); a rodada das 21h01 e o WhatsApp não mudam; nada de ssid, chave ou código em log.

1. **Banco** (`painel/supabase.sql`): `galeras`, `galera_membros`, `contas.coletada_em`; funções `criar_galera(conta, nome, codigo)` e `entrar_galera(conta, codigo)`, que travam a linha e devolvem o id da galera ou `limite_criar` / `limite_participar` / `nao_existe` / `cheia`. Testar com PGlite, incluindo dois convites no último lugar.
2. **Servidor** (`painel/lib/galeras.ts`, `app-api.ts`, `grupo.ts`): `estado.galeras = [{id, nome, minha, codigo?}]`; `grupo` e `partidas-membro` aceitam `galera`; rota `POST /api/app/galera` com `acao` = criar, ver, entrar, sair, remover, trocar, apagar. Recusa de regra = 409 com `erro` pronto para mostrar. `Membro.buscando` = ainda sem dados.
3. **Página** `/convite/[codigo]`: nome, código, "Abrir no app" (`havenhub://convite/CODIGO`), "Baixar o app".
4. **Bot** (`valorant_bot/coleta.py`): `RepoContas.para_coletar`, sem WhatsApp. Cron `3-59/10`, trava própria, pula se a rodada principal estiver rodando.
5. **App:** `galera/Galeras.kt` (modelo e escolha da galera), `PainelCliente`, `Fluxo`, `ui/Galeras.kt` (topo, menu, janelas, tela inicial), link `havenhub://convite/`.
6. Testes, emulador com servidor falso, auditoria de segurança.

**Ordem para publicar:** SQL → bot (arquivos e cron) → site → app.
