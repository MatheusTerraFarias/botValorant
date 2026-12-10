package br.lojavava.perfil

import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.dados.FonteRiot
import br.lojavava.loja.Carteira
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

private fun fixture(nome: String): JsonObject =
    Json.parseToJsonElement(PerfilViewModelTest::class.java.classLoader!!.getResource(nome)!!.readText()).jsonObject

private val SESSAO = SessaoRiot("TOK", "ENT", "EU-PUUID", "v", "SSID")

private class RiotFalso(
    val erroSessao: Exception? = null,
    /** Token que a Riot recusa com 401. */
    val tokenVencido: String? = null,
    /** O endpoint de RR falha. */
    val rrFalha: Boolean = false,
) : FonteRiot {
    val sessoesAbertas = mutableListOf<String>()
    val caminhos = mutableListOf<String>()
    var carteiras = 0
    override suspend fun abrirSessao(ssid: String): SessaoRiot {
        sessoesAbertas += ssid
        erroSessao?.let { throw it }
        return SessaoRiot("TOK2", "ENT", "EU-PUUID", "v", "SSID-NOVO")
    }
    override suspend fun loja(s: SessaoRiot) = JsonObject(emptyMap())
    override suspend fun carteira(s: SessaoRiot): JsonObject {
        carteiras++
        return Json.parseToJsonElement(
            """{"Balances":{"85ad13f7-3d1b-5128-9eb2-7cd8ee0b5741":100,"e59aa87c-4cbf-517a-5983-6e81511be9b7":2,"85ca954a-41f2-ce94-9b45-8ca3dd39a00d":300}}""",
        ).jsonObject
    }
    override suspend fun get(s: SessaoRiot, caminho: String): JsonObject {
        caminhos += caminho
        if (s.token == tokenVencido) throw RiotHttp(401, "teste")
        return when {
            caminho.contains("/competitiveupdates") ->
                if (rrFalha) throw RiotHttp(500, "teste") else fixture("competitive_updates.json")
            caminho.startsWith("mmr/v1/players/") -> fixture("mmr_normal.json")
            caminho.startsWith("match-history/") -> fixture("match_history.json")
            caminho == "match-details/v1/matches/m-2" -> throw IOException("falhou")
            caminho.startsWith("match-details/") -> fixture("match_details.json")
            caminho.startsWith("contracts/v1/contracts/") -> Json.parseToJsonElement(
                """{"Contracts":[{"ContractDefinitionID":"C-JETT","ProgressionLevelReached":1,"ProgressionTowardsNextLevel":50}]}""",
            ).jsonObject
            else -> error("caminho inesperado")
        }
    }
}

private class CatalogoFalso(val temporada: String? = "aaaa-atual") : FonteCatalogoPerfil {
    override suspend fun tiers() = mapOf(18 to Tier("Diamante 1", "http://i/18.png"))
    override suspend fun mapas() = mapOf("/game/maps/ascent/ascent" to MapaInfo("Ascent", null, null))
    override suspend fun agentes() = mapOf("add6443a-41bd-e414-f6ad-e58d267f4e95" to AgenteInfo("Jett", null))
    override suspend fun temporadaAtual(): String? = temporada
    override suspend fun contratosAgente() = mapOf(
        "c-jett" to ContratoAgente("add6443a-41bd-e414-f6ad-e58d267f4e95", listOf(NivelMaestria(100, 0, "Spray", "s1", 1), NivelMaestria(200, 500, "Spray", "s2", 1))),
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
class PerfilViewModelTest {
    private val despachante = StandardTestDispatcher()

    @Before
    fun preparar() = Dispatchers.setMain(despachante)

    @After
    fun encerrar() = Dispatchers.resetMain()

    private val ssidsGuardados = mutableListOf<String>()

    private fun vm(
        riot: RiotFalso,
        sessao: SessaoRiot? = SESSAO,
        carteiraDaLoja: Carteira? = Carteira(1, 2, 3),
        catalogo: FonteCatalogoPerfil = CatalogoFalso(),
    ) = PerfilViewModel(
        riot,
        catalogo,
        lerSsid = { "SSID" },
        guardarSsid = { ssidsGuardados += it },
        sessaoAtual = { sessao },
        carteiraDaLoja = { carteiraDaLoja },
    )

    @Test
    fun carregaEloEPartidasUmaAUma() = runTest(despachante) {
        val riot = RiotFalso()
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        val e = v.estado.value
        assertEquals(EstadoElo.Pronto(Elo(18, 52, 19)), e.elo)
        assertEquals(Tier("Diamante 1", "http://i/18.png"), e.tiers[18])
        val p = e.partidas as EstadoPartidas.Prontas
        assertEquals(listOf("m-1", "m-2", "m-3"), p.ids)
        assertEquals(true, p.detalhes.getValue("m-1")!!.venceu)
        assertEquals("Jett", p.detalhes.getValue("m-1")!!.agente)
        assertEquals("m-1", p.detalhes.getValue("m-1")!!.id)
        assertTrue(p.detalhes.containsKey("m-2"))
        assertNull(p.detalhes["m-2"])
        assertEquals(Carteira(1, 2, 3), e.carteira)
        assertEquals(0, riot.carteiras)
        assertEquals(emptyList<String>(), riot.sessoesAbertas)
        assertTrue("mmr/v1/players/EU-PUUID" in riot.caminhos)
        assertTrue("match-history/v1/history/EU-PUUID?startIndex=0&endIndex=10" in riot.caminhos)
        // Mesma sessão: não carrega de novo.
        val antes = riot.caminhos.size
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(antes, riot.caminhos.size)
    }

    @Test
    fun tokenVencidoReabreASessaoUmaVez() = runTest(despachante) {
        val riot = RiotFalso(tokenVencido = "TOK")
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(listOf("SSID"), riot.sessoesAbertas)
        assertEquals(listOf("SSID-NOVO"), ssidsGuardados)
        assertEquals(EstadoElo.Pronto(Elo(18, 52, 19)), v.estado.value.elo)
        assertEquals(3, (v.estado.value.partidas as EstadoPartidas.Prontas).ids.size)
    }

    @Test
    fun cookieExpiradoPedeLoginDeNovo() = runTest(despachante) {
        val riot = RiotFalso(erroSessao = CookieExpirado())
        val v = vm(riot, sessao = null, carteiraDaLoja = null)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoElo.LoginExpirou, v.estado.value.elo)
        assertEquals(EstadoPartidas.LoginExpirou, v.estado.value.partidas)
        assertTrue(v.estado.value.carteiraFalhou)
        // Uma tentativa de login só, mesmo com três partes pedindo.
        assertEquals(1, riot.sessoesAbertas.size)
    }

    @Test
    fun outraFalhaFicaSoNaquelaParte() = runTest(despachante) {
        val riot = RiotFalso(erroSessao = IOException("sem rede"))
        val v = vm(riot, sessao = null)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoElo.Erro, v.estado.value.elo)
        assertEquals(EstadoPartidas.Erro, v.estado.value.partidas)
    }

