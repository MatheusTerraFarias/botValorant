"""Cliente minimo para a API REST do Wuzapi."""
import base64

import requests

TIMEOUT_DOWNLOAD = 15
TIMEOUT_WUZAPI = 30


class Wuzapi:
    def __init__(self, base_url: str, token: str):
        self.base_url = base_url.rstrip("/")
        self._session = requests.Session()
        self._session.headers["Token"] = token

    def _post(self, caminho: str, payload: dict) -> None:
        resp = self._session.post(
            f"{self.base_url}{caminho}", json=payload, timeout=TIMEOUT_WUZAPI
        )
        try:
            dados = resp.json()
        except ValueError:
            dados = {}
        if not isinstance(dados, dict):
            dados = {}
        if resp.status_code != 200 or dados.get("success") is False:
            erro = dados.get("error") or resp.text[:200]
            raise RuntimeError(f"Wuzapi {caminho} falhou (HTTP {resp.status_code}): {erro}")

    def texto(self, destino: str, msg: str) -> None:
        self._post("/chat/send/text", {"Phone": destino, "Body": msg})

    def imagem(self, destino: str, url_imagem: str, legenda: str) -> None:
        try:
            r = requests.get(url_imagem, timeout=TIMEOUT_DOWNLOAD)
            r.raise_for_status()
        except requests.RequestException:
            self.texto(destino, legenda)
            return
        mime = r.headers.get("Content-Type", "").split(";")[0].strip()
        if not mime.startswith("image/"):
            mime = "image/png"
        self.imagem_bytes(destino, r.content, legenda, mime)

    def imagem_bytes(
        self, destino: str, dados: bytes, legenda: str, mime: str = "image/jpeg"
    ) -> None:
        b64 = base64.b64encode(dados).decode()
        self._post(
            "/chat/send/image",
            {"Phone": destino, "Image": f"data:{mime};base64,{b64}", "Caption": legenda},
        )
