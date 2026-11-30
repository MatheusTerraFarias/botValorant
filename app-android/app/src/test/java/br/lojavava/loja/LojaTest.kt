package br.lojavava.loja

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LojaTest {
    private fun fixture(nome: String): JsonObject {
        val texto = javaClass.classLoader!!.getResource(nome)!!.readText()
        return Json.parseToJsonElement(texto).jsonObject
    }

    @Test
    fun parseLojaCompleta() {
        val loja = parseLoja(fixture("storefront_completo.json"))

        assertEquals(
            listOf(
                Oferta("aaaaaaaa-0000-0000-0000-000000000001", 875),
                Oferta("aaaaaaaa-0000-0000-0000-000000000002", 1275),
                Oferta("aaaaaaaa-0000-0000-0000-000000000003", 1775),
                Oferta("aaaaaaaa-0000-0000-0000-000000000004", 2175),
            ),
            loja.diaria,
        )
        assertEquals(43200L, loja.diariaSegundos)

        assertEquals(
            listOf(
                OfertaNoturna("bbbbbbbb-0000-0000-0000-000000000001", 1147, 1775, 35),
                OfertaNoturna("bbbbbbbb-0000-0000-0000-000000000002", 824, 1275, 35),
            ),
            loja.mercado,
        )
        assertEquals(500000L, loja.mercadoSegundos)

        assertEquals(
            listOf(
                OfertaAcessorio("cccccccc-0000-0000-0000-000000000001", "dd3bf334-87f3-40bd-b043-682a57a8dc3a", 4000),
                OfertaAcessorio("cccccccc-0000-0000-0000-000000000002", "d5f120f8-ff8c-4aac-92ea-f2b5acbe9475", 2000),
                OfertaAcessorio("cccccccc-0000-0000-0000-000000000003", "3f296c07-64c3-494c-923b-fe692a4fa1bd", 2500),
                OfertaAcessorio("cccccccc-0000-0000-0000-000000000004", "de7caa6b-adf7-4588-bbd1-143831e786c6", 1500),
            ),
            loja.acessorios,
        )
        assertEquals(200000L, loja.acessoriosSegundos)
    }

    @Test
    fun parseLojaMinima() {
        val loja = parseLoja(fixture("storefront_minimo.json"))
        assertEquals(1, loja.diaria.size)
        assertEquals(1000L, loja.diariaSegundos)
        assertNull(loja.mercado)
        assertNull(loja.acessorios)
    }

    @Test
    fun mercadoComListaVaziaEhNulo() {
        val base = fixture("storefront_minimo.json")
        val json = JsonObject(
            base + ("BonusStore" to JsonObject(
                mapOf("BonusStoreOffers" to JsonArray(emptyList()))
            ))
        )
        assertNull(parseLoja(json).mercado)
    }

    @Test
    fun tiposConhecidos() {
        assertEquals("Chaveiro", TIPOS["dd3bf334-87f3-40bd-b043-682a57a8dc3a"])
        assertEquals("Título", TIPOS["de7caa6b-adf7-4588-bbd1-143831e786c6"])
    }
}
