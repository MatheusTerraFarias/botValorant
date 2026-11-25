# Bot da Loja do Valorant — Plano de Implementação

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Script Python que, rodado pelo cron às 00:05 UTC, busca a loja diária de cada conta Riot e manda as skins (foto, nome, preço) num grupo do WhatsApp via Wuzapi.

**Architecture:** Pacote `valorant_bot` com um módulo por responsabilidade: `riot.py` (login por cookie + loja), `skins.py` (catálogo valorant-api.com e parse da loja), `whatsapp.py` (cliente Wuzapi), `main.py` (orquestra, lê config, salva cookies renovados). Testes com `pytest` + `responses` mockando todo HTTP.

**Tech Stack:** Python 3.10, `requests`, `python-dotenv`; dev: `pytest`, `responses`.

**Spec:** `docs/2026-11-25-bot-loja-valorant-design.md`

## Global Constraints

- Python 3.10 (versão do servidor). Sem dependências além das listadas.
- Região BR → shard `na`; host da loja `https://pd.na.a.pvp.net`.
- Moeda VP: `85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741`.
- Textos para o usuário em português; catálogo com `language=pt-BR`.
- Segredos só em `.env` e `contas.json` (ambos no `.gitignore`); nunca logar token nem cookie.
- `.env`: `WUZAPI_URL`, `WUZAPI_TOKEN`, `GRUPO_ID`. `contas.json`: `[{"nome": "Matheus", "ssid": "..."}]`.
- Cron: `5 0 * * *` (servidor em UTC).

## Review Focus

1. Cookie `ssid` expirado → aviso no grupo com instruções; a outra conta continua normal.
2. Uma conta falha por erro inesperado (rede, 5xx da Riot) → as outras contas ainda são enviadas; script termina com código ≠ 0.
3. Skin na loja que não está no catálogo (lançada hoje) → manda texto "Skin nova (sem nome ainda)" com preço, sem quebrar.
4. Falha ao baixar a foto da skin → manda só o texto da skin.
5. Riot devolve `ssid` novo → `contas.json` é regravado de forma atômica (arquivo temporário + `os.replace`), sem corromper se o processo morrer.

---

### Task 1: Projeto + catálogo de skins e parse da loja

**Files:**
- Create: `requirements.txt`, `requirements-dev.txt`, `.gitignore`, `.env.example`, `contas.example.json`
- Create: `valorant_bot/__init__.py`, `valorant_bot/skins.py`
- Test: `tests/test_skins.py`

**Interfaces:**
- Produces:
  - `@dataclass Skin(nome: str, imagem: str | None)`
  - `@dataclass Oferta(skin_id: str, preco: int)`
  - `catalogo() -> dict[str, Skin]` — GET `https://valorant-api.com/v1/weapons/skinlevels?language=pt-BR`; chave = `uuid` em minúsculas; `imagem` = `displayIcon`.
  - `parse_loja(storefront: dict) -> list[Oferta]` — lê `SkinsPanelLayout.SingleItemStoreOffers[*]`: `skin_id = Rewards[0].ItemID.lower()`, `preco = Cost[VP]`.

- [ ] **Step 1: Testes** — `test_parse_loja_extrai_quatro_ofertas` (fixture com 4 ofertas → 4 `Oferta` com ids e preços exatos, ex. `Oferta("abc", 1775)`); `test_catalogo_indexa_por_uuid_minusculo` (resposta mockada com uuid `"ABC"` → `catalogo()["abc"].nome == "Vandal Prime"`).
- [ ] **Step 2:** `pytest tests/test_skins.py -v` → FAIL (import error).
- [ ] **Step 3:** Implementar `skins.py`, arquivos de projeto e `git init`.
- [ ] **Step 4:** `pytest tests/test_skins.py -v` → PASS.
- [ ] **Step 5:** Commit `feat: catálogo de skins e parse da loja`.

### Task 2: Cliente Riot (login por cookie e loja)

**Files:**
- Create: `valorant_bot/riot.py`
- Test: `tests/test_riot.py`

**Interfaces:**
- Consumes: nada.
- Produces:
  - `class CookieExpirado(Exception)`
  - `reauth(ssid: str) -> tuple[str, str]` → `(access_token, ssid_atual)`. GET `https://auth.riotgames.com/authorize?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in&client_id=play-valorant-web-prod&response_type=token%20id_token&nonce=1&scope=account%20openid` com cookie `ssid`, `allow_redirects=False`. Token vem do fragmento `access_token=` do header `Location`. Sem `access_token` no `Location` → `CookieExpirado`. `ssid_atual` = `ssid` do `Set-Cookie` se veio, senão o original.
  - `buscar_loja(ssid: str) -> tuple[dict, str]` → `(storefront_json, ssid_atual)`. Sequência: `reauth` → POST `https://entitlements.auth.riotgames.com/api/token/v1` (`entitlements_token`) → GET `https://auth.riotgames.com/userinfo` (`sub` = puuid) → GET `https://valorant-api.com/v1/version` (`data.riotClientVersion`) → POST `https://pd.na.a.pvp.net/store/v3/storefront/{puuid}` body `{}` com headers `Authorization: Bearer`, `X-Riot-Entitlements-JWT`, `X-Riot-ClientVersion`, `X-Riot-ClientPlatform` (base64 padrão do cliente PC).
  - Erros HTTP não-auth → `requests.HTTPError` (via `raise_for_status`).

