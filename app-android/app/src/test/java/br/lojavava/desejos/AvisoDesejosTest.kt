package br.lojavava.desejos

import br.lojavava.dados.Cofre
import br.lojavava.dados.FonteLoja
import br.lojavava.riot.CookieExpirado
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private fun storefront(): JsonObject = Json.parseToJsonElement(
    AvisoDesejosTest::class.java.classLoader!!.getResource("storefront_minimo.json")!!.readText(),
).jsonObject

private class LojaFalsa(val erro: Exception? = null, val renovado: String = "SSID-NOVO") : FonteLoja {
    var chamadas = 0
    override suspend fun buscarLoja(ssid: String): Pair<JsonObject, String> {
        chamadas++
        erro?.let { throw it }
        return storefront() to renovado
    }
}

private class CofreFalso(override var ssid: String? = "SSID-VELHO") : Cofre {
    override val chave: String? = "CHAVE"
    override fun limpar() {
        ssid = null
    }
}

class AvisoDesejosTest {
    private val idNaLoja = "aaaaaaaa-0000-0000-0000-000000000001"

    @Test
    fun `login vencido termina quieto sem notificar`() = runTest {
        val avisos = mutableListOf<String>()
        val cofre = CofreFalso()
        avisarDesejos(LojaFalsa(CookieExpirado()), cofre, setOf(idNaLoja), { emptyMap() }) { avisos += it }
        assertTrue(avisos.isEmpty())
        assertEquals("SSID-VELHO", cofre.ssid)
    }

    @Test
    fun `sem rede termina quieto sem notificar`() = runTest {
        val avisos = mutableListOf<String>()
        avisarDesejos(LojaFalsa(IOException("sem rede")), CofreFalso(), setOf(idNaLoja), { emptyMap() }) {
            avisos += it
        }
        assertTrue(avisos.isEmpty())
    }

    @Test
    fun `desejo na loja vira aviso com o nome e guarda o ssid renovado`() = runTest {
        val avisos = mutableListOf<String>()
        val cofre = CofreFalso()
        avisarDesejos(LojaFalsa(), cofre, setOf(idNaLoja, "outra"), { mapOf(idNaLoja to "Vandal Teste") }) {
            avisos += it
        }
        assertEquals(listOf("⭐ Vandal Teste está na sua loja hoje!"), avisos)
        assertEquals("SSID-NOVO", cofre.ssid)
    }

    @Test
    fun `catalogo fora do ar ainda avisa com nome generico`() = runTest {
        val avisos = mutableListOf<String>()
        avisarDesejos(LojaFalsa(), CofreFalso(), setOf(idNaLoja), { throw IOException() }) { avisos += it }
        assertEquals(listOf("⭐ Uma skin da sua lista está na sua loja hoje!"), avisos)
    }

    @Test
    fun `sem desejos ou sem ssid nem chama a Riot`() = runTest {
        val riot = LojaFalsa()
        val avisos = mutableListOf<String>()
        avisarDesejos(riot, CofreFalso(), emptySet(), { emptyMap() }) { avisos += it }
        avisarDesejos(riot, CofreFalso(ssid = null), setOf(idNaLoja), { emptyMap() }) { avisos += it }
        assertEquals(0, riot.chamadas)
        assertTrue(avisos.isEmpty())
    }
}
