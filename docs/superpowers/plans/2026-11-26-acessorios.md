# Loja de Acessórios — Plano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enviar a loja semanal de acessórios de cada conta, só quando ela muda (ou sempre pelo botão).

**Architecture:** `skins.parse_acessorios` + `skins.catalogo_acessorios`; `grade.ItemGrade.desconto` vira `selo` (texto genérico do selo); `main._enviar_acessorios`; coluna `contas.acessorios_enviados`; `pedidos` força o envio.

**Tech Stack:** Python 3.10, requests, Pillow.

**Spec:** `docs/2026-11-26-acessorios-design.md`

## Global Constraints

- Python 3.10, sem dependências novas; textos em português; nunca logar ssid/chaves.
- KC = `85ca954a-41f2-ce94-9b45-8ca3dd39a00d`. Tipos: Chaveiro `dd3bf334-87f3-40bd-b043-682a57a8dc3a`, Spray `d5f120f8-ff8c-4aac-92ea-f2b5acbe9475`, Card `3f296c07-64c3-494c-923b-fe692a4fa1bd`, Título `de7caa6b-adf7-4588-bbd1-143831e786c6`.
- Preço exibido `4.000 CR`; legenda conforme spec.

## Review Focus

1. Storefront sem `AccessoryStore` / vazio → nada enviado, conta ok, coluna não mexida.
2. Mesmos itens já enviados → nada no envio diário; com `forcar_acessorios=True` envia.
3. Catálogo de acessórios indisponível → loja diária e mercado seguem; conta não vira erro.
4. Item de tipo desconhecido ou fora do catálogo → aparece como "Item novo" sem quebrar.
5. `acessorios_enviados` só é gravado se o envio dos acessórios aconteceu.

---

### Task 1: Ler acessórios e catálogo

**Files:** Modify `valorant_bot/skins.py`, `valorant_bot/grade.py`, `valorant_bot/main.py` (rename only); Test `tests/test_skins.py`, `tests/test_grade.py`

**Interfaces:**
- `@dataclass OfertaAcessorio(item_id: str, tipo_id: str, preco: int)`
- `parse_acessorios(storefront) -> tuple[list[OfertaAcessorio], int] | None` (ids em minúsculas; None se ausente/vazio).
- `@dataclass Acessorio(nome: str, imagem: str | None, tipo: str)`; `TIPOS = {id: "Chaveiro"|"Spray"|"Card"|"Título"}`.
- `catalogo_acessorios() -> dict[str, Acessorio]` — 4 GETs pt-BR (`/v1/buddies` levels aninhados ou `/v1/buddies/levels`; `/v1/sprays`; `/v1/playercards`; `/v1/playertitles`), chave uuid minúsculo. Imagens: chaveiro `displayIcon`; spray `fullTransparentIcon` ou `displayIcon`; card `wideArt` ou `displayIcon`; título `None` e nome = `titleText` ou `displayName`.
- `ItemGrade.desconto` renomeado para `selo` (mesma aparência); atualizar chamadas em `main.py` e testes.

- [ ] Testes: parse com 4 ofertas (preços KC, tipos); parse ausente → None; catálogo indexa os 4 tipos (responses); selo renderiza (grade com `selo`).
- [ ] FAIL → implementar → PASS. Commit `feat: leitura da loja de acessórios`.

### Task 2: Enviar acessórios quando mudar

**Files:** Modify `valorant_bot/main.py`, `valorant_bot/contas.py`, `valorant_bot/pedidos.py`, `painel/supabase.sql`, `README.md`; Test `tests/test_main.py`, `tests/test_pedidos.py`, `tests/test_contas.py`

**Interfaces:**
- `RepoContas.listar_ativas` passa a selecionar também `acessorios_enviados`.
- `rodar(repo, wpp, grupo, forcar_acessorios: bool = False) -> int`; catálogo de acessórios carregado uma vez por execução (falha → log e segue sem acessórios).
- `_enviar_acessorios(conta, storefront, cat_ac, wpp, grupo, forcar) -> str | None` — devolve a assinatura (`",".join(sorted(ids))`) se enviou, senão None; não envia se assinatura == `conta.get("acessorios_enviados")` e não `forcar`.
- No sucesso da conta, campos de status incluem `acessorios_enviados` quando houve envio.
- `pedidos.main` chama `rodar(..., forcar_acessorios=True)`.
- SQL: `alter table public.contas add column if not exists acessorios_enviados text;`

- [ ] Testes: envia na 1ª vez e grava assinatura; não reenvia igual; reenvia com forcar; sem AccessoryStore nada; catálogo falha → loja diária ok; erro na montagem → texto; pedidos usa forcar.
- [ ] FAIL → implementar → PASS. Commit `feat: loja de acessórios quando muda`.

### Task 3: Publicar (controller + Matheus)

- [ ] Matheus roda o ALTER TABLE. Atualizar código no servidor. Teste pelo botão.
