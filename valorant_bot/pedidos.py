"""Pedidos de envio imediato feitos pelo painel (tabela pedidos_envio)."""
import logging
import sys
from datetime import datetime, timezone
from typing import Callable

import requests

from valorant_bot.config import carregar, configurar_logging
from valorant_bot.main import rodar

log = logging.getLogger(__name__)

TIMEOUT = 15
MSG_FALHA = "Alguma conta falhou — veja o painel."


def _agora() -> str:
    return datetime.now(timezone.utc).isoformat()


class RepoPedidos:
    def __init__(self, url: str, key: str):
        self._base = url.rstrip("/") + "/rest/v1/pedidos_envio"
        self._s = requests.Session()
        self._s.headers.update({
            "apikey": key,
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
        })

    def proximo_pendente(self) -> dict | None:
        r = self._s.get(
            self._base,
            params={"status": "eq.pendente", "order": "criado_em.asc", "limit": "1"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()
        linhas = r.json()
        return linhas[0] if linhas else None

    def reivindicar(self, id: int) -> bool:
        """Marca como rodando só se ainda estiver pendente (evita execução dupla)."""
        r = self._s.patch(
            self._base,
            params={"id": f"eq.{id}", "status": "eq.pendente"},
            json={"status": "rodando", "iniciado_em": _agora()},
            headers={"Prefer": "return=representation"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()
        return len(r.json()) == 1

    def concluir(self, id: int, ok: bool, msg: str | None) -> None:
        r = self._s.patch(
            self._base,
            params={"id": f"eq.{id}"},
            json={"status": "feito" if ok else "erro", "terminado_em": _agora(), "msg": msg},
            headers={"Prefer": "return=minimal"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()


def processar(repo_pedidos, executar: Callable[[], int]) -> bool:
    try:
        pedido = repo_pedidos.proximo_pendente()
        if pedido is None:
            return False
        id = pedido["id"]
        if not repo_pedidos.reivindicar(id):
            return False
    except Exception as e:
        log.warning("Falha ao consultar pedidos: %s", type(e).__name__)
        return False
    log.info("Pedido %s: iniciando envio.", id)
    try:
        rc = executar()
        ok, msg = (True, None) if rc == 0 else (False, MSG_FALHA)
    except Exception as e:
        log.error("Pedido %s: erro ao executar: %s", id, type(e).__name__)
        ok, msg = False, f"{type(e).__name__}: {e}"[:300]
    try:
        repo_pedidos.concluir(id, ok, msg)
    except Exception as e:
        log.error("Pedido %s: não consegui registrar o resultado: %s", id, type(e).__name__)
        return True
    log.info("Pedido %s: %s.", id, "feito" if ok else "erro")
    return True


def main() -> int:
    configurar_logging()
    cfg = carregar()
    if cfg is None:
        return 2
    processar(RepoPedidos(cfg.sb_url, cfg.sb_key), lambda: rodar(cfg.repo, cfg.wpp, cfg.grupo))
    return 0


if __name__ == "__main__":
    sys.exit(main())
