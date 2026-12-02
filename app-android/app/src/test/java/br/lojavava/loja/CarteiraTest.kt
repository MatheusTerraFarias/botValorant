package br.lojavava.loja

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class CarteiraTest {
    private fun json(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test
    fun leAsTresMoedas() {
        val c = parseCarteira(
            json(
                """{"Balances":{
                    "85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741":1234,
                    "e59aa87c-4cbf-517a-5983-6e81511be9b7":20,
                    "85ca954a-41f2-ce94-9b45-8ca3dd39a00d":3000}}""",
            ),
        )
        assertEquals(Carteira(vp = 1234, radianita = 20, kc = 3000), c)
    }

    @Test
    fun balancesVazioEhZero() {
        assertEquals(Carteira(0, 0, 0), parseCarteira(json("""{"Balances":{}}""")))
    }

    @Test
    fun moedaAusenteEhZero() {
        assertEquals(
            Carteira(500, 0, 0),
            parseCarteira(json("""{"Balances":{"85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741":500}}""")),
        )
        assertEquals(Carteira(0, 0, 0), parseCarteira(json("""{}""")))
    }

    @Test
    fun quantasCabemPelasMaisBaratas() {
        assertEquals(2, quantasCabem(3000, listOf(1775, 875, 2175, 1275)))
        assertEquals(0, quantasCabem(0, listOf(1775, 875, 2175, 1275)))
        assertEquals(4, quantasCabem(10_000, listOf(1775, 875, 2175, 1275)))
        assertEquals(0, quantasCabem(500, emptyList()))
    }
}
