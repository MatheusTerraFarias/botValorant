package br.lojavava.perfil

import br.lojavava.loja.Ato
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun stat(id: String, inicio: Long?, rr: Int? = null) =
    PartidaStat(id, inicio, "competitive", null, null, true, 1, 1, 0, 0, rr)

class AtoCompletoTest {
    @Test
    fun atosParaEscolherSaoOsQueJaComecaramDoMaisNovoAoMaisAntigo() {
        val atos = mapOf("a" to Ato("Ato 1", 10, 20), "c" to Ato("Ato 3", 30, 98), "futuro" to Ato("Ato 4", 99, 120), "b" to Ato("Ato 2", 20, 30), "x" to Ato("?", null, null))
        assertEquals(listOf("c" to "Ato 3", "b" to "Ato 2", "a" to "Ato 1"), atosRecentes(atos, 50))
        assertEquals(listOf("c" to "Ato 3"), atosRecentes(atos, 50, 1))
    }

    @Test fun paginaVaziaTermina() = assertTrue(paginaTerminou(emptyList(), 100L))

    @Test fun paginaComPartidaAnteriorAoAtoTermina() {
        assertTrue(paginaTerminou(listOf(500L, 90L), 100L))
        assertFalse(paginaTerminou(listOf(500L, 100L), 100L))
    }

    @Test fun semInicioDoAtoSoParaNaPaginaVazia() {
        assertFalse(paginaTerminou(listOf(1L), null))
        assertFalse(paginaTerminou(listOf(null), 100L))
    }

    @Test fun noAtoUsaOsLimites() {
        assertTrue(noAto(150, 100, 200))
        assertFalse(noAto(99, 100, 200))
        assertFalse(noAto(200, 100, 200))
        assertTrue(noAto(5, null, null))
        assertFalse(noAto(null, null, null))
    }

    @Test fun mesclarDeduplicaPorIdComBaseVencendo() {
        val base = listOf(stat("A", 10, rr = 5), stat("b", 30))
        val novas = listOf(stat("a", 10, rr = 99), stat("C", 20))
        val r = mesclarPartidas(base, novas)
        assertEquals(listOf("b", "C", "A"), r.map { it.id })
        assertEquals(5, r.last().rr)
    }

    @Test fun parseHistoricoComInicio() {
        val j = Json.parseToJsonElement("""{"History":[{"MatchID":"AB","GameStartTime":123},{"MatchID":"cd"},{"x":1}]}""").jsonObject
        assertEquals(listOf(EntradaHistorico("ab", 123L), EntradaHistorico("cd", null)), parseHistoricoComInicio(j))
    }

    @Test fun parseRrComInicio() {
        val j = Json.parseToJsonElement("""{"Matches":[{"MatchID":"AB","MatchStartTime":7}]}""").jsonObject
        assertEquals(listOf("ab" to 7L), parseRrComInicio(j))
    }
}
