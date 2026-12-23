package br.lojavava.perfil

import br.lojavava.dados.FonteGrupo
import br.lojavava.galera.Membro
import br.lojavava.galera.PartidaMembro
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant

private const val DIA = 24L * 60 * 60 * 1000
private val AGORA = Instant.parse("2026-12-03T12:00:00Z").toEpochMilli()

private fun servidor(
    id: String,
    diasAtras: Long = 1,
    fila: String? = "competitive",
    mapa: String? = "/game/maps/bind/bind",
    agente: String? = "ag-1",
    venceu: Boolean? = true,
    k: Int? = 10,
    d: Int? = 5,
    cabeca: Int? = 10,
    total: Int? = 40,
    rr: Int? = null,
) = PartidaMembro(
    id, Instant.ofEpochMilli(AGORA - diasAtras * DIA).toString(), fila, mapa, agente, venceu, k, d, 3, 4000, 20, cabeca, total, rr,
)

private fun doApp(
    id: String,
    diasAtras: Long = 1,
    fila: String = "competitive",
    mapaId: String = "/game/maps/bind/bind",
    agenteId: String = "ag-1",
    venceu: Boolean? = true,
    k: Int = 10,
    d: Int = 5,
    rr: Int? = null,
) = Partida(
    mapa = "Bind", agente = "Jett", modo = "Competitivo", venceu = venceu, k = k, d = d, a = 1, placar = "13–5",
    id = id, inicio = AGORA - diasAtras * DIA, fila = fila, tirosCabeca = 5, tirosTotal = 20, rr = rr,
    mapaId = mapaId, agenteId = agenteId,
)

class EstatisticasTest {
    @Test
    fun servidorAntigoECompletadoPeloDetalheDoApp() {
        val extra = ExtraPartida(mapOf("vandal" to UsoArma(3, 10, 5)), listOf("p-ana"), emptyList())
        val novoNoServidor = servidor("m2").copy(dano = 2500, duracaoMs = 100L, temporada = "ato-1", extra = extra)
        val ps = juntarPartidas(
            servidor = listOf(servidor("m1"), novoNoServidor),
            app = listOf(doApp("m1").copy(rounds = 22, dano = 3000, duracaoMs = 1_800_000L, temporada = "ato-2", extra = extra)),
            agora = AGORA,
        )
        val m1 = ps.first { it.id == "m1" }
        assertEquals(listOf(20, 3000, 1_800_000L, "ato-2", extra), listOf(m1.rounds, m1.dano, m1.duracaoMs, m1.temporada, m1.extra))
        val m2 = ps.first { it.id == "m2" }
        assertEquals(listOf(20, 2500, 100L, "ato-1", extra), listOf(m2.rounds, m2.dano, m2.duracaoMs, m2.temporada, m2.extra))
        // Partida do app sem rounds (0) vira null, não zero.
        assertNull(juntarPartidas(emptyList(), listOf(doApp("m3")), AGORA).single().rounds)
    }

    @Test
    fun juntaPorIdPreferindoOServidorECortaEm30Dias() {
        val ps = juntarPartidas(
            servidor = listOf(servidor("M1", diasAtras = 1, k = 20), servidor("m2", diasAtras = 40)),
            app = listOf(doApp("m1", diasAtras = 1, k = 99, rr = 18), doApp("m3", diasAtras = 2), doApp("", diasAtras = 1)),
            agora = AGORA,
        )
        assertEquals(listOf("m1", "m3"), ps.map { it.id })
        // Linha do servidor vence, mas o RR que só o app tem completa a lacuna.
        assertEquals(20, ps[0].k)
        assertEquals(18, ps[0].rr)
    }

    @Test
    fun partidaSemHorarioFicaDeFora() {
        val semHora = servidor("m1").copy(inicio = null)
        assertEquals(emptyList<PartidaStat>(), juntarPartidas(listOf(semHora), emptyList(), AGORA))
    }

    @Test
    fun agregaPorAgenteOrdenadoPorPartidas() {
        val ps = juntarPartidas(
            servidor = listOf(
                servidor("a", agente = "ag-1", venceu = true, k = 10, d = 5, cabeca = 10, total = 40),
                servidor("b", agente = "ag-2", venceu = false, k = 4, d = 8, cabeca = 0, total = 0),
                servidor("c", agente = "ag-2", venceu = true, k = 6, d = 2, cabeca = 5, total = 10),
                servidor("d", agente = "ag-2", venceu = null, k = 0, d = 0, cabeca = null, total = null),
            ),
            app = emptyList(),
            agora = AGORA,
        )
        val ags = porAgente(ps)
        assertEquals(listOf("ag-2", "ag-1"), ags.map { it.agente })
        // ag-2: 3 partidas, 1 vitória em 2 com resultado = 50%, K/D 10/10 = 1.0, HS 5/10 = 50%.
        assertEquals(StatAgente("ag-2", partidas = 3, vitorias = 50, kd = 1.0, hs = 50), ags[0])
        assertEquals(StatAgente("ag-1", partidas = 1, vitorias = 100, kd = 2.0, hs = 25), ags[1])
    }

    @Test
    fun agenteSemMortesUsaKillsESemDadosFicaNulo() {
        val ps = listOf(PartidaStat("x", AGORA, "unrated", "/m", "ag", null, 7, 0, 0, 0, null))
        assertEquals(StatAgente("ag", 1, vitorias = null, kd = 7.0, hs = null), porAgente(ps).single())
    }

