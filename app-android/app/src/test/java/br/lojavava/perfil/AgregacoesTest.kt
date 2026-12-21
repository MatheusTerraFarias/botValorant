package br.lojavava.perfil

import br.lojavava.galera.Membro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun stat(
    id: String = "m",
    inicio: Long = 0,
    fila: String = "competitive",
    mapa: String? = "bind",
    agente: String? = "jett",
    venceu: Boolean? = true,
    k: Int = 10,
    d: Int = 5,
    rr: Int? = null,
    rounds: Int? = 20,
    dano: Int? = 3000,
    duracaoMs: Long? = 1_800_000,
    temporada: String? = "ato-1",
    extra: ExtraPartida? = null,
) = PartidaStat(id, inicio, fila, mapa, agente, venceu, k, d, 10, 40, rr, rounds, dano, duracaoMs, temporada, extra)

private fun membro(id: String, puuid: String?, voce: Boolean = false) = Membro(
    id, id, null, null, null, null, 0, 0, null, null, null, null, null, emptyList(), false, voce, puuid,
)

class AgregacoesTest {
    @Test
    fun agenteCompletoComHorasAdrMaisMenosEMelhorMapa() {
        val ps = listOf(
            stat("1", mapa = "bind", venceu = true, k = 20, d = 10, rounds = 20, dano = 3000),
            stat("2", mapa = "bind", venceu = false, k = 10, d = 10, rounds = 20, dano = 2000),
            stat("3", mapa = "haven", venceu = true, k = 10, d = 20, rounds = 20, dano = 3000),
            stat("4", mapa = "haven", venceu = true, k = 10, d = 10, rounds = 20, dano = null, duracaoMs = null),
            stat("5", agente = "sova"),
        )
        val jett = porAgenteCompleto(ps).first()
        assertEquals("jett", jett.agente)
        assertEquals(4, jett.partidas)
        assertEquals(75, jett.vitorias)
        assertEquals(1.0, jett.kd, 1e-9)
        assertEquals(1.5, jett.horas!!, 1e-9) // 3 × 30 min (a sem duração fica de fora)
        assertEquals(133, jett.adr) // 8000 / 60: só as partidas com dano
        assertEquals(0.0, jett.maisMenosPorRound!!, 1e-9) // (50−50)/80
        assertEquals("haven", jett.melhorMapa) // 100% em 2 contra 50% em 2
        assertEquals(listOf(StatMapa("haven", 2, 100), StatMapa("bind", 2, 50)), jett.mapas)
    }

    @Test
    fun agenteSemDanoNemDuracaoFicaSemAdrEHoras() {
        val a = porAgenteCompleto(listOf(stat(dano = null, duracaoMs = null, rounds = null))).single()
        assertNull(a.adr)
        assertNull(a.horas)
        assertNull(a.maisMenosPorRound)
    }

    @Test
    fun melhorMapaSemDuasPartidasEhOMaisJogado() {
        val ps = listOf(stat("1", mapa = "bind", venceu = null), stat("2", mapa = "bind", venceu = null), stat("3", mapa = "haven", venceu = true))
        assertEquals("bind", porAgenteCompleto(ps).single().melhorMapa)
    }

    @Test
    fun partidasNoMapaComESemAgente() {
        val ps = listOf(stat("1", mapa = "bind"), stat("2", mapa = "bind", agente = "sova"), stat("3", mapa = "haven"))
        assertEquals(listOf("1", "2"), partidasNoMapa(ps, "bind").map { it.id })
        assertEquals(listOf("1"), partidasNoMapa(ps, "bind", "jett").map { it.id })
    }

    @Test
    fun porArmaSomaEPartidaAntigaSemExtraNaoEntra() {
        val ps = listOf(
            stat("1", extra = ExtraPartida(mapOf("vandal" to UsoArma(5, 10, 6), "faca" to UsoArma(1, 0, 0)), emptyList(), emptyList())),
            stat("2", extra = ExtraPartida(mapOf("vandal" to UsoArma(3, 10, 4)), emptyList(), emptyList())),
            stat("3", extra = null),
        )
        assertEquals(
            listOf(StatArma("vandal", 8, 20, 50), StatArma("faca", 1, 0, null)),
            porArma(ps),
        )
        assertEquals(emptyList<StatArma>(), porArma(listOf(stat(extra = null))))
    }

