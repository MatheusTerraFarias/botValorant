package br.lojavava.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntrarNoSiteTest {
    @Test
    fun aceitaODigitadoEODoQr() {
        assertEquals("ABCD2345", codigoDoSite("abcd-2345 "))
        assertEquals("ABCD2345", codigoDoSite("https://painel-valorant.vercel.app/entrar#ABCD2345"))
    }

    @Test
    fun recusaOutrosTextos() {
        listOf("", "ABCD234", "ABCD23456", "https://exemplo.com/x", "ABCD-01O!").forEach { assertNull(it, codigoDoSite(it)) }
    }
}
