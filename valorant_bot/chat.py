"""Notificações do chat das galeras. Fica sempre ligado, olhando o banco de 2 em 2 segundos.

O cron tenta abrir um por minuto, e a trava (flock) só deixa entrar se o anterior caiu. Ao atualizar este arquivo no
servidor, encerre o que está rodando: o cron abre o novo."""
import logging
import sys
import time
from pathlib import Path

import requests

from valorant_bot.config import carregar, configurar_logging
from valorant_bot.push import TIPO_CHAT, criar_push

log = logging.getLogger(__name__)

TIMEOUT = 15
PASSO = 2


def avisar_chat(url: str, key: str, push, sessao=requests) -> None:
    """Apaga as mensagens com mais de 30 dias e avisa quem tem mensagem nova (o banco escolhe quem e já marca). Nunca levanta."""
    try:
        r = sessao.post(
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
    sessao = requests.Session()  # reaproveita a conexão
    while True:
        avisar_chat(cfg.sb_url, cfg.sb_key, push, sessao)
        time.sleep(PASSO)


if __name__ == "__main__":
    sys.exit(main())
