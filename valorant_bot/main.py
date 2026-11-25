"""Orquestracao: busca a loja de cada conta e envia as skins ao grupo."""
import json
import logging
import os
import tempfile
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path

from valorant_bot import grade, riot, skins
from valorant_bot.skins import Skin
from valorant_bot.whatsapp import Wuzapi

log = logging.getLogger(__name__)

# Pausa entre envios para o WhatsApp preservar a ordem das mensagens.
PAUSA_ENTRE_ENVIOS = 1.0

MSG_CATALOGO = "⚠️ Não consegui carregar o catálogo de skins hoje. Tento de novo amanhã."


BRASILIA = timezone(timedelta(hours=-3))


def _preco(preco: int) -> str:
    return f"{preco:,}".replace(",", ".")


def _hoje() -> str:
    return datetime.now(BRASILIA).strftime("%d/%m")


def formatar_legenda(skin: Skin | None, preco: int) -> str:
    nome = skin.nome if skin is not None else "Skin nova (sem nome ainda)"
    return f"{nome} — {_preco(preco)} VP"


def _salvar_contas(path: Path, contas: list) -> None:
    fd, tmp = tempfile.mkstemp(dir=path.parent, prefix=path.name + ".", suffix=".tmp")
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            json.dump(contas, f, ensure_ascii=False, indent=2)
        os.replace(tmp, path)
    except BaseException:
        try:
            os.unlink(tmp)
        except OSError:
            pass
        raise


def _processar_conta(conta: dict, cat: dict, wpp: Wuzapi, grupo: str) -> None:
    nome = conta["nome"]
    try:
        storefront, ssid_atual = riot.buscar_loja(conta["ssid"])
    except riot.CookieExpirado:
        log.warning("Cookie expirado para %s", nome)
        wpp.texto(
            grupo,
            f"⚠️ O login de {nome} expirou. Faça login em https://auth.riotgames.com "
            "e mande o novo cookie ssid.",
        )
        raise
    # Persistir o ssid renovado mesmo que o envio falhe depois.
    conta["ssid"] = ssid_atual
    ofertas = skins.parse_loja(storefront)
    itens = []
    linhas = [f"🛒 Loja do {nome}"]
    for oferta in ofertas:
        skin = cat.get(oferta.skin_id)
        linhas.append("• " + formatar_legenda(skin, oferta.preco))
        itens.append(
            grade.ItemGrade(
                nome=skin.nome if skin is not None else "Skin nova",
                preco=f"{_preco(oferta.preco)} VP",
                imagem=skin.imagem if skin is not None else None,
            )
        )
    legenda = "\n".join(linhas)
    try:
        foto = grade.montar_grade(f"Loja do {nome} · {_hoje()}", itens)
    except Exception as e:
        log.error("Falha ao montar a grade de %s: %s: %s", nome, type(e).__name__, e)
        wpp.texto(grupo, legenda)
    else:
        wpp.imagem_bytes(grupo, foto, legenda)
    time.sleep(PAUSA_ENTRE_ENVIOS)


def rodar(contas_path: Path, wpp: Wuzapi, grupo: str) -> int:
    contas_path = Path(contas_path)
    contas = json.loads(contas_path.read_text(encoding="utf-8"))

    try:
        cat = skins.catalogo()
    except Exception as e:
        log.error("Falha ao carregar catalogo: %s: %s", type(e).__name__, e)
        try:
            wpp.texto(grupo, MSG_CATALOGO)
        except Exception as e2:
            log.error("Falha ao avisar o grupo: %s: %s", type(e2).__name__, e2)
        return 1

    codigo = 0
    mudou = False
    for conta in contas:
        ssid_antigo = conta.get("ssid")
        try:
            _processar_conta(conta, cat, wpp, grupo)
        except riot.CookieExpirado:
            codigo = 1
        except Exception as e:
            log.error("Erro na conta %s: %s: %s", conta.get("nome"), type(e).__name__, e)
            codigo = 1
        if conta.get("ssid") != ssid_antigo:
            mudou = True

    if mudou:
        _salvar_contas(contas_path, contas)
    return codigo
