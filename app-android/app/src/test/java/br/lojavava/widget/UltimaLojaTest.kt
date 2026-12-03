package br.lojavava.widget

import br.lojavava.loja.Item
import br.lojavava.loja.Loja
import br.lojavava.loja.Oferta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UltimaLojaTest {
    @get:Rule
    val pasta = TemporaryFolder()

    private val exemplo = UltimaLoja(
        nome = "Fulano#BR1",
        itens = listOf(
            ItemWidget("Vandal Teste", "1.775 VP", "aaa.png"),
            ItemWidget("Skin nova", "875 VP", null),
        ),
        viraEm = 1_800_000_000L,
    )

    @Test
    fun `ida e volta pelo JSON`() {
        assertEquals(exemplo, deJson(paraJson(exemplo)))
    }

    @Test
    fun `ida e volta pelo arquivo`() {
        val arq = pasta.root.resolve("ultima_loja.json")
        gravarUltimaLoja(arq, exemplo)
        assertEquals(exemplo, lerUltimaLoja(arq))
        assertFalse(pasta.root.resolve("ultima_loja.json.tmp").exists())
    }

    @Test
    fun `arquivo corrompido vira null`() {
        val arq = pasta.root.resolve("ultima_loja.json")
        arq.writeText("{\"nome\": \"Fu")
        assertNull(lerUltimaLoja(arq))
        arq.writeText("[1,2,3]")
        assertNull(lerUltimaLoja(arq))
        arq.writeText("")
        assertNull(lerUltimaLoja(arq))
    }

    @Test
    fun `sem arquivo vira null`() {
        assertNull(lerUltimaLoja(pasta.root.resolve("nao_existe.json")))
    }

    @Test
    fun `json nao guarda nada alem de nome itens e virada`() {
        val texto = paraJson(exemplo)
        assertFalse(texto.contains("ssid", ignoreCase = true))
        assertFalse(texto.contains("chave", ignoreCase = true))
        assertFalse(texto.contains("token", ignoreCase = true))
    }

    @Test
    fun `monta a partir da loja com as 4 diarias`() {
        val loja = Loja(
            diaria = listOf(
                Oferta("a", 1775), Oferta("b", 875), Oferta("c", 2175), Oferta("d", 1275), Oferta("e", 99),
            ),
            diariaSegundos = 3600,
            mercado = null,
            mercadoSegundos = 0,
            acessorios = null,
            acessoriosSegundos = 0,
        )
        val skins = mapOf("a" to Item("Vandal Teste", "http://img/a"), "c" to Item("", null))
        val u = montarUltimaLoja("Fulano", loja, skins, agoraSegundos = 1_000L) { id -> "$id.png" }
        assertEquals("Fulano", u.nome)
        assertEquals(4_600L, u.viraEm)
        assertEquals(
            listOf(
                ItemWidget("Vandal Teste", "1.775 VP", "a.png"),
                ItemWidget("Skin nova", "875 VP", "b.png"),
                ItemWidget("Skin nova", "2.175 VP", "c.png"),
                ItemWidget("Skin nova", "1.275 VP", "d.png"),
            ),
            u.itens,
        )
    }

    @Test
    fun `titulo com e sem nome`() {
        assertEquals("Loja de Fulano", tituloWidget("Fulano"))
        assertEquals("Sua loja", tituloWidget("  "))
    }

    @Test
    fun `texto da virada em horas`() {
        assertEquals("Vira em 5h", textoViraEm(viraEm = 10_000L + 5 * 3600, agoraSegundos = 10_000L))
        // Arredonda para cima: 4h01 ainda é "5h".
        assertEquals("Vira em 5h", textoViraEm(viraEm = 10_000L + 4 * 3600 + 60, agoraSegundos = 10_000L))
        assertEquals("Vira em menos de 1h", textoViraEm(viraEm = 10_000L + 59 * 60, agoraSegundos = 10_000L))
        assertEquals("Loja já virou — abra o HavenHub", textoViraEm(viraEm = 10_000L, agoraSegundos = 10_000L))
    }

    @Test
    fun `apagar esquece a loja e as miniaturas`() {
        val dir = pasta.newFolder("files")
        gravarUltimaLoja(java.io.File(dir, "ultima_loja.json"), UltimaLoja("Fulano", emptyList(), 0))
        val miniaturas = java.io.File(dir, "widget").apply { mkdirs() }
        java.io.File(miniaturas, "aaaa.png").writeText("png")
        val outro = java.io.File(dir, "outro.txt").apply { writeText("fica") }

        apagarUltimaLoja(dir)

        assertNull(lerUltimaLoja(java.io.File(dir, "ultima_loja.json")))
        assertFalse(miniaturas.exists())
        assertTrue(outro.exists())
        apagarUltimaLoja(dir) // sem nada para apagar: não quebra
    }
}

class ViradaEEloWidgetTest {
    @Test
    fun `contagem em horas e minutos`() {
        assertEquals("Loja vira em 5h 12m", textoContagem(1_000_000L + 5 * 3600 + 12 * 60 + 30, 1_000_000L))
        assertEquals("Loja vira em 42m", textoContagem(1_000_000L + 42 * 60, 1_000_000L))
        assertEquals("Loja já virou", textoContagem(1_000_000L, 1_000_100L))
    }

    @Test
    fun `elo do widget leva tier RR e ultima variacao`() {
        val d = montarEloWidget(br.lojavava.perfil.Elo(5, 45, 6), mapOf(5 to br.lojavava.perfil.Tier("DIAMANTE 1", "u")), -15, "elo.png")
        assertEquals(EloWidgetDados("Diamante 1", 45, -15, "elo.png"), d)
        assertEquals(d, eloDeJson(eloParaJson(d)))
    }
}