    @Test
    fun semCarteiraDaLojaBuscaASua() = runTest(despachante) {
        val riot = RiotFalso()
        val v = vm(riot, carteiraDaLoja = null)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(Carteira(100, 2, 300), v.estado.value.carteira)
        assertEquals(1, riot.carteiras)
    }

    @Test
    fun semTemporadaNoCatalogoUsaADaUltimaAtualizacao() = runTest(despachante) {
        val v = vm(RiotFalso(), catalogo = CatalogoFalso(temporada = null))
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoElo.Pronto(Elo(18, 52, 19)), v.estado.value.elo)
    }

    @Test
    fun rrDasCompetitivasPeloMatchId() = runTest(despachante) {
        val riot = RiotFalso()
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        val p = v.estado.value.partidas as EstadoPartidas.Prontas
        assertTrue("mmr/v1/players/EU-PUUID/competitiveupdates?startIndex=0&endIndex=20&queue=competitive" in riot.caminhos)
        assertEquals(18, p.detalhes.getValue("m-1")!!.rr)
        assertEquals(-15, p.detalhes.getValue("m-3")!!.rr)
        assertEquals(23, p.detalhes.getValue("m-1")!!.hs)
    }

    @Test
    fun rrFalhouPartidasAparecemSemRr() = runTest(despachante) {
        val v = vm(RiotFalso(rrFalha = true))
        v.carregar(1)
        advanceUntilIdle()
        val p = v.estado.value.partidas as EstadoPartidas.Prontas
        assertEquals(true, p.detalhes.getValue("m-1")!!.venceu)
        assertNull(p.detalhes.getValue("m-1")!!.rr)
        assertNull(p.detalhes.getValue("m-3")!!.rr)
    }

    @Test
    fun maestriaSoQuandoPedidaEComTokenVencidoReabre() = runTest(despachante) {
        val riot = RiotFalso(tokenVencido = "TOK")
        val v = vm(riot)
        assertEquals(EstadoMaestria.Carregando, v.maestria.value)
        v.carregarMaestria()
        advanceUntilIdle()
        val m = (v.maestria.value as EstadoMaestria.Pronta).lista.single()
        assertEquals(1, m.nivel)
        assertEquals(150, m.xpFalta)
        assertEquals(listOf("SSID"), riot.sessoesAbertas)
        assertTrue("contracts/v1/contracts/EU-PUUID" in riot.caminhos)
    }

    @Test
    fun maestriaComLoginExpirado() = runTest(despachante) {
        val v = vm(RiotFalso(erroSessao = CookieExpirado()), sessao = null)
        v.carregarMaestria()
        advanceUntilIdle()
        assertEquals(EstadoMaestria.LoginExpirou, v.maestria.value)
    }
}
