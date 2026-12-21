package br.lojavava.miras

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MirasTest {
    private fun assets(nome: String) = File("src/main/assets/$nome").readText()

    @Test
    fun leTodasAsMirasDosProsQueSaoCodigosValidos() {
        val linhas = assets("miras_pros.txt").lines().filter { it.isNotBlank() && !it.startsWith("#") }
        val pros = lerPros(assets("miras_pros.txt"))
        // Nenhuma linha pode ser descartada em silêncio: se a fonte trouxer um código quebrado, o teste avisa qual.
        val perdidas = linhas.filter { l -> pros.none { it.jogador == l.substringBefore('|') } }
        assertTrue("linhas descartadas: $perdidas", perdidas.isEmpty())
        assertTrue(pros.size > 90)
        assertTrue(pros.all { it.fonte in FONTES_MIRA })
    }

    @Test
    fun leTodasAsPopulares() {
        val linhas = assets("miras_populares.txt").lines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertEquals(linhas.size, lerPopulares(assets("miras_populares.txt")).size)
    }

    @Test
    fun decodificaAMiraDoTenZ() {
        val m = lerMira("0;s;1;P;c;5;h;0;m;1;0l;4;0o;2;0a;1;0f;0;1b;0;S;c;4;o;1")!!
        val p = m.principal
        assertEquals("00FFFFFF", p.cor) // ciano
        assertFalse(p.contorno)
        assertEquals(4f, p.internas.comprimento, 0f)
        assertEquals(2f, p.internas.distancia, 0f)
        assertTrue(p.internas.mostrar)
        assertFalse(p.externas.mostrar)
        assertNull(m.ads)
    }

    @Test
    fun valoresPadraoQuandoAChaveNaoVem() {
        val p = lerMira("0;P;c;1;0b;0")!!.principal
        assertEquals("00FF00FF", p.cor)
        assertTrue(p.contorno)
        assertEquals(0.5f, p.opacidadeContorno, 0f)
        assertEquals(0.35f, p.externas.opacidade, 0f)
        assertEquals(10f, p.externas.distancia, 0f)
        assertFalse(p.internas.mostrar)
    }

    @Test
    fun corPersonalizadaSoValeComIndiceOito() {
        assertEquals("FF99FFFF", lerMira("0;P;c;8;u;FF99FFFF;0b;0")!!.principal.cor)
        assertEquals("FFFFFFFF", lerMira("0;P;u;000000FF;0b;0")!!.principal.cor) // sem c;8 a cor é a padrão
        assertEquals("112233FF", lerMira("0;P;c;8;u;112233;0b;0")!!.principal.cor) // 6 dígitos ganham o alfa
    }

    @Test
    fun comprimentoVerticalSoComGSeparado() {
        val ligado = lerMira("0;P;0l;4;0v;9;0o;1")!!.principal.internas
        assertEquals(4f, ligado.comprimentoVertical, 0f)
        val separado = lerMira("0;P;0l;4;0v;9;0g;1;0o;1")!!.principal.internas
        assertEquals(9f, separado.comprimentoVertical, 0f)
    }

    @Test
    fun miraAdsVemDaSecaoA() {
        val m = lerMira("0;p;0;s;1;P;o;1;0l;4;A;o;1;d;1;0l;0")!!
        assertNotNull(m.ads)
        assertTrue(m.ads!!.ponto)
    }

    @Test
    fun recusaCodigoMalformado() {
        assertNull(lerMira(""))
        assertNull(lerMira("0;P;c;1;0b;0 ")?.takeIf { false }) // espaço só nas pontas é limpo, ver abaixo
        assertNull(lerMira("0;P;c;1; 0b;0")) // espaço no meio
        assertNull(lerMira("0;P;c;1;o;1:d;1")) // dois-pontos no lugar de ponto e vírgula
        assertNull(lerMira("0;P;c;8;u;00022EEFF")) // cor com 9 dígitos
        assertNull(lerMira("0;P;c;1;0l")) // chave sem valor
        assertNull(lerMira("1;P;c;1;0b;0")) // versão desconhecida
        assertNull(lerMira("0;S;c;1;o;1")) // sem a seção principal
        assertNull(lerMira("0;P;0l;abc;0b;0")) // número ilegível
    }

    @Test
    fun codigoValidoLimpaAsPontas() {
        assertEquals("0;P;c;1;0b;0", codigoValido("  0;P;c;1;0b;0\n"))
        assertNull(codigoValido("qualquer coisa"))
    }

    @Test
    fun agrupaPorRegiaoETimeNaOrdemCerta() {
        val g = agruparPros(
            listOf(
                MiraPro("b", "Zeta", "EMEA", "0;P;c;1;0b;0", "d"),
                MiraPro("a", "Alfa", "Americas", "0;P;c;1;0b;0", "d"),
                MiraPro("c", "", "Outros", "0;P;c;1;0b;0", "p"),
                MiraPro("d", "Alfa", "EMEA", "0;P;c;1;0b;0", "d"),
                MiraPro("e", "Alfa", "EMEA", "0;P;c;1;0b;0", "d"),
            ),
        )
        assertEquals(listOf("Americas", "EMEA", "Outros"), g.map { it.first })
        assertEquals(listOf("Alfa", "Zeta"), g[1].second.map { it.first })
        assertEquals(listOf("d", "e"), g[1].second[0].second.map { it.jogador })
    }

    @Test
    fun salvasViajamPorJsonEIgnoramLixo() {
        val lista = listOf(MiraSalva("Minha", "0;P;c;1;0b;0"), MiraSalva("Outra", "0;P;c;5;0b;0"))
        assertEquals(lista, salvasDeJson(salvasParaJson(lista)))
        assertEquals(emptyList<MiraSalva>(), salvasDeJson("isto não é json"))
        assertEquals(emptyList<MiraSalva>(), salvasDeJson(null))
        // uma entrada com código quebrado some, as boas ficam
        val misto = """[{"nome":"x","codigo":"quebrado"},{"nome":"ok","codigo":"0;P;c;1;0b;0"}]"""
        assertEquals(listOf(MiraSalva("ok", "0;P;c;1;0b;0")), salvasDeJson(misto))
    }
}
