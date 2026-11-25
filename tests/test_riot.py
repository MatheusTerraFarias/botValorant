import json

import pytest
import requests
import responses

from valorant_bot import riot
from valorant_bot.riot import CookieExpirado, RiotBloqueou, buscar_loja, reauth

AUTHORIZE = "https://auth.riotgames.com/authorize"
ENTITLEMENTS = "https://entitlements.auth.riotgames.com/api/token/v1"
USERINFO = "https://auth.riotgames.com/userinfo"
VERSION = "https://valorant-api.com/v1/version"
STORE = "https://pd.na.a.pvp.net/store/v3/storefront/PUUID-1"

LOCATION_OK = (
    "https://playvalorant.com/opt_in#access_token=TOKEN123&scope=openid"
    "&token_type=Bearer&expires_in=3600"
)


def _mock_authorize(location=LOCATION_OK, status=303, headers=None):
    h = {"Location": location}
    h.update(headers or {})
    responses.add(responses.GET, AUTHORIZE, status=status, headers=h)


@responses.activate
def test_reauth_extrai_token_do_location():
    _mock_authorize()
    token, ssid = reauth("ORIGINAL")
    assert token == "TOKEN123"
    assert ssid == "ORIGINAL"
    req = responses.calls[0].request
    assert "ssid=ORIGINAL" in req.headers["Cookie"]
    assert "Mozilla" in req.headers["User-Agent"]
    assert "client_id=play-valorant-web-prod" in req.url


@responses.activate
def test_reauth_sem_token_levanta_cookie_expirado():
    _mock_authorize(
        "https://authenticate.riotgames.com/login?client_id=play-valorant-web-prod"
    )
    with pytest.raises(CookieExpirado):
        reauth("EXPIRADO")


@responses.activate
def test_reauth_2xx_sem_location_levanta_riot_bloqueou():
    responses.add(responses.GET, AUTHORIZE, status=200, body="ok")
    with pytest.raises(RiotBloqueou, match="status 200"):
        reauth("X")


@responses.activate
def test_reauth_erro_http_levanta_http_error():
    responses.add(responses.GET, AUTHORIZE, status=500)
    with pytest.raises(requests.HTTPError):
        reauth("X")


@responses.activate
def test_reauth_devolve_ssid_novo_do_set_cookie():
    _mock_authorize(
        headers={"Set-Cookie": "ssid=NOVO; Path=/; Domain=auth.riotgames.com"}
    )
    token, ssid = reauth("ORIGINAL")
    assert token == "TOKEN123"
    assert ssid == "NOVO"


@responses.activate
def test_buscar_loja_encadeia_chamadas():
    _mock_authorize(
        headers={"Set-Cookie": "ssid=NOVO; Path=/; Domain=auth.riotgames.com"}
    )
    responses.add(
        responses.POST, ENTITLEMENTS, json={"entitlements_token": "ENT456"}
    )
    responses.add(responses.GET, USERINFO, json={"sub": "PUUID-1"})
    responses.add(
        responses.GET,
        VERSION,
        json={"data": {"riotClientVersion": "release-10.00-shipping-1-1"}},
    )
    loja = {"SkinsPanelLayout": {"SingleItemOffers": ["a", "b", "c", "d"]}}
    responses.add(responses.POST, STORE, json=loja)

    resultado, ssid = buscar_loja("ORIGINAL")

    assert resultado == loja
    assert ssid == "NOVO"

    calls = {(c.request.method, c.request.url.split("?")[0]): c.request for c in responses.calls}
    ent = calls[("POST", ENTITLEMENTS)]
    assert ent.headers["Authorization"] == "Bearer TOKEN123"
    assert json.loads(ent.body) == {}
    assert calls[("GET", USERINFO)].headers["Authorization"] == "Bearer TOKEN123"

    store = calls[("POST", STORE)]
    assert store.headers["Authorization"] == "Bearer TOKEN123"
    assert store.headers["X-Riot-Entitlements-JWT"] == "ENT456"
    assert store.headers["X-Riot-ClientVersion"] == "release-10.00-shipping-1-1"
    assert store.headers["X-Riot-ClientPlatform"] == riot.CLIENT_PLATFORM
    assert json.loads(store.body) == {}
