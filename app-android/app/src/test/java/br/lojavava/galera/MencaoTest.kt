package br.lojavava.galera

import org.junit.Assert.assertEquals
import org.junit.Test

class MencaoTest {
    private val nomes = listOf("Ana", "Ana Nova", "x.(Ç)", "Bruno")
    private fun sugere(t: String, cursor: Int = t.length) = sugestoes(t, cursor, nomes)
    private fun marcados(t: String) = marcados(t, nomes).map { t.substring(it) }

    @Test
    fun sugereQuemComecaComOQueFoiEscritoDepoisDaArroba() {
        assertEquals(nomes, sugere("@"))
        assertEquals(listOf("Ana", "Ana Nova"), sugere("bora @an"))
        assertEquals(listOf("Ana Nova"), sugere("@ana n"))
        assertEquals(listOf("Bruno"), sugere("oi @bru, vem", 7))
        assertEquals(emptyList<String>(), sugere("oi @zé"))
        assertEquals(emptyList<String>(), sugere("@Bruno vem"))
        assertEquals(emptyList<String>(), sugere("eu@"))
        assertEquals(emptyList<String>(), sugere(""))
    }

    @Test
    fun marcarTrocaSoOPedacoEscritoEDeixaOCursorDepoisDoNome() {
        assertEquals("bora @Ana Nova " to 15, marcar("bora @an", 8, "Ana Nova"))
        assertEquals("oi @Bruno , vem" to 10, marcar("oi @bru, vem", 7, "Bruno"))
        assertEquals("oi @Bruno vem" to 10, marcar("oi @bru vem", 7, "Bruno"))
    }

    @Test
    fun destacaONomeInteiroSemLigarParaMaiusculas() {
        assertEquals(listOf("@ana nova", "@Bruno"), marcados("@ana nova e @Bruno!"))
        assertEquals(listOf("@X.(ç)"), marcados("e aí @X.(ç) vem"))
        assertEquals(emptyList<String>(), marcados("@Anabela e Ana"))
        assertEquals(emptyList<IntRange>(), marcados("@ana", emptyList()))
    }
}
