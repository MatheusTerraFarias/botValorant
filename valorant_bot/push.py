"""Notificações empurradas (FCM) para os celulares do app: o bot só dispara um "acorda", e o app decide o que mostrar."""
import logging
import os
from pathlib import Path

import requests

log = logging.getLogger(__name__)

TIMEOUT = 15
ESCOPO = "https://www.googleapis.com/auth/firebase.messaging"
TIPO_LOJA = "loja"
TIPO_ATUALIZACAO = "atualizacao"
TIPO_LOGIN = "login"
TIPO_CONTA_NOVA = "conta_nova"
TIPO_GALERA_ENTROU = "galera_entrou"
TIPO_CHAT = "chat"

OK = "ok"
INVALIDO = "invalido"  # o token não existe mais (app desinstalado): sai da tabela
ERRO = "erro"


class Fcm:
    """Envia mensagens de dados (sem texto) pelo FCM HTTP v1, com a chave da conta de serviço."""

    def __init__(self, credenciais, projeto: str, sessao=None):
        self._cred = credenciais
        self._projeto = projeto
        self._s = sessao or requests.Session()

    @classmethod
    def do_arquivo(cls, caminho: str) -> "Fcm":
        from google.oauth2 import service_account

        cred = service_account.Credentials.from_service_account_file(caminho, scopes=[ESCOPO])
        return cls(cred, cred.project_id)

    def _bearer(self) -> str:
        if not self._cred.valid:
            from google.auth.transport.requests import Request

            self._cred.refresh(Request())
        return self._cred.token

    def enviar(self, token: str, tipo: str) -> str:
        """Manda {"tipo": tipo} em prioridade alta; devolve OK, INVALIDO ou ERRO (nunca levanta)."""
        corpo = {"message": {"token": token, "data": {"tipo": tipo}, "android": {"priority": "HIGH"}}}
        try:
            r = self._s.post(
                f"https://fcm.googleapis.com/v1/projects/{self._projeto}/messages:send",
                json=corpo,
                headers={"Authorization": f"Bearer {self._bearer()}"},
                timeout=TIMEOUT,
            )
        except Exception as e:
            log.warning("Falha ao enviar o aviso: %s", type(e).__name__)
            return ERRO
        if r.status_code == 200:
            return OK
        if r.status_code in (400, 404):
            erro = ""
            try:
                erro = r.json().get("error", {}).get("status", "")
            except Exception:
                pass
            if erro in ("NOT_FOUND", "INVALID_ARGUMENT", "UNREGISTERED"):
                return INVALIDO
        log.warning("FCM respondeu %s", r.status_code)
        return ERRO


class RepoDispositivos:
    """Os tokens dos celulares (tabela dispositivos)."""

    def __init__(self, url: str, key: str):
        self._base = url.rstrip("/") + "/rest/v1/dispositivos"
        self._s = requests.Session()
        self._s.headers.update({"apikey": key, "Authorization": f"Bearer {key}"})

    def tokens(self, conta_id: str | None = None, so_admins: bool = False) -> list[str]:
        """Tokens dos celulares de contas ativas (conta nova, pausada ou aguardando aprovação não recebe); com [conta_id], só dela, mesmo fora da principal; [so_admins], só de quem administra."""
        params = {"select": "token,contas!inner(ativo)", "contas.ativo": "eq.true"}
        if conta_id:
            params = {"select": "token", "conta_id": f"eq.{conta_id}"}
        if so_admins:
            params["contas.pode_notificar"] = "eq.true"
        r = self._s.get(
            self._base,
            params=params,
            timeout=TIMEOUT,
        )
        r.raise_for_status()
        return [linha["token"] for linha in r.json()]

    def remover(self, token: str) -> None:
        r = self._s.delete(self._base, params={"token": f"eq.{token}"}, timeout=TIMEOUT)
        r.raise_for_status()


def empurrar(fcm, dispositivos, tipo: str, conta_id: str | None = None) -> tuple[int, int]:
    """Avisa todos os celulares (ou só os de [conta_id]; "conta_nova", só quem administra); apaga os tokens mortos. Devolve (enviados, removidos). Nunca levanta."""
    try:
        tokens = dispositivos.tokens(conta_id, so_admins=tipo == TIPO_CONTA_NOVA)
    except Exception as e:
        log.warning("Não consegui ler os celulares: %s", type(e).__name__)
        return 0, 0
    enviados = removidos = 0
    for token in tokens:
        resultado = fcm.enviar(token, tipo)
        if resultado == OK:
            enviados += 1
        elif resultado == INVALIDO:
            try:
                dispositivos.remover(token)
                removidos += 1
            except Exception as e:
                log.warning("Não consegui apagar um token morto: %s", type(e).__name__)
    log.info("Aviso '%s' empurrado para %d celular(es)%s", tipo, enviados, f"; {removidos} token(s) morto(s) apagado(s)" if removidos else "")
    return enviados, removidos


class Push:
    """O que o bot usa: o cliente FCM e a tabela de celulares juntos."""

    def __init__(self, fcm, dispositivos):
        self.fcm = fcm
        self.dispositivos = dispositivos

    def empurrar(self, tipo: str, conta_id: str | None = None) -> tuple[int, int]:
        return empurrar(self.fcm, self.dispositivos, tipo, conta_id)


def criar_push(raiz: Path, sb_url: str, sb_key: str) -> "Push | None":
    """Monta o Push se o arquivo da chave do Firebase existir (env FCM_CREDENCIAIS ou firebase-adminsdk.json); senão None."""
    caminho = Path(os.environ.get("FCM_CREDENCIAIS") or raiz / "firebase-adminsdk.json")
    if not caminho.is_file():
        log.info("Sem chave do Firebase (%s): notificações empurradas desligadas.", caminho.name)
        return None
    try:
        return Push(Fcm.do_arquivo(str(caminho)), RepoDispositivos(sb_url, sb_key))
    except Exception as e:
        log.warning("Chave do Firebase inválida: %s", type(e).__name__)
        return None
