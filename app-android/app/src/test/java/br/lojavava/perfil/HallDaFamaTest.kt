package br.lojavava.perfil

import br.lojavava.galera.Membro
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HallDaFamaTest {
    private val zona = ZoneOffset.UTC

    private fun membro(id: String) = Membro(
        id = id, nome = id, nick = null, card = null, tier = 10, rr = 0, rrSemana = 0, partidasSemana = 0,
        kd = null, hs = null, vitorias = null, agenteTop = null, mapaTop = null, lojaHoje = emptyList(),
        loginExpirou = false, voce = false,
    )

    private fun partida(
        id: String, ano: Int, mes: Int, dia: Int = 10, venceu: Boolean? = true, k: Int = 10, d: Int = 10,
        rr: Int? = null, duracaoMs: Long? = null,
    ) = PartidaStat(
        id = id, inicio = LocalDate.of(ano, mes, dia).atStartOfDay(zona).toInstant().toEpochMilli() + 3_600_000,
        fila = "competitive", mapa = "ascent", agente = "jett", venceu = venceu, k = k, d = d,
        tirosCabeca = 0, tirosTotal = 0, rr = rr, duracaoMs = duracaoMs,
    )

    private fun varias(prefixo: String, n: Int, mes: Int = 12, venceu: Boolean? = true, k: Int = 10, d: Int = 10, rr: Int? = null) =
        (1 until n + 1).map { partida("$prefixo$it", 2026, mes, venceu = venceu, k = k, d = d, rr = rr) }

    @Test
    fun mesesVemDoMaisNovoParaOMaisVelho() {
        val a = membro("a")
        val dados = mapOf(a to listOf(partida("1", 2026, 10), partida("2", 2026, 12), partida("3", 2026, 11), partida("4", 2026, 12)))
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11), YearMonth.of(2026, 10)), mesesComPartidas(dados, zona))
    }

    @Test
    fun premiosDoMesSoContamPartidasDoMes() {
        val a = membro("a")
        val b = membro("b")
        val dados = mapOf(
            a to varias("a", 12, mes = 12, rr = 10) + varias("antigo", 30, mes = 11, rr = 50),
            b to varias("b", 5, mes = 12, rr = 5),
        )
        val premios = premiosDoMes(dados, YearMonth.of(2026, 12), zona).associateBy { it.titulo }
        assertEquals(listOf("a", "b"), premios.getValue("Mais subiu").ranking.map { it.membro.id })
        assertEquals("+120 RR", premios.getValue("Mais subiu").ranking.first().valor)
        assertEquals("12 partidas", premios.getValue("Mais jogou").ranking.first().valor)
    }

    @Test
    fun kdEVitoriasExigemOMinimoDePartidas() {
        val a = membro("a")
        val b = membro("b")
        val dados = mapOf(
            a to varias("a", 3, k = 30, d = 1), // K/D enorme, mas só 3 partidas: não entra
            b to varias("b", 12, k = 15, d = 10),
        )
        val premios = premiosDoMes(dados, YearMonth.of(2026, 12), zona).associateBy { it.titulo }
        assertEquals(listOf("b"), premios.getValue("Melhor K/D").ranking.map { it.membro.id })
        assertEquals("1,50", premios.getValue("Melhor K/D").ranking.single().valor)
        assertEquals("100%", premios.getValue("Mais vitórias").ranking.single().valor)
    }

    @Test
    fun premioSemNinguemSome_eTempoSoComDuracao() {
        val a = membro("a")
        val dados = mapOf(a to listOf(partida("1", 2026, 12, rr = -10), partida("2", 2026, 12, rr = null)))
        val premios = premiosDoMes(dados, YearMonth.of(2026, 12), zona).associateBy { it.titulo }
        assertNull(premios["Mais subiu"]) // só perdeu RR
        assertNull(premios["Mais tempo de jogo"]) // sem duração lida
        assertNull(premios["Melhor K/D"]) // menos de 10 partidas
        assertEquals("2 partidas", premios.getValue("Mais jogou").ranking.single().valor)
    }

    @Test
    fun mostraSoOsTresPrimeiros() {
        val dados = (1..5).associate { membro("m$it") to varias("m$it-", it) }
        val r = premiosDoMes(dados, YearMonth.of(2026, 12), zona).first { it.titulo == "Mais jogou" }.ranking
        assertEquals(listOf("m5", "m4", "m3"), r.map { it.membro.id })
    }
}
