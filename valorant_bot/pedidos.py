"""Pedidos de envio imediato feitos pelo painel (tabela pedidos_envio)."""
import logging
import sys
from pathlib import Path
from datetime import datetime, timedelta, timezone
from typing import Callable

import requests

from valorant_bot.config import carregar, configurar_logging
from valorant_bot.historico import RepoHistorico
from valorant_bot.main import rodar
from valorant_bot.push import TIPO_ATUALIZACAO, TIPO_CHAT, TIPO_CONTA_NOVA, TIPO_GALERA_ENTROU, criar_push
from valorant_bot.stats import RepoStats

log = logging.getLogger(__name__)

TIMEOUT = 15
MSG_FALHA = "Alguma conta falhou — veja o painel."
MSG_EXPIROU = "Expirou: o servidor não pegou o pedido a tempo."
EXPIRA_APOS = timedelta(minutes=10)


def _agora() -> str:
    return datetime.now(timezone.utc).isoformat()


class RepoPedidos:
    def __init__(self, url: str, key: str, tabela: str = "pedidos_envio", tipo: str | None = None):
        self._tipo = {"tipo": f"eq.{tipo}"} if tipo else {}
        self._base = url.rstrip("/") + f"/rest/v1/{tabela}"
        self._s = requests.Session()
        self._s.headers.update({
            "apikey": key,
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
        })

    def expirar_antigos(self, limite_iso: str) -> None:
        """Marca como erro os pedidos pendentes criados antes do limite."""
        r = self._s.patch(
            self._base,
            params={"status": "eq.pendente", "criado_em": f"lt.{limite_iso}", **self._tipo},
            json={"status": "erro", "terminado_em": _agora(), "msg": MSG_EXPIROU},
            headers={"Prefer": "return=minimal"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()

    def reivindicar_todos(self) -> list[int]:
        return [linha["id"] for linha in self.reivindicar()]

    def reivindicar(self) -> list[dict]:
        """Marca todos os pendentes como rodando (atômico) e devolve as linhas."""
        r = self._s.patch(
            self._base,
            params={"status": "eq.pendente", **self._tipo},
            json={"status": "rodando", "iniciado_em": _agora()},
            headers={"Prefer": "return=representation"},
            timeout=TIMEOUT,
        )
        r.raise_for_status()
        return r.json()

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
        repo_pedidos.expirar_antigos((datetime.now(timezone.utc) - EXPIRA_APOS).isoformat())
        ids = repo_pedidos.reivindicar_todos()
    except Exception as e:
        log.warning("Falha ao consultar pedidos: %s", type(e).__name__)
        return False
    if not ids:
        return False
    log.info("Pedidos %s: iniciando envio.", ids)
    try:
        rc = executar()
        ok, msg = (True, None) if rc == 0 else (False, MSG_FALHA)
    except Exception as e:
        log.error("Pedidos %s: erro ao executar: %s", ids, type(e).__name__)
        ok, msg = False, f"{type(e).__name__}: {e}"[:300]
    for id in ids:
        try:
            repo_pedidos.concluir(id, ok, msg)
        except Exception as e:
            log.error("Pedido %s: não consegui registrar o resultado: %s", id, type(e).__name__)
    log.info("Pedidos %s: %s.", ids, "feito" if ok else "erro")
    return True


def executar_push(push, tipo: str = TIPO_ATUALIZACAO) -> int:
    """Empurra o aviso para os celulares; 0 se pelo menos um recebeu (ou não há celular)."""
    enviados, _ = push.empurrar(tipo)
    return 0 if enviados > 0 or not push.dispositivos.tokens() else 1


def avisar_donos(repo_pedidos, push) -> None:
    """Alguém entrou numa galera própria: avisa só quem criou, uma vez mesmo que tenham entrado vários. Nunca levanta."""
    try:
        repo_pedidos.expirar_antigos((datetime.now(timezone.utc) - EXPIRA_APOS).isoformat())
        linhas = repo_pedidos.reivindicar()
        for conta_id in {linha["conta_id"] for linha in linhas if linha["conta_id"]}:
            push.empurrar(TIPO_GALERA_ENTROU, conta_id)
        for linha in linhas:
            repo_pedidos.concluir(linha["id"], True, None)
    except Exception as e:
        log.warning("Falha ao avisar quem criou a galera: %s", type(e).__name__)


def avisar_chat(url: str, key: str, push) -> None:
    """Apaga as mensagens com mais de 30 dias e avisa quem tem conversa nova (o banco escolhe quem e já marca). Nunca levanta."""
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
    historico = RepoHistorico(cfg.sb_url, cfg.sb_key)
    repo_stats = RepoStats(cfg.sb_url, cfg.sb_key)
    processar(
        RepoPedidos(cfg.sb_url, cfg.sb_key),
        lambda: rodar(cfg.repo, cfg.wpp, cfg.grupo, forcar_acessorios=True, historico=historico, stats=repo_stats),
    )
    # Avisos pedidos pelo app: versão nova (para todos) e alguém pediu para entrar na Galera (só quem administra).
    push = criar_push(Path(__file__).resolve().parent.parent, cfg.sb_url, cfg.sb_key)
    if push is not None:
        for tipo in (TIPO_ATUALIZACAO, TIPO_CONTA_NOVA):
            processar(RepoPedidos(cfg.sb_url, cfg.sb_key, "pedidos_push", tipo), lambda: executar_push(push, tipo))
        avisar_donos(RepoPedidos(cfg.sb_url, cfg.sb_key, "pedidos_push", TIPO_GALERA_ENTROU), push)
        avisar_chat(cfg.sb_url, cfg.sb_key, push)
    return 0


if __name__ == "__main__":
    sys.exit(main())
