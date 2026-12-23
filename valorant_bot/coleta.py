"""Coleta silenciosa: loja, elo e partidas de quem está em alguma galera própria, sem mandar nada ao WhatsApp."""
import logging
import sys
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path

from valorant_bot import riot, skins
from valorant_bot.config import carregar, configurar_logging
from valorant_bot.historico import RepoHistorico
from valorant_bot.main import BRASILIA, _coletar_stats, _gravar_historico
from valorant_bot.push import TIPO_LOGIN, criar_push
from valorant_bot.stats import RepoStats

log = logging.getLogger(__name__)

POR_VEZ = 10
PAUSA = 2.0


def virada(agora: datetime) -> tuple[datetime, str]:
    """Quando a loja atual começou (21h de Brasília) e a data em que ela é gravada."""
    dia = (agora.astimezone(BRASILIA) - timedelta(hours=21)).date()
    inicio = datetime(dia.year, dia.month, dia.day, 21, tzinfo=BRASILIA)
    return inicio.astimezone(timezone.utc), dia.isoformat()


def _coletar_conta(conta: dict, historico, stats, dia: str) -> None:
    sessao = riot.abrir_sessao(conta["ssid"])
    conta["ssid"] = sessao.ssid
    storefront = sessao.loja()
    _gravar_historico(historico, conta, skins.parse_loja(storefront), storefront, dia)
    _coletar_stats(stats, sessao, conta)


def coletar(repo, historico, stats, push, agora: datetime | None = None) -> int:
    agora = agora or datetime.now(timezone.utc)
    inicio, dia = virada(agora)
    contas = repo.para_coletar(inicio, agora - timedelta(hours=1), POR_VEZ)
    for i, conta in enumerate(contas):
        if i:
            time.sleep(PAUSA)
        # Antes de tentar: se esta conta travar o processo, ela não volta na próxima vez.
        repo.atualizar(conta["id"], {"coletada_em": agora.isoformat()})
        antigo = conta["ssid"]
        bloqueou = False
        try:
            _coletar_conta(conta, historico, stats, dia)
            campos = {"status": "ok", "status_msg": None}
        except riot.CookieExpirado:
            campos = {"status": "expirado", "status_msg": "Login expirou"}
            if push is not None:
                push.empurrar(TIPO_LOGIN, conta["id"])
        except Exception as e:
            # Só o tipo: a mensagem pode trazer URL ou token.
            log.warning("Falha ao coletar a conta %s: %s", conta["id"], type(e).__name__)
            campos = {"status": "erro", "status_msg": type(e).__name__}
            bloqueou = isinstance(e, riot.RiotBloqueou) or getattr(getattr(e, "response", None), "status_code", None) == 429
        if conta["ssid"] != antigo:
            campos["ssid"] = conta["ssid"]
        repo.atualizar(conta["id"], campos)
        if bloqueou:
            log.warning("A Riot está barrando os pedidos: paro por aqui e tento na próxima vez.")
            break
    if contas:
        log.info("Coleta: %d conta(s)", len(contas))
    return 0


def main() -> int:
    configurar_logging()
    cfg = carregar()
    if cfg is None:
        return 2
    try:
        return coletar(
            cfg.repo, RepoHistorico(cfg.sb_url, cfg.sb_key), RepoStats(cfg.sb_url, cfg.sb_key),
            criar_push(Path(__file__).resolve().parent.parent, cfg.sb_url, cfg.sb_key),
        )
    except Exception as e:
        log.error("Coleta interrompida: %s", type(e).__name__)
        return 1


if __name__ == "__main__":
    sys.exit(main())