- [ ] **Step 1: Testes** — `test_reauth_extrai_token_do_location`; `test_reauth_sem_token_levanta_cookie_expirado` (Location para `authenticate.riotgames.com/login`); `test_reauth_devolve_ssid_novo_do_set_cookie`; `test_buscar_loja_encadeia_chamadas` (todas mockadas; confere headers do POST da loja e retorno).
- [ ] **Step 2:** `pytest tests/test_riot.py -v` → FAIL.
- [ ] **Step 3:** Implementar `riot.py`.
- [ ] **Step 4:** `pytest tests/test_riot.py -v` → PASS.
- [ ] **Step 5:** Commit `feat: cliente da loja da Riot`.

### Task 3: Cliente Wuzapi

**Files:**
- Create: `valorant_bot/whatsapp.py`
- Test: `tests/test_whatsapp.py`

**Interfaces:**
- Produces: `class Wuzapi(base_url: str, token: str)` com
  - `texto(destino: str, msg: str) -> None` — POST `{base}/chat/send/text`, header `Token`, JSON `{"Phone": destino, "Body": msg}`.
  - `imagem(destino: str, url_imagem: str, legenda: str) -> None` — baixa a imagem, POST `{base}/chat/send/image` com `{"Phone": destino, "Image": "data:image/png;base64,...", "Caption": legenda}`. Se o download falhar, chama `texto(destino, legenda)`.
  - Resposta Wuzapi com `success: false` ou status ≠ 200 → `RuntimeError`.

- [ ] **Step 1: Testes** — `test_texto_envia_token_e_corpo`; `test_imagem_envia_base64`; `test_imagem_cai_para_texto_se_download_falha` (download 404 → só `/chat/send/text` chamado); `test_erro_wuzapi_levanta`.
- [ ] **Step 2:** FAIL. **Step 3:** implementar. **Step 4:** PASS.
- [ ] **Step 5:** Commit `feat: cliente Wuzapi`.

### Task 4: Orquestração, config e cookies

**Files:**
- Create: `valorant_bot/main.py`, `valorant_bot/__main__.py`
- Test: `tests/test_main.py`

**Interfaces:**
- Consumes: `buscar_loja`, `CookieExpirado` (Task 2); `catalogo`, `parse_loja`, `Skin`, `Oferta` (Task 1); `Wuzapi` (Task 3).
- Produces:
  - `formatar_legenda(skin: Skin | None, preco: int) -> str` → `"Vandal Prime — 1.775 VP"`; skin `None` → `"Skin nova (sem nome ainda) — 1.775 VP"`.
  - `rodar(contas_path: Path, wpp: Wuzapi, grupo: str) -> int` — para cada conta: texto `"🛒 Loja do {nome}"`, depois `imagem` (ou `texto` se sem imagem) por oferta. `CookieExpirado` → texto `"⚠️ O login de {nome} expirou. Faça login em https://auth.riotgames.com e mande o novo cookie ssid."`. Outra exceção → log e segue. Salva `contas.json` atômico se algum `ssid` mudou. Retorna 0 se tudo ok, 1 se alguma conta falhou.
  - `python -m valorant_bot` carrega `.env` e chama `rodar`.

- [ ] **Step 1: Testes** (com `buscar_loja`/`catalogo` via monkeypatch e `Wuzapi` falso que grava chamadas) — `test_formatar_legenda`; `test_rodar_envia_cabecalho_e_quatro_skins`; `test_cookie_expirado_avisa_e_continua_outra_conta`; `test_erro_inesperado_nao_para_outras_contas_e_retorna_1`; `test_skin_desconhecida_vira_texto`; `test_ssid_novo_e_salvo_no_json`.
- [ ] **Step 2:** FAIL. **Step 3:** implementar. **Step 4:** `pytest -v` (tudo) → PASS.
- [ ] **Step 5:** Commit `feat: orquestração do bot`.

### Task 5: Deploy no servidor (manual, com o usuário)

- [ ] Conectar o "Bot - Vava": `POST /session/connect`, `GET /session/qr` → salvar PNG para o usuário escanear; confirmar `loggedIn: true`.
- [ ] Usuário cria o grupo com o número do bot; listar grupos (`GET /group/list`) e pegar o JID `...@g.us`.
- [ ] Usuário e irmão pegam o cookie `ssid` (passo a passo no README) e preenchem `contas.json` no servidor.
- [ ] Copiar o projeto para `/home/ubuntu/botValorant` via `scp`, criar venv, `pip install -r requirements.txt`, `chmod 600 .env contas.json`.
- [ ] Rodar `python -m valorant_bot` uma vez à mão → mensagens chegam no grupo.
- [ ] Instalar cron `5 0 * * * cd /home/ubuntu/botValorant && .venv/bin/python -m valorant_bot >> bot.log 2>&1`.
- [ ] Escrever `README.md` (como pegar o ssid, como renovar, como ver o log). Commit.
