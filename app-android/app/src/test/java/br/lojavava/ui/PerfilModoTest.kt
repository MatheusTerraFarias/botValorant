package br.lojavava.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PerfilModoTest {
    @Test
    fun avisoDoModo() {
        assertEquals("Carregando 3 partidas…", avisoDoModo(0, 3))
        assertEquals("Carregando 1 partida…", avisoDoModo(2, 1))
        assertEquals("Nenhuma partida desse modo", avisoDoModo(0, 0))
        assertNull(avisoDoModo(2, 0))
    }
}
