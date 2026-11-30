package br.lojavava.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginRegrasTest {
    @Test
    fun uaDeNavegadorTiraMarcasDeWebView() {
        val wv = "Mozilla/5.0 (Linux; Android 14; SM-S911B; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.39 Mobile Safari/537.36"
        assertEquals(
            "Mozilla/5.0 (Linux; Android 14; SM-S911B) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.6778.39 Mobile Safari/537.36",
            uaDeNavegador(wv),
        )
    }

    @Test
    fun extraiSsidDoCabecalhoDeCookies() {
        assertEquals("abc.def=", extrairSsid("tdid=1; ssid=abc.def=; clid=uw1"))
        assertEquals("X", extrairSsid("ssid=X"))
    }

    @Test
    fun semSsidEhNulo() {
        assertNull(extrairSsid(null))
        assertNull(extrairSsid(""))
        assertNull(extrairSsid("tdid=1; sub=2"))
        assertNull(extrairSsid("ssid="))
        assertNull(extrairSsid("xssid=Y"))
    }

    @Test
    fun reconheceRetornoParaPlayValorant() {
        assertTrue(ehRetornoRiot("https://playvalorant.com/opt_in#access_token=T"))
        assertTrue(ehRetornoRiot("https://www.playvalorant.com/pt-br/"))
        assertFalse(ehRetornoRiot("https://auth.riotgames.com/authorize?redirect_uri=https%3A%2F%2Fplayvalorant.com"))
        assertFalse(ehRetornoRiot("https://playvalorant.com.evil.example/"))
        assertFalse(ehRetornoRiot(null))
    }
}
