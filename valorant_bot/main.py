"""Orquestracao: busca a loja de cada conta e envia as skins ao grupo."""
import logging
import time
from datetime import datetime, timedelta, timezone

from valorant_bot import grade, riot, skins
from valorant_bot import stats as estatisticas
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


def _secao_mercado(conta: dict, storefront: dict, cat: dict) -> tuple[grade.Secao, str] | None:
    """Secao (3 colunas) e bloco de legenda do Mercado noturno, se ativo. Falhas de leitura nao propagam."""
    nome = conta["nome"]
    try:
        mercado = skins.parse_mercado(storefront)
        if mercado is None:
            return None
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
                    selo=f"-{oferta.desconto}%",
                )
            )
        secao = grade.Secao(f"Mercado noturno · {nome} · até {ate}", itens, colunas=3)
        return secao, "\n".join(linhas)
    except Exception as e:
        log.error("Falha ao ler o mercado noturno de %s: %s: %s", nome, type(e).__name__, e)
        return None


def _secao_acessorios(
    conta: dict, storefront: dict, cat_ac: dict | None, forcar: bool
) -> tuple[grade.Secao, str, str] | None:
    """Secao (2x2), bloco de legenda e assinatura da loja de acessorios, so se mudou (ou se forcar).

    Falhas de leitura nao propagam."""
    if cat_ac is None:
        return None
    nome = conta["nome"]
    try:
        loja = skins.parse_acessorios(storefront)
        if loja is None:
            return None
        ofertas, restante = loja
        assinatura = ",".join(sorted(o.item_id for o in ofertas))
        if not forcar and assinatura == conta.get("acessorios_enviados"):
            return None
        ate = (datetime.now(BRASILIA) + timedelta(seconds=restante)).strftime("%d/%m")
        linhas = [f"🎁 Loja de acessórios de {nome} (até {ate}) — preços em Créditos do Reino"]
        itens = []
        for oferta in ofertas:
            item = cat_ac.get(oferta.item_id)
            nome_item = item.nome if item is not None else "Item novo"
            tipo = skins.TIPOS.get(oferta.tipo_id, "Item")
            preco = f"{_preco(oferta.preco)} CR"
            linhas.append(f"• {tipo} — {nome_item} — {preco}")
            itens.append(
                grade.ItemGrade(
                    nome=nome_item,
                    preco=preco,
                    imagem=item.imagem if item is not None else None,
                    selo=tipo,
                    imagem_vertical=item.imagem_vertical if item is not None else None,
                )
            )
        secao = grade.Secao(f"Acessórios · {nome} · até {ate}", itens)
        return secao, "\n".join(linhas), assinatura
    except Exception as e:
        log.error("Falha ao ler os acessórios de %s: %s: %s", nome, type(e).__name__, e)
        return None


def _gravar_historico(historico, conta: dict, ofertas: list, storefront: dict, data: str | None = None) -> None:
    """Grava a loja do dia no historico. Nunca propaga erro (o envio no grupo segue)."""
    if historico is None:
        return
    try:
        diaria = [{"id": o.skin_id, "preco": o.preco} for o in ofertas]
        try:
            m = skins.parse_mercado(storefront)
        except Exception:
            m = None
        mercado = (
            [
                {"id": o.skin_id, "preco": o.preco, "preco_original": o.preco_original, "desconto": o.desconto}
                for o in m[0]
            ]
            if m is not None
            else None
        )
        try:
            a = skins.parse_acessorios(storefront)
        except Exception:
            a = None
        acessorios = (
            [{"id": o.item_id, "tipo": o.tipo_id, "preco": o.preco} for o in a[0]] if a is not None else None
        )
        data = data or datetime.now(BRASILIA).strftime("%Y-%m-%d")
        historico.gravar(conta["id"], data, diaria, mercado, acessorios)
    except Exception as e:
        # So o tipo: a mensagem pode trazer URL/chave do Supabase.
        log.warning("Falha ao gravar o histórico de %s: %s", conta.get("nome"), type(e).__name__)


def _coletar_stats(stats, sessao, conta: dict) -> None:
    """Coleta elo e partidas da conta. Nunca propaga erro (o envio da loja nao depende disso)."""
    if stats is None:
        return
    puuid = getattr(sessao, "puuid", None)
    if puuid and not conta.get("puuid"):
        try:
            stats.gravar_puuid(conta["id"], puuid)
            conta["puuid"] = puuid
        except Exception as e:
            # So o tipo: a mensagem pode trazer URL/chave do Supabase.
            log.warning("Falha ao gravar o puuid de %s: %s", conta.get("nome"), type(e).__name__)
    try:
        data = datetime.now(BRASILIA).strftime("%Y-%m-%d")
        estatisticas.coletar(sessao, conta["id"], stats, data)
    except Exception as e:
        # So o tipo: a mensagem pode trazer URL/token.
        log.warning("Falha ao coletar as estatísticas de %s: %s", conta.get("nome"), type(e).__name__)


