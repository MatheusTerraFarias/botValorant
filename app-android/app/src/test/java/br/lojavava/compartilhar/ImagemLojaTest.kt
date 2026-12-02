package br.lojavava.compartilhar


import org.junit.Assert.assertEquals
import org.junit.Test

class ImagemLojaTest {
    @Test
    fun textoComNomeEData() {
        assertEquals("Loja de Matheus · 02/12 — via HavenHub", textoCompartilhar("Matheus", "02/12"))
    }

    @Test
    fun dataEmBrasilia() {
        // 2026-12-03 01:30 UTC ainda é dia 02 em Brasília (UTC-3).
        val utc = 1_796_261_400_000L
        assertEquals("02/12", dataBrasilia(utc))
    }
}
