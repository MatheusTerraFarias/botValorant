# Atualização pelo próprio app — design curto

**Por quê:** hoje cada versão nova do Vitrine precisa ser mandada pelo WhatsApp e instalada na mão. O Matheus quer que o app avise e atualize sozinho (com o toque de confirmação que o Android exige).

**Abordagens:** (1) **Supabase Storage público (escolhida)**: o APK e um `versao.json` ficam num bucket público `app`; o app lê o JSON e baixa o APK. Sem custo novo, sem mexer na Vercel. (2) Servir o APK pela Vercel: cada versão exigiria redeploy com 9 MB inline — inviável. (3) Play Store: fora do escopo (decidido antes).

**Como funciona**
- Bucket público `app` no Supabase com `vitrine.apk` e `versao.json` = `{"versionCode": N, "versionName": "x.y"}`. Nada secreto ali.
- O app conhece a URL pública do bucket por `BuildConfig.ATUALIZACAO_URL` = `<SUPABASE_URL>/storage/v1/object/public/app/`, lida no build de `../supabase.env` (gitignored; o valor é uma URL pública, não segredo). Sem o arquivo → string vazia → app não checa atualização.
- Ao abrir a tela da loja (uma vez por abertura), o app busca `versao.json`. Se `versionCode` > `BuildConfig.VERSION_CODE`, mostra faixa "Atualização disponível (vX.Y) — toque para atualizar". Falha de rede/JSON → nada aparece.
- Toque: baixa `vitrine.apk` para o cache do app (mostra "Baixando…"), depois abre o instalador do Android via `FileProvider` + `ACTION_VIEW` (`application/vnd.android.package-archive`). Se o app ainda não pode instalar pacotes (`canRequestPackageInstalls()` false), abre a tela de permissão `ACTION_MANAGE_UNKNOWN_APP_SOURCES` com uma explicação, e ao voltar a pessoa toca de novo.
- Manifest: `REQUEST_INSTALL_PACKAGES` + `FileProvider`.
- `versionCode` passa a 2 (`versionName` "1.1") nesta versão.
- Publicação: script `app-android/publicar.sh` que lê `../supabase.env`, roda `assembleRelease`, e sobe (upsert) `vitrine.apk` e `versao.json` (versionCode/versionName tirados do `build.gradle.kts`) para o bucket via Storage REST com a service key — sem nunca imprimir a chave. O bucket é criado uma vez pelo Claude (POST `/storage/v1/bucket` `{id:"app", public:true}`).

**Não-metas:** atualização silenciosa (o Android não permite), forçar atualização, histórico de versões.

**Anti-metas:** chave do Supabase dentro do app ou em log; app quebrar/travar se a checagem falhar.
