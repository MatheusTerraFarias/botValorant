package br.lojavava.desejos

import br.lojavava.dados.Cofre
import br.lojavava.dados.FonteLoja
import br.lojavava.loja.Loja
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

private class MemoriaFalsa(override var ultimaLojaAvisada: Long = 0L) : MemoriaAviso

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

    @Test
    fun `mesma loja nunca avisa duas vezes`() = runTest {
        val avisos = mutableListOf<String>()
        val memoria = MemoriaFalsa()
        repeat(2) {
            avisarDesejos(
                LojaFalsa(), CofreFalso(), setOf(idNaLoja), { emptyMap() },
                memoria = memoria, agoraSegundos = { 100_000L + it * 120L },
            ) { avisos += it }
        }
        assertEquals(1, avisos.size)
        assertEquals(chaveDaLoja(100_000L, 1000L), memoria.ultimaLojaAvisada)
    }

    @Test
    fun `loja do dia seguinte avisa de novo`() = runTest {
        val avisos = mutableListOf<String>()
        val memoria = MemoriaFalsa()
        avisarDesejos(LojaFalsa(), CofreFalso(), setOf(idNaLoja), { emptyMap() }, memoria = memoria, agoraSegundos = { 100_000L }) {
            avisos += it
        }
        avisarDesejos(LojaFalsa(), CofreFalso(), setOf(idNaLoja), { emptyMap() }, memoria = memoria, agoraSegundos = { 186_400L }) {
            avisos += it
        }
        assertEquals(2, avisos.size)
    }

    @Test
    fun `falha nao marca a loja como avisada`() = runTest {
        val memoria = MemoriaFalsa()
        avisarDesejos(LojaFalsa(IOException()), CofreFalso(), setOf(idNaLoja), { emptyMap() }, memoria = memoria) {}
        assertEquals(0L, memoria.ultimaLojaAvisada)
    }

    @Test
    fun `chave da loja ignora alguns minutos de atraso`() {
        // Loja vira às 00:00 UTC; ler às 00:10 ou às 00:13 dá a mesma loja.
        val virada = 1_800_057_600L // múltiplo de 86400
        assertEquals(chaveDaLoja(virada - 86_400 + 600, 86_400 - 600), chaveDaLoja(virada - 86_400 + 780, 86_400 - 780 + 2))
        assertEquals(virada, chaveDaLoja(virada - 86_400 + 600, 86_400 - 600))
    }

    @Test
    fun `widget recebe a loja mesmo sem desejos`() = runTest {
        val lidas = mutableListOf<Loja>()
        val riot = LojaFalsa()
        val cofre = CofreFalso()
        avisarDesejos(riot, cofre, emptySet(), { emptyMap() }, aoLerLoja = { lidas += it }) {}
        assertEquals(1, lidas.size)
        assertEquals(875, lidas.single().diaria.single().preco)
        assertEquals("SSID-NOVO", cofre.ssid)
    }

    @Test
    fun `widget quebrado nao impede o aviso`() = runTest {
        val avisos = mutableListOf<String>()
        avisarDesejos(LojaFalsa(), CofreFalso(), setOf(idNaLoja), { emptyMap() }, aoLerLoja = { throw IOException() }) {
            avisos += it
        }
        assertEquals(1, avisos.size)
    }
}
