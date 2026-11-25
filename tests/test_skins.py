import responses

from valorant_bot.skins import VP, Oferta, OfertaNoturna, catalogo, parse_loja, parse_mercado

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
