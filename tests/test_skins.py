import responses

from valorant_bot.skins import VP, Oferta, catalogo, parse_loja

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
