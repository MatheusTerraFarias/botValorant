package br.lojavava.perfil

import br.lojavava.dados.FonteCards
import br.lojavava.dados.FonteRiot
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.RiotHttp
import br.lojavava.riot.SessaoRiot
import kotlinx.coroutines.Dispatchers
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

private fun jsonJogador(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

private val LOADOUT = JogadorTest::class.java.classLoader!!.getResource("playerloadout.json")!!.readText()

private val SESSAO_JOGADOR = SessaoRiot("TOK", "ENT", "EU-PUUID", "v", "SSID", nick = "Matheco")

private class RiotLoadoutFalso(
    val respostas: MutableList<() -> JsonObject>,
    val erroSessao: Exception? = null,
) : FonteRiot {
    val sessoesAbertas = mutableListOf<String>()
    val caminhos = mutableListOf<String>()
    override suspend fun abrirSessao(ssid: String): SessaoRiot {
        sessoesAbertas += ssid
        erroSessao?.let { throw it }
        return SessaoRiot("TOK2", "ENT", "EU-PUUID", "v", "SSID-NOVO", nick = "NickNovo")
    }
    override suspend fun loja(s: SessaoRiot) = JsonObject(emptyMap())
    override suspend fun carteira(s: SessaoRiot) = JsonObject(emptyMap())
    override suspend fun get(s: SessaoRiot, caminho: String): JsonObject {
        caminhos += caminho
        return respostas.removeAt(0)()
    }
}

private class CardsFalso(val mapa: Map<String, String>? = mapOf("cccc-card-1" to "http://i/small.png")) : FonteCards {
    override suspend fun cards(): Map<String, String> = mapa ?: throw IOException("sem rede")
}

class JogadorTest {
    @Test
    fun `parse do loadout com card e armas em minusculas`() {
        val l = parseLoadout(jsonJogador(LOADOUT))
        assertEquals("cccc-card-1", l.cardId)
        assertEquals(
            mapOf(
                "9c82e19d-4575-0200-1a81-3eacf00cf872" to ArmaEquipada(
                    "9c82e19d-4575-0200-1a81-3eacf00cf872",
                    "aaaa-skin-vandal",
                    "aaaa-nivel-vandal",
                    "aaaa-croma-vandal",
                ),
                "29a0cfab-485b-f5d5-779a-b59f85e204a8" to ArmaEquipada(
                    "29a0cfab-485b-f5d5-779a-b59f85e204a8",
                    "bbbb-skin-classic",
                    null,
                    null,
                ),
            ),
            l.armas,
        )
    }

    @Test
    fun `parse vazio da loadout vazio`() {
        assertEquals(Loadout(null, emptyMap()), parseLoadout(jsonJogador("{}")))
        assertEquals(Loadout(null, emptyMap()), parseLoadout(jsonJogador("""{"Identity":{"PlayerCardID":""},"Guns":[]}""")))
    }

    @Test
    fun `texto da virada em horas e minutos`() {
        assertEquals("Loja de hoje · vira em 5h 12m", subtituloLoja(5L * 3600 + 12 * 60 + 40))
        assertEquals("Loja de hoje · vira em 0h 3m", subtituloLoja(3L * 60 + 5))
        assertEquals("Loja de hoje · vira em 0h 0m", subtituloLoja(-10L))
        assertEquals("Loja de hoje", subtituloLoja(null))
    }

    @Test
    fun `nome do topo prefere o nick`() {
        assertEquals("Matheco", nomeTopo("Matheco", "Matheus"))
        assertEquals("Matheus", nomeTopo(null, "Matheus"))
        assertEquals("Matheus", nomeTopo("  ", "Matheus"))
        assertEquals("Loja", nomeTopo(null, ""))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class JogadorViewModelTest {
    private val despachante = StandardTestDispatcher()

    @Before
    fun preparar() = Dispatchers.setMain(despachante)

    @After
    fun encerrar() = Dispatchers.resetMain()

    private var ssidGuardado: String? = "SSID"

    private fun vm(riot: RiotLoadoutFalso, cards: FonteCards = CardsFalso(), sessao: SessaoRiot? = SESSAO_JOGADOR) = JogadorViewModel(
        riot,
        cards,
        lerSsid = { ssidGuardado },
        guardarSsid = { ssidGuardado = it },
        sessaoAtual = { sessao },
    )

    @Test
    fun usaSessaoDaLojaParaNickECard() = runTest(despachante) {
        val riot = RiotLoadoutFalso(mutableListOf({ jsonJogador(LOADOUT) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        val e = v.estado.value
        assertEquals("Matheco", e.nick)
        assertEquals("http://i/small.png", e.cardUrl)
        assertEquals("cccc-card-1", (e.loadout as EstadoLoadout.Pronto).loadout.cardId)
        assertEquals(listOf("personalization/v2/players/EU-PUUID/playerloadout"), riot.caminhos)
        assertEquals(emptyList<String>(), riot.sessoesAbertas)
    }

    @Test
    fun mesmaSessaoNaoCarregaDeNovo() = runTest(despachante) {
        val riot = RiotLoadoutFalso(mutableListOf({ jsonJogador(LOADOUT) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(1, riot.caminhos.size)
    }

    @Test
    fun tokenVencidoReabreUmaVez() = runTest(despachante) {
        val riot = RiotLoadoutFalso(mutableListOf({ throw RiotHttp(401, "personalization") }, { jsonJogador(LOADOUT) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(listOf("SSID"), riot.sessoesAbertas)
        assertEquals("SSID-NOVO", ssidGuardado)
        assertEquals("NickNovo", v.estado.value.nick)
        assertEquals("http://i/small.png", v.estado.value.cardUrl)
    }

    @Test
    fun semSessaoAbreUma() = runTest(despachante) {
        val riot = RiotLoadoutFalso(mutableListOf({ jsonJogador(LOADOUT) }))
        val v = vm(riot, sessao = null)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(listOf("SSID"), riot.sessoesAbertas)
        assertEquals("NickNovo", v.estado.value.nick)
    }

    @Test
    fun segundo401DaErroSemTentarDeNovo() = runTest(despachante) {
        val riot = RiotLoadoutFalso(
            mutableListOf({ throw RiotHttp(401, "p") }, { throw RiotHttp(401, "p") }),
        )
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(1, riot.sessoesAbertas.size)
        assertEquals(EstadoLoadout.Erro, v.estado.value.loadout)
        // O nick da sessão da Loja continua.
        assertEquals("Matheco", v.estado.value.nick)
        assertNull(v.estado.value.cardUrl)
    }

    @Test
    fun cookieExpiradoViraLoginExpirou() = runTest(despachante) {
        val riot = RiotLoadoutFalso(mutableListOf(), erroSessao = CookieExpirado())
        val v = vm(riot, sessao = null)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoLoadout.LoginExpirou, v.estado.value.loadout)
        assertNull(v.estado.value.nick)
        assertNull(v.estado.value.cardUrl)
    }

    @Test
    fun catalogoDeCardsFalhouFicaSemCard() = runTest(despachante) {
        val riot = RiotLoadoutFalso(mutableListOf({ jsonJogador(LOADOUT) }))
        val v = vm(riot, cards = CardsFalso(null))
        v.carregar(1)
        advanceUntilIdle()
        assertNull(v.estado.value.cardUrl)
        assertEquals("Matheco", v.estado.value.nick)
        assertEquals("cccc-card-1", (v.estado.value.loadout as EstadoLoadout.Pronto).loadout.cardId)
    }

    @Test
    fun cardDesconhecidoFicaSemCard() = runTest(despachante) {
        val riot = RiotLoadoutFalso(mutableListOf({ jsonJogador(LOADOUT) }))
        val v = vm(riot, cards = CardsFalso(emptyMap()))
        v.carregar(1)
        advanceUntilIdle()
        assertNull(v.estado.value.cardUrl)
    }

    @Test
    fun pararEsqueceTudo() = runTest(despachante) {
        val riot = RiotLoadoutFalso(mutableListOf({ jsonJogador(LOADOUT) }, { jsonJogador(LOADOUT) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        v.parar()
        assertEquals(EstadoJogador(), v.estado.value)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(2, riot.caminhos.size)
    }
}
