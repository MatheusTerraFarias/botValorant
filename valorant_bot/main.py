"""Orquestracao: busca a loja de cada conta e envia as skins ao grupo."""
import logging
import os
import time
from datetime import datetime, timedelta, timezone

from valorant_bot import grade, riot, skins
from valorant_bot.skins import Skin
from valorant_bot.whatsapp import Wuzapi

log = logging.getLogger(__name__)

# Pausa entre envios para o WhatsApp preservar a ordem das mensagens.
PAUSA_ENTRE_ENVIOS = 1.0

MSG_CATALOGO = "⚠️ Não consegui carregar o catálogo de skins hoje. Tento de novo amanhã."
MSG_CONTAS = "⚠️ Não consegui ler as contas hoje."


BRASILIA = timezone(timedelta(hours=-3))


def _preco(preco: int) -> str:
    return f"{preco:,}".replace(",", ".")


def _hoje() -> str:
    return datetime.now(BRASILIA).strftime("%d/%m")


def formatar_legenda(skin: Skin | None, preco: int) -> str:
    nome = skin.nome if skin is not None else "Skin nova (sem nome ainda)"
    return f"{nome} — {_preco(preco)} VP"


def formatar_legenda_mercado(skin: Skin | None, oferta: skins.OfertaNoturna) -> str:
    nome = skin.nome if skin is not None else "Skin nova (sem nome ainda)"
    return (
        f"{nome} — {_preco(oferta.preco_original)} → {_preco(oferta.preco)} VP "
        f"(-{oferta.desconto}%)"
    )


def _enviar_mercado(conta: dict, storefront: dict, cat: dict, wpp: Wuzapi, grupo: str) -> None:
    """Segunda imagem (3x2) com o Mercado noturno, se ativo. Falhas de leitura/montagem nao propagam."""
    nome = conta["nome"]
    try:
        mercado = skins.parse_mercado(storefront)
        if mercado is None:
            return
        ofertas, restante = mercado
        ate = (datetime.now(BRASILIA) + timedelta(seconds=restante)).strftime("%d/%m")
        linhas = [f"🌙 Mercado noturno de {nome} (até {ate})"]
        itens = []
        for oferta in ofertas:
            skin = cat.get(oferta.skin_id)
            linhas.append("• " + formatar_legenda_mercado(skin, oferta))
            itens.append(
                grade.ItemGrade(
                    nome=skin.nome if skin is not None else "Skin nova",
                    preco=f"{_preco(oferta.preco)} VP",
                    imagem=skin.imagem if skin is not None else None,
                    preco_antigo=f"{_preco(oferta.preco_original)} VP",
                    desconto=f"-{oferta.desconto}%",
                )
            )
        legenda = "\n".join(linhas)
    except Exception as e:
        log.error("Falha ao ler o mercado noturno de %s: %s: %s", nome, type(e).__name__, e)
        return
    try:
        foto = grade.montar_grade(f"Mercado noturno · {nome} · até {ate}", itens, colunas=3)
    except Exception as e:
        log.error("Falha ao montar a grade do mercado de %s: %s: %s", nome, type(e).__name__, e)
        wpp.texto(grupo, legenda)
    else:
        wpp.imagem_bytes(grupo, foto, legenda)
    time.sleep(PAUSA_ENTRE_ENVIOS)


def _processar_conta(conta: dict, cat: dict, wpp: Wuzapi, grupo: str) -> None:
    nome = conta["nome"]
    try:
        storefront, ssid_atual = riot.buscar_loja(conta["ssid"])
    except riot.CookieExpirado:
        log.warning("Cookie expirado para %s", nome)
        url = os.environ.get("PAINEL_URL")
        sufixo = f": {url}" if url else ""
        wpp.texto(grupo, f"⚠️ O login de {nome} expirou. Troque o cookie dessa conta no painel{sufixo}.")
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
    _enviar_mercado(conta, storefront, cat, wpp, grupo)


def _avisar(wpp: Wuzapi, grupo: str, msg: str) -> None:
    try:
        wpp.texto(grupo, msg)
    except Exception as e:
        log.error("Falha ao avisar o grupo: %s: %s", type(e).__name__, e)


def rodar(repo, wpp: Wuzapi, grupo: str) -> int:
    try:
        contas = repo.listar_ativas()
    except Exception as e:
        log.error("Falha ao ler as contas: %s: %s", type(e).__name__, e)
        _avisar(wpp, grupo, MSG_CONTAS)
        return 1
    if not contas:
        log.info("Nenhuma conta ativa.")
        return 0

    try:
        cat = skins.catalogo()
    except Exception as e:
        log.error("Falha ao carregar catalogo: %s: %s", type(e).__name__, e)
        _avisar(wpp, grupo, MSG_CATALOGO)
        return 1

    codigo = 0
    for conta in contas:
        ssid_antigo = conta.get("ssid")
        try:
            _processar_conta(conta, cat, wpp, grupo)
        except riot.CookieExpirado:
            campos = {"status": "expirado", "status_msg": "Login expirou"}
            codigo = 1
        except Exception as e:
            log.error("Erro na conta %s: %s: %s", conta.get("nome"), type(e).__name__, e)
            campos = {"status": "erro", "status_msg": f"{type(e).__name__}: {e}"[:300]}
            if conta.get("ssid") != ssid_antigo:
                campos["ssid"] = conta["ssid"]
            codigo = 1
        else:
            campos = {
                "ssid": conta["ssid"],
                "status": "ok",
                "status_msg": None,
                "ultimo_envio": datetime.now(timezone.utc).isoformat(),
            }
        try:
            repo.atualizar(conta["id"], campos)
        except Exception as e:
            log.error("Falha ao gravar status de %s: %s: %s", conta.get("nome"), type(e).__name__, e)
            codigo = 1
    return codigo