    @Test
    fun porClassePelaFuncaoDoAgente() {
        val agentes = mapOf(
            "jett" to AgenteInfo("Jett", null, "Duelista"),
            "reyna" to AgenteInfo("Reyna", null, "Duelista"),
            "sova" to AgenteInfo("Sova", null, "Iniciador"),
        )
        val ps = listOf(
            stat("1", agente = "jett", venceu = true, k = 20, d = 10),
            stat("2", agente = "reyna", venceu = false, k = 10, d = 10, dano = null),
            stat("3", agente = "sova", venceu = true),
            stat("4", agente = "desconhecido"),
        )
        val classes = porClasse(ps, agentes)
        assertEquals(listOf("Duelista", "Iniciador"), classes.map { it.classe })
        val duelista = classes.first()
        assertEquals(2, duelista.partidas)
        assertEquals(50, duelista.vitorias)
        assertEquals(1.5, duelista.kd, 1e-9)
        assertEquals(150, duelista.adr) // só a partida com dano: 3000/20
        assertEquals(25, duelista.hs)
    }

    @Test
    fun porAtoComRrSomadoEAtoSemPartidasNaoAparece() {
        val ps = listOf(
            stat("1", inicio = 300, temporada = "ato-2", rr = 20, venceu = true),
            stat("2", inicio = 200, temporada = "ato-2", rr = -5, venceu = false, dano = null),
            stat("3", inicio = 100, temporada = "ato-1", rr = null, fila = "unrated"),
            stat("4", inicio = 50, temporada = null),
        )
        val atos = porAto(ps)
        assertEquals(listOf("ato-2", "ato-1"), atos.map { it.temporada })
        val a2 = atos.first()
        assertEquals(2, a2.partidas)
        assertEquals(50, a2.vitorias)
        assertEquals(15, a2.rr)
        assertEquals(150, a2.adr)
        assertNull(atos[1].rr)
        assertNull(atos.firstOrNull { it.temporada == "ato-9" })
    }

    @Test
    fun comCompanheirosSoQuemTemPuuidENaoVoce() {
        val membros = listOf(
            membro("eu", "p-eu", voce = true),
            membro("ana", "P-ANA"),
            membro("bia", null),
            membro("caio", "p-caio"),
        )
        val ps = listOf(
            stat("1", venceu = true, k = 20, d = 10, extra = ExtraPartida(emptyMap(), listOf("p-ana", "p-eu"), listOf("p-caio"))),
            stat("2", venceu = false, k = 10, d = 10, extra = ExtraPartida(emptyMap(), listOf("p-ana"), emptyList())),
            stat("3", extra = null),
        )
        val c = comCompanheiros(ps, membros)
        assertEquals(listOf("ana"), c.map { it.membro.id }) // caio foi adversário, não companheiro
        assertEquals(2, c.single().partidas)
        assertEquals(50, c.single().vitorias)
        assertEquals(1.5, c.single().kd, 1e-9)
    }

    @Test
    fun filtroPorModoComOutros() {
        val ps = listOf(
            stat("1", fila = "competitive"), stat("2", fila = "Unrated"), stat("3", fila = "hurm"),
            stat("4", fila = ""), stat("5", fila = "ggteam"), stat("6", fila = "custom"),
        )
        assertEquals(listOf("1", "2", "3", "4", "5", "6"), filtrarPorModo(ps, null).map { it.id })
        assertEquals(listOf("2"), filtrarPorModo(ps, "unrated").map { it.id })
        assertEquals(listOf("3"), filtrarPorModo(ps, "hurm").map { it.id })
        assertEquals(listOf("4", "6"), filtrarPorModo(ps, MODO_PERSONALIZADAS).map { it.id })
        assertEquals(listOf("5"), filtrarPorModo(ps, MODO_OUTROS).map { it.id })
    }

    @Test
    fun textosDasTelasMostramTracoSemDado() {
        assertEquals("12,5 h", textoHoras(12.46))
        assertEquals("—", textoHoras(null))
        assertEquals("+0,35", textoMaisMenos(0.349))
        assertEquals("−0,20", textoMaisMenos(-0.2))
        assertEquals("0,00", textoMaisMenos(-0.001))
        assertEquals("—", textoMaisMenos(null))
        assertEquals("142", textoNumero(142))
        assertEquals("—", textoNumero(null))
    }
}
