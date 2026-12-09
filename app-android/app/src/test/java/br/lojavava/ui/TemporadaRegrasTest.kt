package br.lojavava.ui

import br.lojavava.loja.Ato
import org.junit.Test
import org.junit.Assert.assertEquals

class TemporadaRegrasTest {
    @Test
    fun nomeDoAtoOuDesconhecido() {
        val atos = mapOf("abc" to Ato("E9 · Ato 3", null, null))
        assertEquals("E9 · Ato 3", nomeAto("ABC", atos))
        assertEquals("Ato desconhecido", nomeAto("zzz", atos))
    }
}
