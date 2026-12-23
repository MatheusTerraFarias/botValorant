package br.lojavava.miras

import br.lojavava.perfil.MapaInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelsTest {
    @Test
    fun buscaCodificaOsNomesEOLado() {
        assertEquals(
            "https://www.youtube.com/results?search_query=valorant+lineups+KAY%2FO+Ascent+attack",
            buscaDePixels("KAY/O", "Ascent", Lado.Ataque),
        )
        assertTrue(buscaDePixels("Sova", "Bind", Lado.Defesa).endsWith("valorant+lineups+Sova+Bind+defense"))
    }

    @Test
    fun linkAceitaSoHttpOuVazio() {
        assertEquals("", linkDePixel("   "))
        assertEquals("https://youtu.be/abc", linkDePixel("  https://youtu.be/abc "))
        assertNull(linkDePixel("youtube.com/abc"))
        assertNull(linkDePixel("javascript:alert(1)"))
        assertNull(linkDePixel("https://exemplo.com/com espaço"))
    }

    @Test
    fun mapasFiltramOsDeModosEspeciaisEOrdenam() {
        val m = mapOf(
            "m/ascent" to MapaInfo("Ascent", "s", "f"),
            "m/bind" to MapaInfo("Bind", "s", "f"),
            "m/duelo" to MapaInfo("Duelo A", "s", "f"),
            "m/piazza" to MapaInfo("Piazza", "s", "f"),
            "m/semimagem" to MapaInfo("Lotus", null, null),
        )
        assertEquals(listOf("Ascent", "Bind"), mapasDeAtaqueEDefesa(m).map { it.second.nome })
    }

    @Test
    fun pixelsViajamPorJsonEIgnoramLixo() {
        val lista = listOf(
            PixelSalvo("m/ascent", "uuid-sova", Lado.Ataque, "Dardo do A", "https://youtu.be/x"),
            PixelSalvo("m/bind", "uuid-viper", Lado.Defesa, "Veneno do B", ""),
        )
        assertEquals(lista, pixelsDeJson(pixelsParaJson(lista)))
        assertEquals(emptyList<PixelSalvo>(), pixelsDeJson("não é json"))
        assertEquals(emptyList<PixelSalvo>(), pixelsDeJson(null))
        val ruim = """[{"mapa":"a","agente":"b","lado":"Nenhum","titulo":"x"},{"mapa":"a","agente":"b","lado":"Ataque","titulo":""}]"""
        assertEquals(emptyList<PixelSalvo>(), pixelsDeJson(ruim))
    }

    @Test
    fun separaPorMapaAgenteELado() {
        val a = PixelSalvo("m1", "a1", Lado.Ataque, "um", "")
        val b = PixelSalvo("m1", "a1", Lado.Defesa, "dois", "")
        val c = PixelSalvo("m2", "a1", Lado.Ataque, "tres", "")
        assertEquals(listOf(a), pixelsDe(listOf(a, b, c), "m1", "a1", Lado.Ataque))
    }

    @Test
    fun `a arte do mapa vem reduzida pelo site, com o endereco original escapado`() {
        assertEquals(
            "https://havenhubb.vercel.app/_next/image?w=640&q=75&url=https%3A%2F%2Fmedia.valorant-api.com%2Fmaps%2Fx%2Fsplash.png",
            arteReduzida("https://media.valorant-api.com/maps/x/splash.png"),
        )
    }
}
