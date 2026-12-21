package br.lojavava.colecao

import br.lojavava.desejos.Pacote
import br.lojavava.loja.SkinDetalhe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressoLinhasTest {
    private fun skin(id: String, nome: String = id, niveis: List<String> = emptyList()) =
        SkinDetalhe(id, nome, null, emptyList(), emptyList(), "Vandal", outrosNiveis = niveis)

    @Test
    fun separaAsQueTemEAsQueFaltam() {
        val reaver = Pacote("Reaver", null, listOf(skin("a"), skin("b"), skin("c")))
        val p = progressoPorLinha(listOf(reaver), setOf("a", "c")).single()
        assertEquals(listOf("a", "c"), p.tenho.map { it.nivel1 })
        assertEquals(listOf("b"), p.faltam.map { it.nivel1 })
        assertEquals("2 de 3 skins", textoProgresso(p))
        assertFalse(p.completa)
    }

    @Test
    fun nivelDois_contaComoASkin() {
        val linha = Pacote("Oni", null, listOf(skin("a", niveis = listOf("a2", "a3")), skin("b")))
        val p = progressoPorLinha(listOf(linha), setOf("A3")).single() // maiúscula e nível 3
        assertEquals(listOf("a"), p.tenho.map { it.nivel1 })
    }

    @Test
    fun linhaSemNenhumaSkinSuaNaoAparece_eOutrasFicaDeFora() {
        val vazia = Pacote("Prime", null, listOf(skin("x")))
        val outras = Pacote("Outras", null, listOf(skin("a")), sintetico = true)
        assertTrue(progressoPorLinha(listOf(vazia, outras), setOf("a")).isEmpty())
    }

    @Test
    fun maisCompletasPrimeiro_completasNoFim() {
        val metade = Pacote("Metade", null, listOf(skin("m1"), skin("m2")))
        val quase = Pacote("Quase", null, listOf(skin("q1"), skin("q2"), skin("q3")))
        val completa = Pacote("Completa", null, listOf(skin("c1"), skin("c2")))
        val ids = setOf("m1", "q1", "q2", "c1", "c2")
        val ordem = progressoPorLinha(listOf(metade, quase, completa), ids).map { it.pacote.nome }
        assertEquals(listOf("Quase", "Metade", "Completa"), ordem)
    }
}
