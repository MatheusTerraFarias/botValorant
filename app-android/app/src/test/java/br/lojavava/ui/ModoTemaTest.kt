package br.lojavava.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModoTemaTest {
    @Test fun chaveConhecida() {
        assertEquals(ModoTema.Claro, modoDaChave("claro"))
        assertEquals(ModoTema.Escuro, modoDaChave("escuro"))
        assertEquals(ModoTema.Sistema, modoDaChave("sistema"))
    }

    @Test fun ausenteOuDesconhecidoViraSistema() {
        assertEquals(ModoTema.Sistema, modoDaChave(null))
        assertEquals(ModoTema.Sistema, modoDaChave(""))
        assertEquals(ModoTema.Sistema, modoDaChave("roxo"))
    }

    @Test fun sistemaSegueOAparelho() {
        assertTrue(temaEscuro(ModoTema.Sistema, sistemaEscuro = true))
        assertFalse(temaEscuro(ModoTema.Sistema, sistemaEscuro = false))
    }

    @Test fun claroEEscuroIgnoramOSistema() {
        assertFalse(temaEscuro(ModoTema.Claro, sistemaEscuro = true))
        assertTrue(temaEscuro(ModoTema.Escuro, sistemaEscuro = false))
    }
}
