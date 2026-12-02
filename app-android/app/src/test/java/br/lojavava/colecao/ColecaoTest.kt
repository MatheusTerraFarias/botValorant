package br.lojavava.colecao

import br.lojavava.dados.FonteRiot
import br.lojavava.loja.SkinDetalhe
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

private fun json(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

private fun skin(id: String, nome: String, arma: String, outros: List<String> = emptyList()) =
    SkinDetalhe(id, nome, null, emptyList(), emptyList(), arma, outros)

private val ENTITLEMENTS = """
    {"ItemTypeID":"e7c63390-eda7-46e0-bb7a-a6abdacd2433",
     "Entitlements":[
       {"TypeID":"x","ItemID":"AAAA-1"},
       {"TypeID":"x","ItemID":"bbbb-2"}
     ]}
""".trimIndent()

private class RiotFalso(
    val respostas: MutableList<() -> JsonObject>,
    val erroSessao: Exception? = null,
) : FonteRiot {
    val sessoesAbertas = mutableListOf<String>()
    val caminhos = mutableListOf<String>()
    override suspend fun abrirSessao(ssid: String): SessaoRiot {
        sessoesAbertas += ssid
        erroSessao?.let { throw it }
        return SessaoRiot("TOK2", "ENT", "PUUID", "v", "SSID-NOVO")
    }
    override suspend fun loja(s: SessaoRiot) = JsonObject(emptyMap())
    override suspend fun carteira(s: SessaoRiot) = JsonObject(emptyMap())
    override suspend fun get(s: SessaoRiot, caminho: String): JsonObject {
        caminhos += caminho
        return respostas.removeAt(0)()
    }
}

private val SESSAO = SessaoRiot("TOK", "ENT", "PUUID", "v", "SSID")

class ColecaoTest {
    @Test
    fun `parse com dois itens em minusculas`() {
        assertEquals(setOf("aaaa-1", "bbbb-2"), parseColecao(json(ENTITLEMENTS)))
    }

    @Test
    fun `parse vazio da vazio`() {
        assertEquals(emptySet<String>(), parseColecao(json("""{"Entitlements":[]}""")))
        assertEquals(emptySet<String>(), parseColecao(json("""{}""")))
    }

    @Test
    fun `agrupa por arma e id desconhecido vai para Outras`() {
        val detalhes = mapOf(
            "v1" to skin("v1", "Vandal Reaver", "Vandal"),
            "v2" to skin("v2", "Vandal Prime", "Vandal"),
            "p1" to skin("p1", "Phantom Oni", "Phantom"),
        )
        val g = agruparPorArma(setOf("v2", "v1", "p1", "zz"), detalhes)
        assertEquals(listOf("Phantom", "Vandal", "Outras"), g.keys.toList())
        assertEquals(listOf("Vandal Prime", "Vandal Reaver"), g.getValue("Vandal").map { it.nome })
        assertEquals(listOf("zz"), g.getValue("Outras").map { it.nivel1 })
    }

    @Test
    fun `niveis 2 em diante contam como a mesma skin`() {
        val detalhes = mapOf("v1" to skin("v1", "Vandal Reaver", "Vandal", listOf("v1-2", "v1-3")))
        val g = agruparPorArma(setOf("v1", "v1-2", "v1-3"), detalhes)
        assertEquals(mapOf("Vandal" to listOf(detalhes.getValue("v1"))), g)
        assertEquals(1, contarSkins(g))
    }

    @Test
    fun `possui pelo nivel 1 ignorando maiusculas`() {
        assertTrue(possui(setOf("aaaa-1"), "AAAA-1"))
    }

    @Test
    fun `busca filtra por nome ou arma`() {
        val detalhes = mapOf(
            "v1" to skin("v1", "Reaver", "Vandal"),
            "p1" to skin("p1", "Oni", "Phantom"),
        )
        val g = agruparPorArma(setOf("v1", "p1"), detalhes)
        assertEquals(listOf("Phantom"), filtrarColecao(g, "oni").keys.toList())
        assertEquals(listOf("Vandal"), filtrarColecao(g, "vand").keys.toList())
        assertEquals(g, filtrarColecao(g, " "))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ColecaoViewModelTest {
    private val despachante = StandardTestDispatcher()

    @Before
    fun preparar() = Dispatchers.setMain(despachante)

    @After
    fun encerrar() = Dispatchers.resetMain()

    private var ssidGuardado: String? = "SSID"

    private fun vm(riot: RiotFalso, sessao: SessaoRiot? = SESSAO) = ColecaoViewModel(
        riot,
        lerSsid = { ssidGuardado },
        guardarSsid = { ssidGuardado = it },
        sessaoAtual = { sessao },
    )

    @Test
    fun usaSessaoDaLoja() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ json(ENTITLEMENTS) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoColecao.Pronta(setOf("aaaa-1", "bbbb-2")), v.estado.value)
        assertEquals(emptyList<String>(), riot.sessoesAbertas)
        assertEquals(
            listOf("store/v1/entitlements/PUUID/e7c63390-eda7-46e0-bb7a-a6abdacd2433"),
            riot.caminhos,
        )
    }

    @Test
    fun tokenVencidoAbreSessaoNovaUmaVez() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ throw RiotHttp(401, "store") }, { json(ENTITLEMENTS) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoColecao.Pronta(setOf("aaaa-1", "bbbb-2")), v.estado.value)
        assertEquals(listOf("SSID"), riot.sessoesAbertas)
        assertEquals("SSID-NOVO", ssidGuardado)
    }

    @Test
    fun semSessaoDaLojaAbreUma() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ json(ENTITLEMENTS) }))
        val v = vm(riot, sessao = null)
        v.carregar(1)
        advanceUntilIdle()
        assertTrue(v.estado.value is EstadoColecao.Pronta)
        assertEquals(listOf("SSID"), riot.sessoesAbertas)
    }

    @Test
    fun cookieExpiradoViraLoginExpirou() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ throw RiotHttp(400, "store") }), erroSessao = CookieExpirado())
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoColecao.LoginExpirou, v.estado.value)
    }

    @Test
    fun outraFalhaViraErroSemRetentar() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ throw IOException("rede") }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertTrue(v.estado.value is EstadoColecao.Erro)
        assertEquals(emptyList<String>(), riot.sessoesAbertas)
    }

    @Test
    fun carregaUmaVezPorSessao() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ json(ENTITLEMENTS) }, { json(ENTITLEMENTS) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(1, riot.caminhos.size)
        v.carregar(2)
        advanceUntilIdle()
        assertEquals(2, riot.caminhos.size)
    }
}
