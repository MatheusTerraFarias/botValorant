package br.lojavava.perfil

import br.lojavava.galera.Membro
import br.lojavava.galera.OrdemGalera
import br.lojavava.galera.destaquesDaSemana
import br.lojavava.galera.ordenarMembros
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class DesempenhoTest {
    private val dia = 24L * 60 * 60 * 1000
    private val agora = 1_800_000_000_000L

    private fun p(
        id: String,
        diasAtras: Double = 0.0,
        venceu: Boolean? = true,
        k: Int = 10,
        d: Int = 10,
        a: Int = 0,
        rr: Int? = null,
        agente: String? = "jett",
        cabeca: Int = 0,
        corpo: Int = 0,
        perna: Int = 0,
        rounds: Int? = null,
        score: Int? = null,
        duracaoMs: Long? = null,
    ) = PartidaStat(
        id = id, inicio = agora - (diasAtras * dia).toLong(), fila = "competitive", mapa = "ascent", agente = agente,
        venceu = venceu, k = k, d = d, tirosCabeca = cabeca, tirosTotal = cabeca + corpo + perna, rr = rr,
        rounds = rounds, duracaoMs = duracaoMs, a = a, score = score, tirosCorpo = corpo, tirosPerna = perna,
    )

    private fun membro(id: String, rrSemana: Int = 0, partidas: Int = 0, kd: Double? = null) = Membro(
        id = id, nome = id, nick = null, card = null, tier = 10, rr = 0, rrSemana = rrSemana, partidasSemana = partidas,
        kd = kd, hs = null, vitorias = null, agenteTop = null, mapaTop = null, lojaHoje = emptyList(),
        loginExpirou = false, voce = false,
    )

    @Test
    fun semanaSomaSoOsUltimos7Dias() {
        val ps = listOf(
            p("a", 1.0, true, k = 20, d = 10, rr = 20),
            p("b", 3.0, false, k = 10, d = 10, rr = -15),
            p("c", 10.0, true, rr = 99),
        )
        val r = resumoSemana(ps, agora)
        assertEquals(2, r.partidas)
        assertEquals(1, r.vitorias)
        assertEquals(1, r.derrotas)
        assertEquals(5, r.rr)
        assertEquals(1.5, r.kd!!, 0.001)
    }

    @Test
    fun resumoDoAtoVaiDesdeOInicioDele() {
        val inicioAto = agora - (40 * dia)
        val ps = listOf(
            p("nova", 1.0, true, k = 20, d = 10, rr = 20, cabeca = 20, corpo = 80, rounds = 20),
            p("meio", 30.0, false, k = 10, d = 10, rr = -15),
            p("antes", 60.0, true, rr = 99), // anterior ao ato: fica de fora
        )
        val r = resumoDesde(ps, inicioAto)
        assertEquals(2, r.base.partidas)
        assertEquals(5, r.base.rr)
        assertEquals(50, r.vitoriasPct)
        assertEquals(20, r.hs)
        assertNull(r.adr) // sem dano lido
        assertEquals(1.5, r.base.kd!!, 0.001)
    }

    @Test
    fun semanaSemPartidasNaoTemRrNemKd() {
        val r = resumoSemana(listOf(p("velha", 20.0)), agora)
        assertEquals(0, r.partidas)
        assertNull(r.rr)
        assertNull(r.kd)
    }

    @Test
    fun formaVemDaMaisNovaParaAMaisVelhaELimita() {
        val ps = (0 until 20).map { p("p$it", it.toDouble(), venceu = it % 2 == 0) }
        val f = formaRecente(ps.shuffled(), 15)
        assertEquals(15, f.size)
        assertEquals(true, f[0])
        assertEquals(false, f[1])
    }

    @Test
    fun atividadeAgrupaPorDiaNoFuso() {
        val zona = ZoneOffset.UTC
        val base = LocalDate.of(2026, 12, 12).atStartOfDay(zona).toInstant().toEpochMilli()
        val ps = listOf(
            p("a").copy(inicio = base + 1_000, k = 10, d = 5, duracaoMs = 30 * 60_000L),
            p("b").copy(inicio = base + 2 * 3_600_000, venceu = false, k = 5, d = 5, duracaoMs = 30 * 60_000L),
            p("c").copy(inicio = base + dia),
        )
        val mapa = atividadePorDia(ps, zona)
        val d12 = mapa.getValue(LocalDate.of(2026, 12, 12))
        assertEquals(2, d12.partidas)
        assertEquals(1.5, d12.kd!!, 0.001) // 15 / 10
        assertEquals(50, d12.vitoriasPct)
        assertEquals(60, d12.minutos)
        assertEquals(1, mapa.getValue(LocalDate.of(2026, 12, 13)).partidas)
    }

    @Test
    fun precisaoSoContaPartidasComOCorteCompleto() {
        val completa = p("a", cabeca = 20, corpo = 70, perna = 10)
        val semCorte = completa.copy(id = "b", tirosCorpo = 0, tirosPerna = 0) // só cabeça/total: o servidor
        val r = precisao(listOf(completa, semCorte))
        assertEquals(100, r.total)
        assertEquals(20.0, r.pct(r.cabeca)!!, 0.001)
        assertEquals(70.0, r.pct(r.corpo)!!, 0.001)
    }

    @Test
    fun hsPorPartidaVaiDaMaisVelhaParaAMaisNovaESaltaSemTiros() {
        val ps = listOf(
            p("nova", 0.0, cabeca = 30, corpo = 70),
            p("velha", 5.0, cabeca = 10, corpo = 90),
            p("semTiro", 2.0),
        )
        assertEquals(listOf(10, 30), hsPorPartida(ps))
    }

    @Test
    fun acsPesaPelosRounds() {
        val ps = listOf(
            p("a", rounds = 20, score = 5000),
            p("b", rounds = 10, score = 1000),
            p("semDado", rounds = 10, score = null),
        )
        assertEquals(200, acs(ps)) // 6000 / 30
        assertNull(acs(listOf(p("x"))))
    }

    @Test
    fun classeSomaAbatesMortesAssistenciasEVitorias() {
        val agentes = mapOf("jett" to AgenteInfo("Jett", null, "Duelista"))
        val ps = listOf(
            p("a", k = 10, d = 5, a = 2, venceu = true),
            p("b", k = 5, d = 5, a = 3, venceu = false),
            p("c", k = 5, d = 0, a = 0, venceu = null),
        )
        val c = porClasse(ps, agentes).single()
        assertEquals(20, c.abates)
        assertEquals(10, c.mortes)
        assertEquals(5, c.assistencias)
        assertEquals(1, c.vitoriasN)
        assertEquals(1, c.derrotasN)
        assertEquals(2.5, c.kda, 0.001) // (20 + 5) / 10
    }

    @Test
    fun galeraOrdenaEmpateFicaNaOrdemDoElo() {
        val ms = listOf(membro("a", 5, 3, 1.0), membro("b", 20, 9, null), membro("c", 20, 1, 2.0))
        assertEquals(listOf("a", "b", "c"), ordenarMembros(ms, OrdemGalera.Elo).map { it.id })
        assertEquals(listOf("b", "c", "a"), ordenarMembros(ms, OrdemGalera.RrSemana).map { it.id })
        assertEquals(listOf("c", "a", "b"), ordenarMembros(ms, OrdemGalera.Kd).map { it.id })
        assertEquals(listOf("b", "a", "c"), ordenarMembros(ms, OrdemGalera.Partidas).map { it.id })
    }

    @Test
    fun destaquesIgnoramQuemNaoTemNada() {
        val ms = listOf(membro("a", -3, 0, null), membro("b", 0, 0, null))
        val d = destaquesDaSemana(ms)
        assertNull(d.subiu)
        assertNull(d.jogou)
        assertNull(d.kd)
        val d2 = destaquesDaSemana(listOf(membro("a", 8, 4, 1.1), membro("b", 12, 2, 1.4)))
        assertEquals("b", d2.subiu!!.id)
        assertEquals("a", d2.jogou!!.id)
        assertEquals("b", d2.kd!!.id)
        assertTrue(d2.subiu!!.rrSemana > 0)
    }
}
