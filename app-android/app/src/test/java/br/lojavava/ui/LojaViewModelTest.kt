package br.lojavava.ui

import br.lojavava.dados.Cofre
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FonteEstado
import br.lojavava.dados.FonteRiot
import br.lojavava.loja.Item
import br.lojavava.painel.ContaNaoEncontrada
import br.lojavava.painel.Estado
import br.lojavava.loja.Carteira
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.SessaoRiot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

private fun storefront(): JsonObject =
    Json.parseToJsonElement(
        LojaViewModelTest::class.java.classLoader!!.getResource("storefront_minimo.json")!!.readText(),
    ).jsonObject

private class RiotFalso(
    val renovado: String = "SSID-NOVO",
    val erro: Exception? = null,
    val carteira: suspend () -> JsonObject = {
        Json.parseToJsonElement(
            """{"Balances":{"85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741":3000}}""",
        ).jsonObject
    },
) : FonteRiot {
    val pedidos = mutableListOf<String>()
    override suspend fun abrirSessao(ssid: String): SessaoRiot {
        pedidos += ssid
        erro?.let { throw it }
        return SessaoRiot("TOK", "ENT", "PUUID", "v", renovado)
    }
    override suspend fun loja(s: SessaoRiot): JsonObject = storefront()
    override suspend fun carteira(s: SessaoRiot): JsonObject = carteira()
    override suspend fun get(s: SessaoRiot, caminho: String): JsonObject = JsonObject(emptyMap())
}

private class PainelFalso(val resposta: suspend () -> Estado?) : FonteEstado {
    val chamadas = mutableListOf<String>()
    override suspend fun estado(chave: String): Estado? {
        chamadas += chave
        return resposta()
    }
}

private class CatalogoFalso : FonteCatalogo {
    override suspend fun skins() =
        mapOf("aaaaaaaa-0000-0000-0000-000000000001" to Item("Vandal Teste", "http://img"))
    override suspend fun acessorios() = emptyMap<String, Item>()
    override suspend fun detalhes() = emptyMap<String, br.lojavava.loja.SkinDetalhe>()
    override suspend fun armas() = emptyMap<String, br.lojavava.loja.ArmaCatalogo>()
}

private class CacheFalso(
    override var lojaJson: String? = null,
    override var lojaEm: Long = 0L,
) : br.lojavava.dados.CacheDaLoja

