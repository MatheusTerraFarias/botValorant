package br.lojavava.desejos

import br.lojavava.loja.Loja
import br.lojavava.loja.Oferta
import br.lojavava.loja.OfertaNoturna
import br.lojavava.loja.SkinDetalhe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

private fun loja(diaria: List<String>, mercado: List<String>?) = Loja(
    diaria = diaria.map { Oferta(it, 1775) },
    diariaSegundos = 0,
    mercado = mercado?.map { OfertaNoturna(it, 900, 1775, 49) },
    mercadoSegundos = 0,
    acessorios = null,
    acessoriosSegundos = 0,
)

private fun skin(id: String, nome: String) = SkinDetalhe(id, nome, null, emptyList(), emptyList(), "Vandal")

class DesejosTest {
    @Test
    fun `desejo na loja diaria`() {
        val l = loja(listOf("a", "b", "c", "d"), null)
        assertEquals(listOf("b"), desejosNaLoja(setOf("b", "z"), l))
    }

    @Test
    fun `desejo no mercado noturno`() {
        val l = loja(listOf("a", "b", "c", "d"), listOf("m1", "m2"))
        assertEquals(listOf("m2"), desejosNaLoja(setOf("m2"), l))
    }

    @Test
    fun `diaria e mercado juntos sem repetir e ignorando maiusculas`() {
        val l = loja(listOf("a", "b"), listOf("b", "m"))
        assertEquals(listOf("b", "m"), desejosNaLoja(setOf("B", "m"), l))
    }

    @Test
    fun `nenhum desejo na loja`() {
        val l = loja(listOf("a", "b", "c", "d"), listOf("m"))
        assertTrue(desejosNaLoja(setOf("x", "y"), l).isEmpty())
        assertTrue(desejosNaLoja(emptySet(), l).isEmpty())
    }

    @Test
    fun `proxima execucao as 23h UTC e 1h10`() {
        assertEquals(
            Duration.ofMinutes(70),
            proximaExecucao(Instant.parse("2026-12-02T23:00:00Z")),
        )
    }

    @Test
    fun `proxima execucao as 00h20 UTC e 23h50`() {
        assertEquals(
            Duration.ofHours(23).plusMinutes(50),
            proximaExecucao(Instant.parse("2026-12-03T00:20:00Z")),
        )
    }

    @Test
    fun `exatamente 00h10 UTC agenda para o dia seguinte`() {
        assertEquals(Duration.ofHours(24), proximaExecucao(Instant.parse("2026-12-03T00:10:00Z")))
    }

    @Test
    fun `busca no catalogo por nome sem acento e sem maiusculas`() {
        val todas = listOf(skin("1", "Vandal Prime"), skin("2", "Fantasma Reavér"), skin("3", "Clássico Padrão"))
        assertEquals(listOf("2"), buscarSkins(todas, "reaver").map { it.nivel1 })
        assertEquals(listOf("3"), buscarSkins(todas, "CLASSICO").map { it.nivel1 })
        assertTrue(buscarSkins(todas, "  ").isEmpty())
    }
}
