package br.lojavava.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConviteRegrasTest {
    @Test
    fun aceitaComHifenMinusculaEEspacos() {
        assertEquals("ABCD2345", normalizarCodigo(" abcd-2345 "))
        assertEquals("ABCD2345", normalizarCodigo("ab cd 23 45"))
        assertEquals("ABCD2345", normalizarCodigo("ABCD2345"))
    }

    @Test
    fun tamanhoErradoEhInvalido() {
        assertNull(normalizarCodigo("ABCD234"))
        assertNull(normalizarCodigo("ABCD23456"))
        assertNull(normalizarCodigo(""))
    }

    @Test
    fun caracteresForaDoAlfabetoSaoInvalidos() {
        for (c in listOf("0", "O", "1", "I", "L")) {
            assertNull(c, normalizarCodigo("ABCD234$c"))
        }
    }
}
