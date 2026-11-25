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