private class CofreFalso(
    override var ssid: String? = "SSID-VELHO",
    override var chave: String? = "CHAVE",
) : Cofre {
    var limpezas = 0
    val limpou get() = limpezas > 0
    override fun limpar() {
        limpezas++
        ssid = null
        chave = null
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LojaViewModelTest {
    private val despachante = StandardTestDispatcher()

    @Before
    fun preparar() = Dispatchers.setMain(despachante)

    @After
    fun encerrar() = Dispatchers.resetMain()

    private fun vm(
        riot: FonteRiot = RiotFalso(),
        painel: FonteEstado = PainelFalso { Estado("Fulano", "ok", true) },
        cofre: Cofre = CofreFalso(),
        aoContaRemovida: () -> Unit = {},
        aoLojaPronta: suspend (EstadoLoja.Pronta) -> Unit = {},
        cache: br.lojavava.dados.CacheDaLoja? = null,
    ) = LojaViewModel(riot, CatalogoFalso(), painel, cofre, aoContaRemovida, agora = { 1_000L }, aoLojaPronta = aoLojaPronta, cache = cache)

    @Test
    fun estadoExpiradoMostraAvisoDoBot() = runTest(despachante) {
        val v = vm(painel = PainelFalso { Estado("Fulano", "expirado", true) })
        v.recarregar()
        advanceUntilIdle()
        val e = v.estado.value as EstadoLoja.Pronta
        assertTrue(e.botPerdeuLogin)
        assertEquals("Vandal Teste", e.skins["aaaaaaaa-0000-0000-0000-000000000001"]!!.nome)
        assertEquals(875, e.loja.diaria.single().preco)
        assertEquals(1_000L, e.carregadaEm)
    }

    @Test
    fun lojaLidaFicaGuardadaNoCache() = runTest(despachante) {
        val cache = CacheFalso()
        val v = vm(cache = cache)
        v.recarregar()
        advanceUntilIdle()
        assertTrue(v.estado.value is EstadoLoja.Pronta)
        assertEquals(1_000L, cache.lojaEm)
        assertTrue(cache.lojaJson!!.contains("SkinsPanelLayout"))
    }

    @Test
    fun lojaDoCacheAparecePrimeiroEFicaSeARiotFalha() = runTest(despachante) {
        val cache = CacheFalso(storefront().toString(), lojaEm = 900L)
        val v = vm(riot = RiotFalso(erro = IOException("sem rede")), cache = cache)
        v.recarregar()
        advanceUntilIdle()
        val e = v.estado.value as EstadoLoja.Pronta
        assertTrue(e.doCache)
        assertEquals(900L, e.carregadaEm)
        assertEquals(875, e.loja.diaria.single().preco)
    }

    @Test
    fun lojaDoCacheEsperaARiotEDepoisEhSubstituida() = runTest(despachante) {
        val cache = CacheFalso(storefront().toString(), lojaEm = 900L)
        val v = vm(cache = cache)
        v.carregar(1)
        advanceUntilIdle()
        val e = v.estado.value as EstadoLoja.Pronta
        assertFalse(e.doCache)
        assertEquals(1_000L, e.carregadaEm)
    }

    @Test
    fun cacheDeOutroDiaEhIgnorado() = runTest(despachante) {
        // Lida há tanto tempo que a loja já virou: nada de cache; com a Riot fora, aparece o erro.
        val cache = CacheFalso(storefront().toString(), lojaEm = -10_000_000_000L)
        val v = vm(riot = RiotFalso(erro = IOException("sem rede")), cache = cache)
        v.recarregar()
        advanceUntilIdle()
        assertTrue(v.estado.value is EstadoLoja.Erro)
    }

    @Test
    fun lojaProntaVaiParaOWidget() = runTest(despachante) {
        val prontas = mutableListOf<EstadoLoja.Pronta>()
        val v = vm(aoLojaPronta = { prontas += it })
        v.recarregar()
        advanceUntilIdle()
        assertEquals(1, prontas.size)
        assertEquals(875, prontas.single().loja.diaria.single().preco)
        assertEquals("Vandal Teste", prontas.single().skins["aaaaaaaa-0000-0000-0000-000000000001"]!!.nome)
    }

    @Test
    fun widgetQuebradoNaoDerrubaALoja() = runTest(despachante) {
        val v = vm(aoLojaPronta = { throw IOException("disco cheio") })
        v.recarregar()
        advanceUntilIdle()
        assertTrue(v.estado.value is EstadoLoja.Pronta)
    }

    @Test
    fun lojaComErroNaoVaiParaOWidget() = runTest(despachante) {
        val prontas = mutableListOf<EstadoLoja.Pronta>()
        val v = vm(riot = RiotFalso(erro = IOException()), aoLojaPronta = { prontas += it })
        v.recarregar()
        advanceUntilIdle()
        assertTrue(prontas.isEmpty())
    }

    @Test
    fun estadoNuloNaoAfetaNada() = runTest(despachante) {
        val v = vm(painel = PainelFalso { null })
        v.recarregar()
        advanceUntilIdle()
        assertFalse((v.estado.value as EstadoLoja.Pronta).botPerdeuLogin)
    }

    @Test
    fun estadoOkNaoMostraAviso() = runTest(despachante) {
        val v = vm()
        v.recarregar()
        advanceUntilIdle()
        assertFalse((v.estado.value as EstadoLoja.Pronta).botPerdeuLogin)
    }

    @Test
    fun cookieExpiradoViraLoginExpirou() = runTest(despachante) {
        val v = vm(riot = RiotFalso(erro = CookieExpirado()))
        v.recarregar()
        advanceUntilIdle()
        assertEquals(EstadoLoja.LoginExpirou, v.estado.value)
    }

    @Test
    fun falhaDeRedeViraErro() = runTest(despachante) {
        val v = vm(riot = RiotFalso(erro = IOException("HTTP 500")))
        v.recarregar()
        advanceUntilIdle()
        assertTrue(v.estado.value is EstadoLoja.Erro)
    }

    @Test
    fun ssidRenovadoFicaSoNoCelular() = runTest(despachante) {
        val cofre = CofreFalso()
        val riot = RiotFalso(renovado = "SSID-NOVO")
        val painel = PainelFalso { Estado("Fulano", "ok", true) }
        val v = vm(riot = riot, painel = painel, cofre = cofre)
        v.recarregar()
        advanceUntilIdle()
        assertEquals(listOf("SSID-VELHO"), riot.pedidos)
        assertEquals("SSID-NOVO", cofre.ssid)
        assertEquals(listOf("CHAVE"), painel.chamadas)
    }

    @Test
    fun conta404AvisaOFluxoSemLimparOLoginSozinha() = runTest(despachante) {
        val cofre = CofreFalso()
        var removida = false
        val v = vm(
            painel = PainelFalso { throw ContaNaoEncontrada() },
            cofre = cofre,
            aoContaRemovida = { removida = true },
        )
        v.recarregar()
        advanceUntilIdle()
        assertEquals(0, cofre.limpezas) // quem apaga é o Fluxo, depois de conferir de novo
        assertTrue(removida)
        assertFalse(v.estado.value is EstadoLoja.Pronta)
    }

    @Test
    fun painelTravadoNaoSeguraALoja() = runTest(despachante) {
        val v = vm(painel = PainelFalso { awaitCancellation() })
        v.recarregar()
        advanceUntilIdle()
        assertFalse((v.estado.value as EstadoLoja.Pronta).botPerdeuLogin)
    }

    @Test
    fun avisoChegaDepoisDaLoja() = runTest(despachante) {
        val resposta = CompletableDeferred<Estado?>()
        val v = vm(painel = PainelFalso { resposta.await() })
        v.recarregar()
        advanceUntilIdle()
        assertFalse((v.estado.value as EstadoLoja.Pronta).botPerdeuLogin)
        resposta.complete(Estado("Fulano", "expirado", true))
        advanceUntilIdle()
        assertTrue((v.estado.value as EstadoLoja.Pronta).botPerdeuLogin)
    }

    @Test
    fun conta404DepoisDaLojaTambemAvisaOFluxo() = runTest(despachante) {
        val resposta = CompletableDeferred<Unit>()
        val cofre = CofreFalso()
        var removida = false
        val v = vm(
            painel = PainelFalso { resposta.await(); throw ContaNaoEncontrada() },
            cofre = cofre,
            aoContaRemovida = { removida = true },
        )
        v.recarregar()
        advanceUntilIdle()
        assertTrue(v.estado.value is EstadoLoja.Pronta)
        resposta.complete(Unit)
        advanceUntilIdle()
        assertEquals(0, cofre.limpezas)
        assertTrue(removida)
    }

    @Test
    fun pararCancelaCargaEmAndamento() = runTest(despachante) {
        val cofre = CofreFalso()
        val v = vm(painel = PainelFalso { awaitCancellation() }, cofre = cofre)
        v.recarregar()
        v.parar()
        advanceUntilIdle()
        assertEquals(EstadoLoja.Carregando, v.estado.value)
        assertEquals("SSID-VELHO", cofre.ssid)
    }

    @Test
    fun carregarSoRecarregaQuandoASessaoMuda() = runTest(despachante) {
        val riot = RiotFalso()
        val v = vm(riot = riot)
        v.carregar(1)
        advanceUntilIdle()
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(1, riot.pedidos.size)
        v.carregar(2)
        advanceUntilIdle()
        assertEquals(2, riot.pedidos.size)
    }

    @Test
    fun carteiraChegaNaLojaESessaoFicaGuardada() = runTest(despachante) {
        val v = vm()
        v.recarregar()
        advanceUntilIdle()
        val e = v.estado.value as EstadoLoja.Pronta
        assertEquals(Carteira(3000, 0, 0), e.carteira)
        assertFalse(e.carteiraFalhou)
        assertEquals("PUUID", v.sessao?.puuid)
        assertEquals("SSID-NOVO", v.sessao?.ssid)
    }

    @Test
    fun carteira500AindaMostraALoja() = runTest(despachante) {
        val v = vm(riot = RiotFalso(carteira = { throw IOException("HTTP 500") }))
        v.recarregar()
        advanceUntilIdle()
        val e = v.estado.value as EstadoLoja.Pronta
        assertNull(e.carteira)
        assertTrue(e.carteiraFalhou)
        assertEquals(875, e.loja.diaria.single().preco)
    }

    @Test
    fun carteiraTravadaNaoSeguraALoja() = runTest(despachante) {
        val v = vm(riot = RiotFalso(carteira = { awaitCancellation() }))
        v.recarregar()
        advanceUntilIdle()
        val e = v.estado.value as EstadoLoja.Pronta
        assertNull(e.carteira)
        assertFalse(e.carteiraFalhou)
        v.parar()
    }

    @Test
    fun pararEsqueceASessao() = runTest(despachante) {
        val v = vm()
        v.recarregar()
        advanceUntilIdle()
        v.parar()
        assertNull(v.sessao)
    }
}

class FormatoLojaTest {
    @Test
    fun precoComPontoDeMilhar() {
        assertEquals("875 VP", precoVp(875))
        assertEquals("1.775 VP", precoVp(1775))
        assertEquals("10.000 CR", precoCr(10000))
    }

    @Test
    fun nomeDesconhecido() {
        assertEquals("Skin nova", nomeSkin(null))
        assertEquals("Skin nova", nomeSkin(Item("", null)))
        assertEquals("Vandal", nomeSkin(Item("Vandal", null)))
        assertEquals("Item novo", nomeAcessorio(Item("  ", null)))
        assertEquals("Item novo", nomeAcessorio(null))
    }

    @Test
    fun tipoDoAcessorio() {
        assertEquals("Spray", tipoAcessorio("d5f120f8-ff8c-4aac-92ea-f2b5acbe9475"))
        assertEquals("Item", tipoAcessorio("desconhecido"))
    }

    @Test
    fun contador() {
        assertEquals("05:03:09", contador(5L * 3600 + 3 * 60 + 9))
        assertEquals("1d 02:00:00", contador(26L * 3600))
        assertEquals("00:00:00", contador(-5L))
    }

    @Test
    fun textoDoSaldo() {
        assertEquals("VP 1.234 · Radianita 20 · CR 3.000", textoSaldo(Carteira(1234, 20, 3000)))
        assertEquals(
            "Dá para comprar 2 de 4 skins de hoje",
            textoQuantasCabem(3000, listOf(1775, 875, 2175, 1275)),
        )
    }
}