def _processar_conta(
    conta: dict, cat: dict, cat_ac: dict | None, wpp: Wuzapi, grupo: str, forcar_acessorios: bool = False,
    historico=None, stats=None, pendentes: list | None = None,
) -> str | None:
    """Envia UMA mensagem da conta (imagem com o nome da conta; lista em texto so se a imagem falhar); devolve a assinatura dos acessorios se incluidos.

    A coleta de estatisticas vai para [pendentes] (feita so depois que TODAS as lojas foram enviadas, para a
    imagem de uma conta nao esperar a coleta das anteriores); sem a lista, coleta logo apos o envio."""
    nome = conta["nome"]
    try:
        sessao = riot.abrir_sessao(conta["ssid"])
    except riot.CookieExpirado:
        log.warning("Cookie expirado para %s", nome)
        wpp.texto(grupo, f"⚠️ O login de {nome} expirou. Abra o app HavenHub e entre de novo na Riot para a loja voltar.")
        raise
    # Persistir o ssid renovado mesmo que o envio falhe depois.
    conta["ssid"] = sessao.ssid
    if pendentes is not None:
        pendentes.append((conta, sessao))
    try:
        return _enviar_loja(conta, sessao.loja(), cat, cat_ac, wpp, grupo, forcar_acessorios, historico)
    finally:
        if pendentes is None:
            # Depois do envio (mesma sessao, sem novo reauth); isolado.
            _coletar_stats(stats, sessao, conta)


def _enviar_loja(
    conta: dict, storefront: dict, cat: dict, cat_ac: dict | None, wpp: Wuzapi, grupo: str,
    forcar_acessorios: bool, historico,
) -> str | None:
    nome = conta["nome"]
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
    blocos = ["\n".join(linhas)]
    cima = [grade.Secao(f"Loja do {nome} · {_hoje()}", itens)]
    baixo = None
    assinatura = None

    acessorios = _secao_acessorios(conta, storefront, cat_ac, forcar_acessorios)
    if acessorios is not None:
        secao, bloco, assinatura = acessorios
        cima.append(secao)
        blocos.append(bloco)
    mercado = _secao_mercado(conta, storefront, cat)
    if mercado is not None:
        baixo, bloco = mercado
        baixo.colunas = 6 if len(cima) == 2 else 3
        blocos.append(bloco)

    # Antes do envio: o historico fica gravado mesmo se a imagem ou o WhatsApp falharem.
    _gravar_historico(historico, conta, ofertas, storefront)

    legenda = "\n\n".join(blocos)
    try:
        foto = grade.montar_painel(cima, baixo)
    except Exception as e:
        log.error("Falha ao montar a imagem de %s: %s: %s", nome, type(e).__name__, e)
        wpp.texto(grupo, legenda)
    else:
        wpp.imagem_bytes(grupo, foto, nome)  # so o nome; a lista em texto so vai se a imagem falhar
        log.info("Loja de %s enviada", nome)
    time.sleep(PAUSA_ENTRE_ENVIOS)
    return assinatura


def _avisar(wpp: Wuzapi, grupo: str, msg: str) -> None:
    try:
        wpp.texto(grupo, msg)
    except Exception as e:
        log.error("Falha ao avisar o grupo: %s: %s", type(e).__name__, e)


def rodar(
    repo, wpp: Wuzapi, grupo: str, forcar_acessorios: bool = False, historico=None, stats=None, push=None
) -> int:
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

    try:
        cat_ac = skins.catalogo_acessorios()
    except Exception as e:
        log.warning("Sem catálogo de acessórios, pulando a loja de acessórios: %s: %s", type(e).__name__, e)
        cat_ac = None

    inicio = time.monotonic()
    log.info("Rodada iniciada: %d conta(s)", len(contas))
    codigo = 0
    enviadas = 0
    pendentes: list = []
    for conta in contas:
        ssid_antigo = conta.get("ssid")
        try:
            assinatura = _processar_conta(
                conta, cat, cat_ac, wpp, grupo, forcar_acessorios, historico, stats, pendentes,
            )
        except riot.CookieExpirado:
            campos = {"status": "expirado", "status_msg": "Login expirou"}
            codigo = 1
            if push is not None:
                push.empurrar("login", conta["id"])
        except Exception as e:
            log.error("Erro na conta %s: %s: %s", conta.get("nome"), type(e).__name__, e)
            campos = {"status": "erro", "status_msg": f"{type(e).__name__}: {e}"[:300]}
            if conta.get("ssid") != ssid_antigo:
                campos["ssid"] = conta["ssid"]
            codigo = 1
        else:
            enviadas += 1
            campos = {
                "ssid": conta["ssid"],
                "status": "ok",
                "status_msg": None,
                "ultimo_envio": datetime.now(timezone.utc).isoformat(),
            }
            if assinatura is not None:
                campos["acessorios_enviados"] = assinatura
        try:
            repo.atualizar(conta["id"], campos)
        except Exception as e:
            log.error("Falha ao gravar status de %s: %s: %s", conta.get("nome"), type(e).__name__, e)
            codigo = 1
    log.info("Lojas enviadas em %.0fs", time.monotonic() - inicio)
    # Loja nova: acorda os apps para avisarem na hora (o app confere a loja e mostra o aviso).
    if push is not None and enviadas > 0:
        try:
            push.empurrar("loja")
        except Exception as e:
            log.warning("Falha ao empurrar o aviso da loja: %s", type(e).__name__)
    # As imagens ja foram todas; agora, sem pressa, as estatisticas de cada conta (nunca derrubam nada).
    for conta, sessao in pendentes:
        _coletar_stats(stats, sessao, conta)
    log.info("Rodada concluida em %.0fs (com a coleta de estatisticas)", time.monotonic() - inicio)
    return codigo
