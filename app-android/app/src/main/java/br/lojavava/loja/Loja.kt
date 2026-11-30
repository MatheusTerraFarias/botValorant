package br.lojavava.loja

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Moeda VP (Valorant Points) — mesmo id de `valorant_bot/skins.py`. */
const val VP = "85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741"

/** Moeda KC (Kingdom Credits) dos acessórios. */
const val KC = "85ca954a-41f2-ce94-9b45-8ca3dd39a00d"

/** Tipo do acessório (ItemTypeID em minúsculas) → nome em pt-BR. */
val TIPOS: Map<String, String> = mapOf(
    "dd3bf334-87f3-40bd-b043-682a57a8dc3a" to "Chaveiro",
    "d5f120f8-ff8c-4aac-92ea-f2b5acbe9475" to "Spray",
    "3f296c07-64c3-494c-923b-fe692a4fa1bd" to "Card",
    "de7caa6b-adf7-4588-bbd1-143831e786c6" to "Título",
)

data class Oferta(val id: String, val preco: Int)

data class OfertaNoturna(
    val id: String,
    val preco: Int, // com desconto
    val precoOriginal: Int,
    val desconto: Int, // percentual
)

data class OfertaAcessorio(val id: String, val tipo: String, val preco: Int)

data class Loja(
    val diaria: List<Oferta>,
    val diariaSegundos: Long,
    val mercado: List<OfertaNoturna>?,
    val mercadoSegundos: Long,
    val acessorios: List<OfertaAcessorio>?,
    val acessoriosSegundos: Long,
)

private fun JsonObject.obj(chave: String): JsonObject? =
    this[chave]?.takeUnless { it is JsonNull }?.jsonObject

private fun JsonObject.segundos(chave: String): Long =
    this[chave]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull ?: 0L

private fun JsonObject.texto(chave: String): String = getValue(chave).jsonPrimitive.content

private fun primeiraRecompensa(offer: JsonObject): JsonObject =
    offer.getValue("Rewards").jsonArray[0].jsonObject

/** Lê o JSON do storefront v3, como `parse_loja`/`parse_mercado`/`parse_acessorios`. */
fun parseLoja(json: JsonObject): Loja {
    val painel = json.getValue("SkinsPanelLayout").jsonObject
    val diaria = painel.getValue("SingleItemStoreOffers").jsonArray.map {
        val o = it.jsonObject
        Oferta(
            primeiraRecompensa(o).texto("ItemID").lowercase(),
            o.getValue("Cost").jsonObject.getValue(VP).jsonPrimitive.int,
        )
    }

    val bonus = json.obj("BonusStore")
    val ofertasBonus = bonus?.get("BonusStoreOffers")?.takeUnless { it is JsonNull }?.jsonArray
    val mercado = ofertasBonus?.takeIf { it.isNotEmpty() }?.map {
        val o = it.jsonObject
        val offer = o.getValue("Offer").jsonObject
        OfertaNoturna(
            primeiraRecompensa(offer).texto("ItemID").lowercase(),
            o.getValue("DiscountCosts").jsonObject.getValue(VP).jsonPrimitive.int,
            offer.getValue("Cost").jsonObject.getValue(VP).jsonPrimitive.int,
            // Math.rint arredonda meio para o par, igual ao round() do Python.
            Math.rint(o.getValue("DiscountPercent").jsonPrimitive.double).toInt(),
        )
    }

    val acessoriosLoja = json.obj("AccessoryStore")
    val ofertasAcessorio = acessoriosLoja?.get("AccessoryStoreOffers")
        ?.takeUnless { it is JsonNull }?.jsonArray
    val acessorios = ofertasAcessorio?.takeIf { it.isNotEmpty() }?.map {
        val offer = it.jsonObject.getValue("Offer").jsonObject
        val recompensa = primeiraRecompensa(offer)
        OfertaAcessorio(
            recompensa.texto("ItemID").lowercase(),
            recompensa.texto("ItemTypeID").lowercase(),
            offer.getValue("Cost").jsonObject.getValue(KC).jsonPrimitive.int,
        )
    }

    return Loja(
        diaria = diaria,
        diariaSegundos = painel.segundos("SingleItemOffersRemainingDurationInSeconds"),
        mercado = mercado,
        mercadoSegundos = if (mercado == null) 0L
        else bonus?.segundos("BonusStoreRemainingDurationInSeconds") ?: 0L,
        acessorios = acessorios,
        acessoriosSegundos = if (acessorios == null) 0L
        else acessoriosLoja?.segundos("AccessoryStoreRemainingDurationInSeconds") ?: 0L,
    )
}
