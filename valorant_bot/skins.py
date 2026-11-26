from dataclasses import dataclass

import requests

VP = "85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741"
CATALOGO_URL = "https://valorant-api.com/v1/weapons/skinlevels?language=pt-BR"


@dataclass
class Skin:
    nome: str
    imagem: str | None


@dataclass
class Oferta:
    skin_id: str
    preco: int


def catalogo() -> dict[str, Skin]:
    resp = requests.get(CATALOGO_URL, timeout=15)
    resp.raise_for_status()
    return {
        item["uuid"].lower(): Skin(item["displayName"], item.get("displayIcon"))
        for item in resp.json()["data"]
    }


def parse_loja(storefront: dict) -> list[Oferta]:
    ofertas = storefront["SkinsPanelLayout"]["SingleItemStoreOffers"]
    return [
        Oferta(o["Rewards"][0]["ItemID"].lower(), o["Cost"][VP]) for o in ofertas
    ]


@dataclass
class OfertaNoturna:
    skin_id: str
    preco: int  # com desconto
    preco_original: int
    desconto: int  # percentual


def parse_mercado(storefront: dict) -> tuple[list[OfertaNoturna], int] | None:
    """Ofertas do Mercado noturno e segundos restantes; None se nao estiver ativo."""
    bonus = storefront.get("BonusStore")
    if not bonus or not bonus.get("BonusStoreOffers"):
        return None
    ofertas = [
        OfertaNoturna(
            o["Offer"]["Rewards"][0]["ItemID"].lower(),
            o["DiscountCosts"][VP],
            o["Offer"]["Cost"][VP],
            int(round(float(o["DiscountPercent"]))),
        )
        for o in bonus["BonusStoreOffers"]
    ]
    return ofertas, int(bonus.get("BonusStoreRemainingDurationInSeconds", 0))


KC = "85ca954a-41f2-ce94-9b45-8ca3dd39a00d"
TIPOS = {
    "dd3bf334-87f3-40bd-b043-682a57a8dc3a": "Chaveiro",
    "d5f120f8-ff8c-4aac-92ea-f2b5acbe9475": "Spray",
    "3f296c07-64c3-494c-923b-fe692a4fa1bd": "Card",
    "de7caa6b-adf7-4588-bbd1-143831e786c6": "Título",
}
_API = "https://valorant-api.com/v1/"


@dataclass
class OfertaAcessorio:
    item_id: str
    tipo_id: str
    preco: int  # em KC


@dataclass
class Acessorio:
    nome: str
    imagem: str | None
    tipo: str
    imagem_vertical: str | None = None


def parse_acessorios(storefront: dict) -> tuple[list[OfertaAcessorio], int] | None:
    """Ofertas da loja de acessorios e segundos restantes; None se ausente/vazia."""
    loja = storefront.get("AccessoryStore")
    if not loja or not loja.get("AccessoryStoreOffers"):
        return None
    ofertas = []
    for o in loja["AccessoryStoreOffers"]:
        offer = o["Offer"]
        recompensa = offer["Rewards"][0]
        ofertas.append(
            OfertaAcessorio(
                recompensa["ItemID"].lower(),
                recompensa["ItemTypeID"].lower(),
                offer["Cost"][KC],
            )
        )
    return ofertas, int(loja.get("AccessoryStoreRemainingDurationInSeconds", 0))


def _dados(endpoint: str) -> list[dict]:
    resp = requests.get(f"{_API}{endpoint}?language=pt-BR", timeout=15)
    resp.raise_for_status()
    return resp.json()["data"]


def catalogo_acessorios() -> dict[str, Acessorio]:
    """Nome/imagem dos acessorios por uuid; levanta se algum endpoint falhar."""
    cat: dict[str, Acessorio] = {}
    for i in _dados("buddies/levels"):
        cat[i["uuid"].lower()] = Acessorio(
            i["displayName"], i.get("displayIcon"), TIPOS["dd3bf334-87f3-40bd-b043-682a57a8dc3a"]
        )
    for i in _dados("sprays"):
        cat[i["uuid"].lower()] = Acessorio(
            i["displayName"],
            i.get("fullTransparentIcon") or i.get("displayIcon"),
            TIPOS["d5f120f8-ff8c-4aac-92ea-f2b5acbe9475"],
        )
    for i in _dados("playercards"):
        cat[i["uuid"].lower()] = Acessorio(
            i["displayName"],
            i.get("wideArt") or i.get("displayIcon"),
            TIPOS["3f296c07-64c3-494c-923b-fe692a4fa1bd"],
            i.get("largeArt"),
        )
    for i in _dados("playertitles"):
        cat[i["uuid"].lower()] = Acessorio(
            i.get("titleText") or i["displayName"],
            None,
            TIPOS["de7caa6b-adf7-4588-bbd1-143831e786c6"],
        )
    return cat
