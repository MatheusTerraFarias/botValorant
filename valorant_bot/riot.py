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
STORE_URL = "https://pd.na.a.pvp.net/store/v3/storefront/{puuid}"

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


def buscar_loja(ssid: str) -> tuple[dict, str]:
    """Devolve (json_da_loja, ssid_atual)."""
    token, ssid_atual = reauth(ssid)
    auth = {"Authorization": f"Bearer {token}"}

    r = requests.post(ENTITLEMENTS_URL, headers=auth, json={}, timeout=TIMEOUT)
    r.raise_for_status()
    entitlements = r.json()["entitlements_token"]

    r = requests.get(USERINFO_URL, headers=auth, timeout=TIMEOUT)
    r.raise_for_status()
    puuid = r.json()["sub"]

    r = requests.get(VERSION_URL, timeout=TIMEOUT)
    r.raise_for_status()
    versao = r.json()["data"]["riotClientVersion"]

    r = requests.post(
        STORE_URL.format(puuid=puuid),
        headers={
            **auth,
            "X-Riot-Entitlements-JWT": entitlements,
            "X-Riot-ClientVersion": versao,
            "X-Riot-ClientPlatform": CLIENT_PLATFORM,
        },
        json={},
        timeout=TIMEOUT,
    )
    r.raise_for_status()
    return r.json(), ssid_atual
