package br.lojavava.miras

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideosPixelsTest {
    private val arquivo = listOf("src/main/assets/pixels_videos.txt", "app/src/main/assets/pixels_videos.txt").map(::File).first { it.exists() }

    @Test
    fun todas_as_linhas_do_arquivo_sao_lidas() {
        val linhas = arquivo.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertEquals(linhas.size, lerVideosPixels(arquivo.readText()).size)
    }

    @Test
    fun filtra_por_mapa_agente_e_lado_e_poe_os_de_todos_os_mapas_no_fim() {
        val v = lerVideosPixels(
            """
            Ascent|Sova|ataque|AAAAAAAAAAA|v|So ataque|X
            Ascent|Sova|ambos|BBBBBBBBBBB|s|Ambos|X
            Bind|Sova|ambos|CCCCCCCCCCC|v|Outro mapa|X
            *|sova|ambos|DDDDDDDDDDD|v|Todos|X
            Ascent|Sova|defesa|EEEEEEEEEEE|v|So defesa|X
            """.trimIndent(),
        )
        assertEquals(listOf("AAAAAAAAAAA", "BBBBBBBBBBB", "DDDDDDDDDDD"), videosDe(v, "ascent", "SOVA", Lado.Ataque).map { it.id })
        assertTrue("sova" in agentesComVideo(v, "Bind"))
    }

    @Test
    fun linha_ruim_sai() {
        assertTrue(lerVideosPixels("Ascent|Sova|ataque|curto|v|T|X\nAscent|Sova|nada|AAAAAAAAAAA|v|T|X").isEmpty())
    }
}
