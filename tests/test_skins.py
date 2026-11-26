import responses

from valorant_bot.skins import (
    KC,
    TIPOS,
    VP,
    Acessorio,
    Oferta,
    OfertaAcessorio,
    OfertaNoturna,
    catalogo,
    catalogo_acessorios,
    parse_acessorios,
    parse_loja,
    parse_mercado,
)

URL = "https://valorant-api.com/v1/weapons/skinlevels?language=pt-BR"


def _oferta(item_id, preco):
    return {"Rewards": [{"ItemID": item_id}], "Cost": {VP: preco}}


def test_parse_loja_extrai_quatro_ofertas():
    loja = {
        "SkinsPanelLayout": {
            "SingleItemStoreOffers": [
                _oferta("ABC", 1775),
                _oferta("def", 875),
                _oferta("GHI", 2175),
                _oferta("jkl", 1275),
            ]
        }
    }
    assert parse_loja(loja) == [
        Oferta("abc", 1775),
        Oferta("def", 875),
        Oferta("ghi", 2175),
        Oferta("jkl", 1275),
    ]


@responses.activate
def test_catalogo_indexa_por_uuid_minusculo():
    responses.add(
        responses.GET,
        URL,
        json={"data": [{"uuid": "ABC", "displayName": "Vandal Prime", "displayIcon": "http://img/x.png"}]},
    )
    skins = catalogo()
    assert skins["abc"].nome == "Vandal Prime"
    assert skins["abc"].imagem == "http://img/x.png"


def _bonus(item_id, original, desconto, pct):
    return {
        "BonusOfferID": "x",
        "Offer": {"OfferID": "o", "Cost": {VP: original}, "Rewards": [{"ItemID": item_id}]},
        "DiscountPercent": pct,
        "DiscountCosts": {VP: desconto},
        "IsSeen": False,
    }


def test_parse_mercado_le_seis_ofertas():
    loja = {
        "BonusStore": {
            "BonusStoreOffers": [_bonus(f"ID{i}", 1775, 1154, 35) for i in range(6)],
            "BonusStoreRemainingDurationInSeconds": 86400,
        }
    }
    ofertas, restante = parse_mercado(loja)
    assert restante == 86400
    assert len(ofertas) == 6
    assert ofertas[0] == OfertaNoturna("id0", 1154, 1775, 35)


def test_parse_mercado_desconto_float_vira_int():
    loja = {"BonusStore": {"BonusStoreOffers": [_bonus("ID", 1775, 1154, 35.0)]}}
    ofertas, _ = parse_mercado(loja)
    assert ofertas[0].desconto == 35
    assert isinstance(ofertas[0].desconto, int)


def test_parse_mercado_sem_bonus_store_none():
    assert parse_mercado({"SkinsPanelLayout": {}}) is None
    assert parse_mercado({"BonusStore": None}) is None
    assert parse_mercado({"BonusStore": {"BonusStoreOffers": []}}) is None


T_CHAVEIRO = "dd3bf334-87f3-40bd-b043-682a57a8dc3a"
T_SPRAY = "d5f120f8-ff8c-4aac-92ea-f2b5acbe9475"
T_CARD = "3f296c07-64c3-494c-923b-fe692a4fa1bd"
T_TITULO = "de7caa6b-adf7-4588-bbd1-143831e786c6"


def _acc(item_id, tipo, preco):
    return {"Offer": {"Cost": {KC: preco}, "Rewards": [{"ItemTypeID": tipo, "ItemID": item_id}]}}


def test_parse_acessorios_le_quatro_ofertas():
    loja = {
        "AccessoryStore": {
            "AccessoryStoreOffers": [
                _acc("AAA", T_CHAVEIRO, 1000),
                _acc("bbb", T_SPRAY, 600),
                _acc("CCC", T_CARD, 800),
                _acc("ddd", T_TITULO, 500),
            ],
            "AccessoryStoreRemainingDurationInSeconds": 432000,
        }
    }
    ofertas, restante = parse_acessorios(loja)
    assert restante == 432000
    assert ofertas == [
        OfertaAcessorio("aaa", T_CHAVEIRO, 1000),
        OfertaAcessorio("bbb", T_SPRAY, 600),
        OfertaAcessorio("ccc", T_CARD, 800),
        OfertaAcessorio("ddd", T_TITULO, 500),
    ]


def test_parse_acessorios_ausente_none():
    assert parse_acessorios({}) is None
    assert parse_acessorios({"AccessoryStore": None}) is None
    assert parse_acessorios({"AccessoryStore": {"AccessoryStoreOffers": []}}) is None


@responses.activate
def test_catalogo_acessorios_indexa_os_quatro_tipos():
    base = "https://valorant-api.com/v1/"
    responses.add(responses.GET, base + "buddies/levels?language=pt-BR",
                  json={"data": [{"uuid": "AA", "displayName": "Chav", "displayIcon": "http://i/b"}]})
    responses.add(responses.GET, base + "sprays?language=pt-BR",
                  json={"data": [{"uuid": "BB", "displayName": "Spr", "displayIcon": "http://i/s",
                                  "fullTransparentIcon": "http://i/sf"},
                                 {"uuid": "BC", "displayName": "Spr2", "displayIcon": "http://i/s2",
                                  "fullTransparentIcon": None}]})
    responses.add(responses.GET, base + "playercards?language=pt-BR",
                  json={"data": [{"uuid": "CC", "displayName": "Card", "displayIcon": "http://i/c",
                                  "wideArt": "http://i/cw", "largeArt": "http://i/cl"}]})
    responses.add(responses.GET, base + "playertitles?language=pt-BR",
                  json={"data": [{"uuid": "DD", "displayName": "Tit", "titleText": "Titulo Texto"},
                                 {"uuid": "DE", "displayName": "Tit2", "titleText": None}]})
    cat = catalogo_acessorios()
    assert cat["aa"] == Acessorio("Chav", "http://i/b", "Chaveiro")
    assert cat["bb"] == Acessorio("Spr", "http://i/sf", "Spray")
    assert cat["bc"].imagem == "http://i/s2"
    assert cat["cc"] == Acessorio("Card", "http://i/cw", "Card", "http://i/cl")
    assert cat["dd"] == Acessorio("Titulo Texto", None, "Título")
    assert cat["de"].nome == "Tit2"
    assert TIPOS[T_TITULO] == "Título"


@responses.activate
def test_catalogo_acessorios_falha_de_um_endpoint_levanta():
    import pytest
    import requests

    base = "https://valorant-api.com/v1/"
    for ep in ("buddies/levels", "sprays", "playercards"):
        responses.add(responses.GET, base + ep + "?language=pt-BR", json={"data": []})
    responses.add(responses.GET, base + "playertitles?language=pt-BR", status=500)
    with pytest.raises(requests.HTTPError):
        catalogo_acessorios()