    @Test
    fun partidaSemAgenteOuMapaNaoEntraNaquelaLista() {
        val ps = listOf(PartidaStat("x", AGORA, "competitive", null, null, true, 1, 1, 0, 0, null))
        assertEquals(emptyList<StatAgente>(), porAgente(ps))
        assertEquals(emptyList<StatMapa>(), porMapa(ps))
    }

    @Test
    fun agregaPorMapa() {
        val ps = juntarPartidas(
            servidor = listOf(
                servidor("a", mapa = "/game/maps/bind/bind", venceu = false),
                servidor("b", mapa = "/game/maps/ascent/ascent", venceu = true),
                servidor("c", mapa = "/game/maps/ascent/ascent", venceu = false),
            ),
            app = emptyList(),
            agora = AGORA,
        )
        assertEquals(
            listOf(StatMapa("/game/maps/ascent/ascent", 2, 50), StatMapa("/game/maps/bind/bind", 1, 0)),
            porMapa(ps),
        )
    }

    @Test
    fun serieDoRrAcumulaAsCompetitivasEmOrdemCronologica() {
        val ps = juntarPartidas(
            servidor = listOf(
                servidor("novo", diasAtras = 1, rr = -10),
                servidor("velho", diasAtras = 3, rr = 20),
                servidor("sem-rr", diasAtras = 2, rr = null),
                servidor("normal", diasAtras = 2, fila = "unrated", rr = 5),
            ),
            app = listOf(doApp("meio", diasAtras = 2, rr = 15)),
            agora = AGORA,
        )
        assertEquals(listOf(20, 35, 25), serieRr(ps))
    }

    @Test
    fun serieDoRrFicaComAsUltimas20() {
        val ps = (1..25).map { i -> PartidaStat("m$i", AGORA - (30 - i) * 1000L, "competitive", null, null, true, 0, 0, 0, 0, 1) }
        val serie = serieRr(ps)
        assertEquals(20, serie.size)
        assertEquals((1..20).toList(), serie)
    }

    @Test
    fun serieVaziaSemCompetitivas() {
        assertEquals(emptyList<Int>(), serieRr(emptyList()))
    }

    @Test
    fun inicioAceitaOffset() {
        assertEquals(Instant.parse("2026-12-01T20:00:00Z").toEpochMilli(), inicioMillis("2026-12-01T20:00:00+00:00"))
        assertEquals(Instant.parse("2026-12-01T20:00:00Z").toEpochMilli(), inicioMillis("2026-12-01T17:00:00-03:00"))
        assertNull(inicioMillis("ontem"))
        assertNull(inicioMillis(null))
    }
}

private fun eu(id: String) = Membro(
    id, "Eu", null, null, null, null, 0, 0, null, null, null, null, null, emptyList(), false, voce = true,
)

private class FonteFalsa(
    val membros: List<Membro>? = listOf(eu("c1")),
    val partidas: List<PartidaMembro>? = listOf(servidor("m1")),
) : FonteGrupo {
    var chamadasGrupo = 0
    var contaPedida: String? = null
    override suspend fun grupo(chave: String, galera: String?): List<Membro>? {
        chamadasGrupo++
        return membros
    }

    var diasPedidos: Int? = null

    override suspend fun partidasMembro(chave: String, conta: String, dias: Int, galera: String?): List<PartidaMembro>? {
        contaPedida = conta
        diasPedidos = dias
        return partidas
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class EstatisticasViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun buscaAsPartidasDaPropriaConta() = runTest(dispatcher) {
        val fonte = FonteFalsa()
        val vm = EstatisticasViewModel(fonte, lerChave = { "k" }, membrosConhecidos = { null })
        vm.carregar(1)
        advanceUntilIdle()
        assertEquals("c1", fonte.contaPedida)
        assertEquals(DIAS_TEMPORADA, fonte.diasPedidos)
        assertEquals(EstadoEstatisticas.Pronto(listOf(servidor("m1")), listOf(eu("c1"))), vm.estado.value)
    }

    @Test
    fun reaproveitaAGaleraJaCarregada() = runTest(dispatcher) {
        val fonte = FonteFalsa()
        val vm = EstatisticasViewModel(fonte, lerChave = { "k" }, membrosConhecidos = { listOf(eu("c9")) })
        vm.carregar(1)
        advanceUntilIdle()
        assertEquals(0, fonte.chamadasGrupo)
        assertEquals("c9", fonte.contaPedida)
    }

    @Test
    fun falhaOuSemContaFicaSoComAsDoApp() = runTest(dispatcher) {
        for (fonte in listOf(FonteFalsa(membros = null), FonteFalsa(membros = emptyList()), FonteFalsa(partidas = null))) {
            val vm = EstatisticasViewModel(fonte, lerChave = { "k" }, membrosConhecidos = { null })
            vm.carregar(1)
            advanceUntilIdle()
            assertEquals(emptyList<PartidaMembro>(), (vm.estado.value as EstadoEstatisticas.Pronto).servidor)
        }
        val semChave = EstatisticasViewModel(FonteFalsa(), lerChave = { null }, membrosConhecidos = { null })
        semChave.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoEstatisticas.Pronto(emptyList()), semChave.estado.value)
    }
}
