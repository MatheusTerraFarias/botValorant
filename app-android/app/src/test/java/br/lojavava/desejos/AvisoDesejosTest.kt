package br.lojavava.desejos

import br.lojavava.dados.Cofre
import br.lojavava.dados.FonteLoja
import br.lojavava.loja.Loja
import br.lojavava.loja.OfertaNoturna
import br.lojavava.riot.CookieExpirado
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

private class MemoriaFalsa(
    override var ultimaLojaAvisada: Long = 0L,
    override var ultimoMercadoAvisado: Long = 0L,
    override var ultimaLojaNovaAvisada: Long = 0L,
    override var ultimoFimMercadoAvisado: Long = 0L,
    override var ultimaVersaoAvisada: Int = 0,
    override var loginAvisado: Boolean = false,
) : MemoriaAviso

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

    private fun lojaComMercado(resta: Long = 5_000L, ofertas: List<OfertaNoturna>? = listOf(
        OfertaNoturna("a", 800, 1000, 20),
        OfertaNoturna("b", 400, 1000, 60),
        OfertaNoturna("c", 700, 1000, 30),
    )) = Loja(emptyList(), 1000L, ofertas, resta, null, 0L)

    @Test
    fun `texto do mercado destaca o maior desconto`() {
        val a = avisoDoMercado(lojaComMercado(), 100_000L, 0L, mapOf("b" to "Vandal Teste"))
        assertEquals("🌙 Mercado noturno aberto — maior desconto: Vandal Teste (-60%)", a!!.texto)
        assertEquals(chaveDaLoja(100_000L, 5_000L), a.chave)
    }

    @Test
    fun `mercado fechado ou ja avisado nao gera aviso`() {
        assertNull(avisoDoMercado(lojaComMercado(ofertas = null), 100_000L, 0L, emptyMap()))
        assertNull(avisoDoMercado(lojaComMercado(resta = 0L), 100_000L, 0L, emptyMap()))
        val chave = chaveDaLoja(100_000L, 5_000L)
        assertNull(avisoDoMercado(lojaComMercado(), 100_120L, chave, emptyMap()))
        // Outro mercado (semanas depois) avisa de novo.
        assertEquals(1, listOfNotNull(avisoDoMercado(lojaComMercado(), 100_000L + 14 * 86_400L, chave, emptyMap())).size)
    }

    @Test
    fun `mercado aberto avisa uma vez so mesmo sem desejos`() = runTest {
        val avisos = mutableListOf<String>()
        val memoria = MemoriaFalsa()
        val riot = object : FonteLoja {
            override suspend fun buscarLoja(ssid: String): Pair<JsonObject, String> = mercadoJson() to ssid
        }
        repeat(2) {
            avisarDesejos(
                riot, CofreFalso(), emptySet(), { mapOf(idNaLoja to "Vandal Teste") },
                memoria = memoria, agoraSegundos = { 100_000L + it * 120L },
                notificarMercado = { avisos += it },
            ) {}
        }
        // O mercado do teste já está nas últimas 24 h: a 2ª leitura só traz o "fecha em breve".
        assertEquals(listOf("🌙 Mercado noturno aberto — maior desconto: Vandal Teste (-40%)"), avisos.filter { "aberto" in it })
    }

    private fun mercadoJson(): JsonObject = Json.parseToJsonElement(
        """{"SkinsPanelLayout":{"SingleItemStoreOffers":[],"SingleItemOffersRemainingDurationInSeconds":1000},
        "BonusStore":{"BonusStoreRemainingDurationInSeconds":5000,"BonusStoreOffers":[
        {"DiscountPercent":40,"DiscountCosts":{"85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741":600},
        "Offer":{"Cost":{"85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741":1000},"Rewards":[{"ItemID":"$idNaLoja"}]}}]}}""",
    ).jsonObject
}

class AvisosNovosTest {
    private val idNaLoja = "aaaaaaaa-0000-0000-0000-000000000001"

    @Test
    fun `login vencido avisa uma vez so e volta a avisar depois de ler a loja`() = runTest {
        val avisos = mutableListOf<String>()
        val memoria = MemoriaFalsa()
        repeat(2) {
            avisarDesejos(LojaFalsa(CookieExpirado()), CofreFalso(), emptySet(), { emptyMap() }, memoria = memoria, notificarLogin = { avisos += it }) {}
        }
        assertEquals(listOf(MSG_LOGIN_EXPIROU), avisos)
        avisarDesejos(LojaFalsa(), CofreFalso(), emptySet(), { emptyMap() }, memoria = memoria, notificarLogin = { avisos += it }) {}
        assertEquals(false, memoria.loginAvisado)
        avisarDesejos(LojaFalsa(CookieExpirado()), CofreFalso(), emptySet(), { emptyMap() }, memoria = memoria, notificarLogin = { avisos += it }) {}
        assertEquals(2, avisos.size)
    }

