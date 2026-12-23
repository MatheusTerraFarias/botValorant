"""Notificações do chat das galeras. O cron abre um por minuto, e cada um olha o banco de 5 em 5 segundos."""
import logging
import sys
import time
from pathlib import Path

import requests

from valorant_bot.config import carregar, configurar_logging
from valorant_bot.push import TIPO_CHAT, criar_push

log = logging.getLogger(__name__)

TIMEOUT = 15
PASSO = 5
DURACAO = 55


def avisar_chat(url: str, key: str, push) -> None:
    """Apaga as mensagens com mais de 30 dias e avisa quem tem mensagem nova (o banco escolhe quem e já marca). Nunca levanta."""
    try:
        r = requests.post(
            url.rstrip("/") + "/rest/v1/rpc/rodar_chat",
            json={},
            headers={"apikey": key, "Authorization": f"Bearer {key}"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()
        for conta_id in r.json():
            push.empurrar(TIPO_CHAT, conta_id)
    except Exception as e:
        log.warning("Falha ao cuidar do chat: %s", type(e).__name__)


def main() -> int:
    configurar_logging()
    cfg = carregar()
    if cfg is None:
        return 2
    push = criar_push(Path(__file__).resolve().parent.parent, cfg.sb_url, cfg.sb_key)
    if push is None:
        return 0
    fim = time.monotonic() + DURACAO
    while time.monotonic() < fim:
        avisar_chat(cfg.sb_url, cfg.sb_key, push)
        time.sleep(PASSO)
    return 0


if __name__ == "__main__":
    sys.exit(main())
