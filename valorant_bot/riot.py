"""Cliente da Riot: troca o cookie ssid por token e busca a loja diária."""
from urllib.parse import parse_qs, urlparse

import requests

AUTHORIZE_URL = (
    "https://auth.riotgames.com/authorize"
    "?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in"
    "&client_id=play-valorant-web-prod"
    "&response_type=token%20id_token&nonce=1&scope=account%20openid"
)
ENTITLEMENTS_URL = "https://entitlements.auth.riotgames.com/api/token/v1"
USERINFO_URL = "https://auth.riotgames.com/userinfo"
VERSION_URL = "https://valorant-api.com/v1/version"
PD_URL = "https://pd.na.a.pvp.net"
STORE_URL = PD_URL + "/store/v3/storefront/{puuid}"

CLIENT_PLATFORM = (
    "ew0KCSJwbGF0Zm9ybVR5cGUiOiAiUEMiLA0KCSJwbGF0Zm9ybU9TIjogIldpbmRvd3MiLA0KCSJwbGF0"
    "Zm9ybU9TVmVyc2lvbiI6ICIxMC4wLjE5MDQyLjEuMjU2LjY0Yml0IiwNCgkicGxhdGZvcm1DaGlwc2V0"
    "IjogIlVua25vd24iDQp9"
)
USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
)
TIMEOUT = 15


class CookieExpirado(Exception):
    """O cookie ssid não é mais válido; é preciso gerar um novo."""


class RiotBloqueou(Exception):
    """A Riot respondeu sem redirecionamento (2xx); possível bloqueio."""


def reauth(ssid: str) -> tuple[str, str]:
    """Troca o ssid por (access_token, ssid_atual)."""
    resp = requests.get(
        AUTHORIZE_URL,
        headers={"User-Agent": USER_AGENT, "Cookie": f"ssid={ssid}"},
        allow_redirects=False,
        timeout=TIMEOUT,
    )
    if not 300 <= resp.status_code < 400:
        resp.raise_for_status()
    location = resp.headers.get("Location")
    if not location:
        raise RiotBloqueou(
            f"Riot respondeu sem redirecionamento (status {resp.status_code}) — possível bloqueio"
        )
    fragmento = urlparse(location).fragment
    tokens = parse_qs(fragmento).get("access_token")
    if not tokens:
        raise CookieExpirado("Redirecionamento sem access_token: cookie ssid expirado.")
    return tokens[0], resp.cookies.get("ssid") or ssid


class Sessao:
    """Uma reautenticação por conta, reaproveitada pela loja e pelas estatísticas."""

    def __init__(self, token: str, ssid: str, entitlements: str, userinfo: dict, versao: str):
        self.token = token
        self.ssid = ssid
        self.entitlements = entitlements
        self.userinfo = userinfo
        self.puuid = userinfo["sub"]
        self.versao = versao

    def _headers(self) -> dict:
        return {
            "Authorization": f"Bearer {self.token}",
            "X-Riot-Entitlements-JWT": self.entitlements,
            "X-Riot-ClientVersion": self.versao,
            "X-Riot-ClientPlatform": CLIENT_PLATFORM,
        }

    def get(self, caminho: str) -> dict:
        """GET em pd.na.a.pvp.net (caminho começando com /)."""
        r = requests.get(PD_URL + caminho, headers=self._headers(), timeout=TIMEOUT)
        r.raise_for_status()
        return r.json()

    def loja(self) -> dict:
        r = requests.post(
            STORE_URL.format(puuid=self.puuid), headers=self._headers(), json={}, timeout=TIMEOUT
        )
        r.raise_for_status()
        return r.json()


def abrir_sessao(ssid: str) -> Sessao:
    """Reautentica e junta token, entitlements, userinfo (puuid/nick) e versão do cliente."""
    token, ssid_atual = reauth(ssid)
    auth = {"Authorization": f"Bearer {token}"}

    r = requests.post(ENTITLEMENTS_URL, headers=auth, json={}, timeout=TIMEOUT)
    r.raise_for_status()
    entitlements = r.json()["entitlements_token"]

    r = requests.get(USERINFO_URL, headers=auth, timeout=TIMEOUT)
    r.raise_for_status()
    userinfo = r.json()

    r = requests.get(VERSION_URL, timeout=TIMEOUT)
    r.raise_for_status()
    versao = r.json()["data"]["riotClientVersion"]
    return Sessao(token, ssid_atual, entitlements, userinfo, versao)


def buscar_loja(ssid: str) -> tuple[dict, str]:
    """Devolve (json_da_loja, ssid_atual)."""
    sessao = abrir_sessao(ssid)
    return sessao.loja(), sessao.ssid
