package br.lojavava.galera

import br.lojavava.painel.MuitosPedidos
import br.lojavava.painel.SemPermissao
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatTest {
    private val despachante = StandardTestDispatcher()

    @Before fun preparar() = Dispatchers.setMain(despachante)
    @After fun encerrar() = Dispatchers.resetMain()

    /** Um servidor de mentira, com uma conversa por galera e a mesma regra de "não repetir" do banco. */
    private class Servidor : FonteChat {
        val conversas = mutableMapOf<String?, MutableList<Mensagem>>()
        val chaves = mutableMapOf<String, Long>()
        var apagadas = setOf<Long>()
        var falha: Exception? = null
        var perderResposta = false
        var leituras = 0
        private var n = 0L

        fun chega(galera: String?, texto: String, voce: Boolean = false, em: Long = 0): Long {
            conversas.getOrPut(galera) { mutableListOf() }.add(Mensagem(++n, if (voce) "eu" else "ana", "Ana", voce, "texto", texto, null, em))
            return n
        }

        override suspend fun lerChat(chave: String, galera: String?, depois: Long?, antes: Long?): PaginaChat {
            leituras++
            falha?.let { throw it }
            val todas = conversas[galera].orEmpty().filter { it.id !in apagadas }
            val pagina = if (depois != null) todas.filter { it.id > depois }.take(50) else todas.filter { antes == null || it.id < antes }.takeLast(50)
            return PaginaChat(pagina, apagadas, modera = false)
        }

        override suspend fun enviarNoChat(chave: String, galera: String?, envio: String, campos: Map<String, Any>): Long {
            falha?.let { throw it }
            val id = chaves.getOrPut(envio) { chega(galera, campos["texto"].toString(), voce = true) }
            if (perderResposta) throw IOException("caiu")
            return id
        }

        override suspend fun apagarDoChat(chave: String, galera: String?, id: Long): Boolean {
            falha?.let { throw it }
            apagadas = apagadas + id
            return true
        }
    }

    private fun TestScope.novo(s: Servidor) = ChatViewModel(s, lerChave = { "K" }, aoContaRemovida = {}, agora = { currentTime })
    private fun ChatViewModel.textos() = estado.value.mensagens.map { it.texto }

    @Test
    fun oAvisoTrazOAgenteDeQuemFalou() {
        fun agente(campo: String) = parseAvisosChat(
            Json.parseToJsonElement("""{"galeras":[{"galera":null,"mensagens":[{"id":2,"conta":"a","voce":false,"tipo":"texto","texto":"oi","em":"2026-12-23T12:00:00+00:00","nome":"Ana"$campo}]}]}""").jsonObject,
        ).single().mensagens.single().agente
        assertEquals("jett", agente(""","agente":"jett""""))
        assertNull(agente(""","agente":null"""))
        assertNull(agente("")) // servidor antigo
    }

    @Test
    fun abreComAsUltimasEBuscaDe4Em4Segundos() = runTest(despachante) {
        val s = Servidor().apply { chega(null, "oi") }
        val vm = novo(s)
        val aberto = launch { vm.acompanhar(null) }
        runCurrent()
        assertEquals(listOf("oi"), vm.textos())
        s.chega(null, "tudo bem?")
        advanceTimeBy(4_001)
        assertEquals(listOf("oi", "tudo bem?"), vm.textos())
        aberto.cancel()
    }

    @Test
    fun respondeUmaMensagemUmaVezSo() = runTest(despachante) {
        val s = Servidor().apply { chega(null, "quem joga?") }
        val vm = novo(s)
        val aberto = launch { vm.acompanhar(null) }
        runCurrent()
        vm.respondendo = vm.estado.value.mensagens.single()
        vm.enviar("eu")
        vm.enviar("bora")
        assertEquals(listOf<Any?>(1L, null), vm.estado.value.envios.map { it.campos["responde"] })
        assertEquals("quem joga?", vm.estado.value.envios.first().resposta?.let(::trecho))
        assertNull(vm.respondendo)
        vm.respondendo = vm.estado.value.mensagens.single()
        aberto.cancel()
        launch { vm.acompanhar("outra") }.also { runCurrent() }.cancel()
        assertNull(vm.respondendo)
    }

    @Test
    fun respostaAUmaApagadaDeixaDeMostrarOTexto() = runTest(despachante) {
        val s = Servidor().apply { chega(null, "segredo") }
        s.conversas[null]!!.add(Mensagem(9, "eu", "Eu", true, "texto", "vi", null, 0, resposta = Resposta(1, "Ana", false, "texto", "segredo")))
        val vm = novo(s)
        val aberto = launch { vm.acompanhar(null) }
        runCurrent()
        s.apagadas = setOf(1)
        advanceTimeBy(4_001)
        assertEquals("Mensagem apagada", trecho(vm.estado.value.mensagens.single().resposta!!))
        aberto.cancel()
    }

    @Test
    fun leARespostaQueVemDoServidor() {
        fun ler(resposta: String) = parsePaginaChat(Json.parseToJsonElement("""{"mensagens":[{"id":2,"conta":"a","voce":false,"tipo":"texto","texto":"oi","em":"2026-12-23T12:00:00+00:00","nome":"Ana","resposta":$resposta}]}""").jsonObject).mensagens.single().resposta
        assertEquals(Resposta(1, "Bia", true, "partida", null), ler("""{"id":1,"nome":"Bia","voce":true,"tipo":"partida","texto":null}"""))
        assertEquals("Partida", trecho(Resposta(1, "Bia", true, "partida", null)))
        assertEquals("Mensagem apagada", trecho(ler("""{"id":1,"nome":null,"voce":false,"tipo":null,"texto":null}""")!!))
        assertNull(ler("null"))
        assertNull(ler("""{"id":"torta"}"""))
    }

    @Test
    fun paradoPorDoisMinutosBuscaMenosEForaDaTelaNaoBusca() = runTest(despachante) {
        val s = Servidor()
        val vm = novo(s)
        val aberto = launch { vm.acompanhar(null) }
        advanceTimeBy(125_000)
        val antes = s.leituras
        advanceTimeBy(60_000)
        assertEquals(4, s.leituras - antes)
        aberto.cancel()
        advanceTimeBy(60_000)
        assertEquals(4, s.leituras - antes)
    }

    @Test
    fun enviadaApareceNaHoraESemRepetirQuandoARespostaSePerde() = runTest(despachante) {
        val s = Servidor().apply { perderResposta = true }
        val vm = novo(s)
        val aberto = launch { vm.acompanhar(null) }
        runCurrent()
        vm.enviar("bora")
        assertEquals("bora", vm.estado.value.envios.single().texto)
        runCurrent()
        assertTrue(vm.estado.value.envios.single().erro != null)
        s.perderResposta = false
        vm.tentar(vm.estado.value.envios.single().chave)
        runCurrent()
        assertEquals(listOf("bora"), vm.textos())
        assertTrue(vm.estado.value.envios.isEmpty())
        assertEquals(1, s.conversas[null]!!.size)
        aberto.cancel()
    }

    @Test
    fun duasSeguidasSaemNaOrdem() = runTest(despachante) {
        val s = Servidor()
        val vm = novo(s)
        val aberto = launch { vm.acompanhar(null) }
        runCurrent()
        vm.enviar("um"); vm.enviar("dois")
        runCurrent()
        assertEquals(listOf("um", "dois"), vm.textos())
        aberto.cancel()
    }

    @Test
    fun limiteDeMensagensExplicaEDaParaDescartar() = runTest(despachante) {
        val s = Servidor()
        val vm = novo(s)
        s.falha = MuitosPedidos()
        vm.enviar("x")
        runCurrent()
        assertTrue(vm.estado.value.envios.single().erro!!.contains("seguidas"))
        vm.descartar(vm.estado.value.envios.single().chave)
        assertTrue(vm.estado.value.envios.isEmpty())
    }

    @Test
    fun apagadaSomeParaQuemEstavaComOChatAberto() = runTest(despachante) {
        val s = Servidor().apply { chega(null, "a"); chega(null, "b") }
        val vm = novo(s)
        val aberto = launch { vm.acompanhar(null) }
        runCurrent()
        s.apagadas = setOf(1)
        advanceTimeBy(4_001)
        assertEquals(listOf("b"), vm.textos())
        assertNull(vm.apagar(2))
        assertTrue(vm.textos().isEmpty())
        aberto.cancel()
    }

    @Test
    fun umaGaleraNaoApareceNaOutraNemOQueFaltaEnviar() = runTest(despachante) {
        val s = Servidor().apply { chega(null, "principal"); chega("g", "da turma") }
        val vm = novo(s)
        var aberto = launch { vm.acompanhar(null) }
        runCurrent()
        s.falha = IOException("caiu")
        vm.enviar("presa")
        runCurrent()
        aberto.cancel()
        s.falha = null
        aberto = launch { vm.acompanhar("g") }
        runCurrent()
        assertEquals(listOf("da turma"), vm.textos())
        assertTrue(vm.estado.value.envios.isEmpty())
        aberto.cancel()
        aberto = launch { vm.acompanhar(null) }
        runCurrent()
        assertEquals("presa", vm.estado.value.envios.single().texto)
        aberto.cancel()
    }

    @Test
    fun removidoComOChatAbertoParaDeBuscar() = runTest(despachante) {
        val s = Servidor()
        val vm = novo(s)
        val aberto = launch { vm.acompanhar("g") }
        runCurrent()
        s.falha = SemPermissao()
        advanceTimeBy(4_001)
        assertTrue(vm.estado.value.fora)
        assertTrue(aberto.isCompleted)
    }

    @Test
    fun semInternetGuardaOQueJaLeuEVoltaSozinho() = runTest(despachante) {
        val s = Servidor().apply { chega(null, "oi") }
        val vm = novo(s)
        val aberto = launch { vm.acompanhar(null) }
        runCurrent()
        s.falha = IOException("caiu")
        advanceTimeBy(4_001)
        assertTrue(vm.estado.value.semConexao)
        assertEquals(listOf("oi"), vm.textos())
        s.falha = null
        advanceTimeBy(4_001)
        assertFalse(vm.estado.value.semConexao)
        aberto.cancel()
    }

    @Test
    fun rolarParaCimaTrazAsAntigas() = runTest(despachante) {
        val s = Servidor().apply { repeat(70) { chega(null, "m$it") } }
        val vm = novo(s)
        val aberto = launch { vm.acompanhar(null) }
        runCurrent()
        assertEquals(50, vm.textos().size)
        assertTrue(vm.estado.value.temMais)
        vm.carregarAntigas()
        assertEquals(70, vm.textos().size)
        assertEquals("m0", vm.textos().first())
        assertFalse(vm.estado.value.temMais)
        aberto.cancel()
    }

    @Test
    fun leAPaginaDoServidorEIgnoraMensagemEstranha() {
        val p = parsePaginaChat(
            Json.parseToJsonElement(
                """{"mensagens":[{"id":7,"conta":"c","nome":"Ana","voce":false,"tipo":"texto","texto":"oi","cartao":null,"em":"2026-12-23T13:00:00.5+00:00"},{"id":"x"}],"apagadas":[3],"modera":true,"silenciada":false}""",
            ).jsonObject,
        )
        assertEquals(PaginaChat(listOf(Mensagem(7, "c", "Ana", false, "texto", "oi", null, 1798030800500)), setOf(3), true), p)
    }

    @Test
    fun diaHoraEBlocosNoFusoDaPessoa() {
        val sp = java.time.ZoneId.of("America/Sao_Paulo")
        val em = 1798030800500 // 23/12/2026 10:00 em Brasília
        val hora = 3_600_000L
        assertEquals("10:00", horaDaMensagem(em, sp))
        assertEquals("Hoje", rotuloDoDia(em, em + hora, sp))
        assertEquals("Ontem", rotuloDoDia(em, em + 14 * hora, sp))
        assertEquals("23/12", rotuloDoDia(em, em + 48 * hora, sp))
        val m = Mensagem(1, "a", "Ana", false, "texto", "oi", null, em)
        assertTrue(abreBloco(null, m, sp))
        assertFalse(abreBloco(m, m.copy(id = 2, em = em + 60_000), sp))
        assertTrue(abreBloco(m, m.copy(id = 2, em = em + 6 * 60_000), sp))
        assertTrue(abreBloco(m, m.copy(id = 2, conta = "b"), sp))
        assertTrue(abreBloco(m.copy(tipo = "sistema"), m, sp))
    }

    @Test
    fun cortaEm300LetrasSemPartirEmoji() {
        assertEquals("a", limitarMensagem("a"))
        assertEquals(600, limitarMensagem("😀".repeat(301)).length)
    }
}
