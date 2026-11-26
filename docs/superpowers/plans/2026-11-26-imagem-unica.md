# Imagem única por conta — Plano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Cada conta recebe UMA mensagem: uma imagem com loja diária + acessórios (lado a lado, quando houver) + mercado noturno (faixa embaixo, quando aberto), e uma legenda só.

**Spec (aprovado pelo Matheus na conversa):**
- Linha de cima: loja diária (2×2) à esquerda; acessórios (2×2) à direita, só quando forem enviados (mudaram ou botão).
- Linha de baixo: mercado noturno, só quando aberto, ocupando a largura toda (6 colunas × 1 linha se a imagem tiver 2 seções em cima; 3×2 se só a loja em cima).
- Cada seção mantém o próprio título (`LOJA DO {NOME} · dd/mm`, `ACESSÓRIOS · {NOME} · ATÉ dd/mm`, `MERCADO NOTURNO · {NOME} · ATÉ dd/mm`).
- Na versão larga (2 seções em cima), fontes de nome/preço um pouco maiores para legibilidade.
- Legenda única: blocos da loja, acessórios e mercado (os textos atuais de cada um), separados por linha em branco, na ordem loja → acessórios → mercado.
- Sem acessórios e sem mercado: imagem idêntica à de hoje.

**Architecture:** `grade.py` ganha `Secao(titulo, itens, colunas)` e `montar_painel(cima: list[Secao], baixo: Secao | None) -> bytes`, reutilizando o desenho de seção já existente (extrair `_desenhar_secao(img, draw, x, y, largura, secao, fontes)` de `montar_grade`; `montar_grade` continua existindo e igual). `main._processar_conta` monta as seções e envia UMA `imagem_bytes`; falha ao montar → envia a legenda como texto.

## Global Constraints
- Python 3.10, sem dependências novas; português; nunca logar segredos.
- Isolamento de erros igual ao atual: erro ao ler/montar dados do mercado ou dos acessórios só omite aquela seção (log) — não derruba a loja nem marca erro. Falha do Wuzapi propaga (conta erro).
- `acessorios_enviados` só é gravado se a seção de acessórios foi incluída e o envio (imagem ou texto) deu certo.
- Uma pausa (`PAUSA_ENTRE_ENVIOS`) por conta.

## Review Focus
1. Só loja → imagem 1200 de largura igual à de hoje.
2. Loja + acessórios → 2400 de largura, lado a lado.
3. Loja + mercado (sem acessórios) → mercado 3×2 embaixo, 1200 de largura.
4. Tudo → 2400, mercado 6×1 embaixo.
5. Montagem da imagem falha → legenda completa como texto, e assinatura dos acessórios ainda gravada se eles estavam na legenda.

### Task 1: Imagem única

**Files:** Modify `valorant_bot/grade.py`, `valorant_bot/main.py`; Test `tests/test_grade.py`, `tests/test_main.py`

- [ ] Testes de grade para os 4 layouts (tamanhos exatos) e de main: uma única chamada `imagem_bytes` por conta com a legenda combinada; omissão de seção em erro; fallback de texto; assinatura gravada.
- [ ] FAIL → implementar → PASS (suíte toda). Gerar prévias dos 4 layouts no scratchpad. Commit `feat: uma imagem por conta`.
