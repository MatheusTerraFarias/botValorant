package br.lojavava.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AbasTest {
    @Test
    fun `teclado que ocupa a tela esconde o menu`() = assertTrue(tecladoOcupaTela(alturaTeclado = 883, barraSistema = 63))

    @Test
    fun `teclado dito visivel mas sem altura nao esconde o menu`() {
        assertFalse(tecladoOcupaTela(alturaTeclado = 63, barraSistema = 63)) // flutuante
        assertFalse(tecladoOcupaTela(alturaTeclado = 0, barraSistema = 63))
        assertFalse(tecladoOcupaTela(alturaTeclado = 0, barraSistema = 0))
    }
}