    @Test
    fun `loja nova avisa uma vez por loja mesmo sem desejos`() = runTest {
        val avisos = mutableListOf<String>()
        val memoria = MemoriaFalsa()
        repeat(2) {
            avisarDesejos(
                LojaFalsa(), CofreFalso(), emptySet(), { emptyMap() },
                memoria = memoria, agoraSegundos = { 100_000L }, notificarLojaNova = { avisos += it },
            ) {}
        }
        assertEquals(1, avisos.size)
        assertEquals(chaveDaLoja(100_000L, 1000L), memoria.ultimaLojaNovaAvisada)
    }

    @Test
    fun `devolve true quando a loja ainda e a que ja foi avisada e false quando e nova`() = runTest {
        val memoria = MemoriaFalsa()
        val nova = avisarDesejos(
            LojaFalsa(), CofreFalso(), emptySet(), { emptyMap() },
            memoria = memoria, agoraSegundos = { 100_000L }, notificarLojaNova = {},
        ) {}
        assertEquals(false, nova)
        val velha = avisarDesejos(
            LojaFalsa(), CofreFalso(), emptySet(), { emptyMap() },
            memoria = memoria, agoraSegundos = { 100_000L }, notificarLojaNova = {},
        ) {}
        assertEquals(true, velha)
    }

    @Test
    fun `desejo na loja vale como aviso da loja nova sem duplicar`() = runTest {
        val desejos = mutableListOf<String>()
        val novas = mutableListOf<String>()
        avisarDesejos(
            LojaFalsa(), CofreFalso(), setOf(idNaLoja), { emptyMap() },
            agoraSegundos = { 100_000L }, notificarLojaNova = { novas += it },
        ) { desejos += it }
        assertEquals(1, desejos.size)
        assertTrue(novas.isEmpty())
    }

    @Test
    fun `texto da loja nova lista os nomes`() {
        assertEquals("🛍️ Sua loja de hoje chegou.", textoLojaNova(emptyList()))
        assertEquals("🛍️ Sua loja de hoje chegou: A.", textoLojaNova(listOf("A", "")))
        assertEquals("🛍️ Sua loja de hoje chegou: A, B e C.", textoLojaNova(listOf("A", "B", "C")))
    }

    private fun lojaComMercado(segundos: Long) = Loja(
        diaria = emptyList(), diariaSegundos = 0, acessorios = null, acessoriosSegundos = 0,
        mercado = listOf(OfertaNoturna("x", 500, 1000, 50), OfertaNoturna("y", 800, 1000, 20)),
        mercadoSegundos = segundos,
    )

    @Test
    fun `fim do mercado so avisa nas ultimas 24 horas e uma vez`() {
        val nomes = mapOf("x" to "Vandal Teste")
        assertNull(avisoFimDoMercado(lojaComMercado(3 * 86_400L), 1_000_000L, 0L, nomes))
        assertNull(avisoFimDoMercado(lojaComMercado(0), 1_000_000L, 0L, nomes))
        val aviso = avisoFimDoMercado(lojaComMercado(7_200L), 1_000_000L, 0L, nomes)!!
        assertEquals("🌙 Mercado noturno fecha em 2h — maior desconto: Vandal Teste (-50%)", aviso.texto)
        assertNull(avisoFimDoMercado(lojaComMercado(7_200L), 1_000_000L, aviso.chave, nomes))
    }

    @Test
    fun `atualizacao avisa uma vez por versao`() = runTest {
        val avisos = mutableListOf<String>()
        val memoria = MemoriaFalsa()
        val nova = br.lojavava.atualizacao.Versao(19, "1.8.8")
        repeat(2) { avisarAtualizacao({ nova }, memoria) { avisos += it } }
        assertEquals(listOf("⬇️ HavenHub 1.8.8 disponível. Abra o app para atualizar."), avisos)
        avisarAtualizacao({ br.lojavava.atualizacao.Versao(20, "1.8.9") }, memoria) { avisos += it }
        assertEquals(2, avisos.size)
        avisarAtualizacao({ null }, memoria) { avisos += it }
        avisarAtualizacao({ throw IOException() }, memoria) { avisos += it }
        assertEquals(2, avisos.size)
    }
}
