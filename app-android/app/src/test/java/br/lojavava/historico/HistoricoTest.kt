package br.lojavava.historico

import br.lojavava.dados.FonteHistorico
import br.lojavava.loja.Oferta
import br.lojavava.loja.OfertaAcessorio
import br.lojavava.loja.OfertaNoturna
import br.lojavava.painel.ContaNaoEncontrada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val ROTA = """
    {"dias":[
      {"data":"2026-12-02",
       "diaria":[{"id":"aaaa","preco":1775},{"id":"bbbb","preco":875}],
       "mercado":[{"id":"cccc","preco":900,"preco_original":1775,"desconto":49}],
       "acessorios":[{"id":"dddd","tipo":"dd3bf334-87f3-40bd-b043-682a57a8dc3a","preco":3000}]},
      {"data":"2026-12-01",
       "diaria":[{"id":"AAAA","preco":1775}],
       "mercado":null,
       "acessorios":null}
    ]}
""".trimIndent()

private fun dia(data: String, diaria: List<String>, mercado: List<String>? = null, acessorios: List<String>? = null) =
    DiaHistorico(
        data,
        diaria.map { Oferta(it, 0) },
        mercado?.map { OfertaNoturna(it, 0, 0, 0) },
        acessorios?.map { OfertaAcessorio(it, "t", 0) },
    )

class HistoricoTest {
    @Test
    fun parseLeOsDiasDaRota() {
        val dias = parseHistorico(Json.parseToJsonElement(ROTA).jsonObject)
        assertEquals(
            listOf(
                DiaHistorico(
                    "2026-12-02",
                    listOf(Oferta("aaaa", 1775), Oferta("bbbb", 875)),
                    listOf(OfertaNoturna("cccc", 900, 1775, 49)),
                    listOf(OfertaAcessorio("dddd", "dd3bf334-87f3-40bd-b043-682a57a8dc3a", 3000)),
                ),
                DiaHistorico("2026-12-01", listOf(Oferta("aaaa", 1775)), null, null),
            ),
            dias,
        )
    }

    @Test
    fun parseSemDiasEhListaVazia() {
        assertEquals(emptyList<DiaHistorico>(), parseHistorico(Json.parseToJsonElement("""{"dias":[]}""").jsonObject))
    }

    @Test
    fun maisApareceramContaDiariaEMercadoOrdenaEDesempata() {
        val dias = listOf(
            dia("2026-12-03", listOf("b", "c", "a"), acessorios = listOf("x", "x", "x")),
            dia("2026-12-02", listOf("c", "d"), mercado = listOf("b")),
            dia("2026-12-01", listOf("a", "e")),
        )
        assertEquals(
            listOf("a" to 2, "b" to 2, "c" to 2, "d" to 1, "e" to 1),
            maisApareceram(dias),
        )
        assertEquals(listOf("a" to 2, "b" to 2), maisApareceram(dias, 2))
        assertEquals(emptyList<Pair<String, Int>>(), maisApareceram(emptyList()))
    }

    @Test
    fun mercadoNoturnoContaUmaVezPorMercado() {
        val dias = listOf(
            dia("2026-12-05", emptyList(), mercado = listOf("m")),
            dia("2026-12-04", emptyList(), mercado = listOf("m")),
            dia("2026-12-03", emptyList(), mercado = listOf("m")),
            dia("2026-12-02", emptyList()),
            dia("2026-12-01", emptyList(), mercado = listOf("m")),
        )
        // um mercado de 3 dias + outro mercado separado = 2
        assertEquals(listOf("m" to 2), maisApareceram(dias))
    }

    @Test
    fun vezAnteriorIgnoraALojaAbertaAgora() {
        val dias = listOf(
            dia("2026-12-23", listOf("a"), mercado = listOf("x")),
            dia("2026-12-22", listOf("b"), mercado = listOf("x")),
            dia("2026-12-02", listOf("a")),
            dia("2026-11-30", listOf("b"), mercado = listOf("x")),
        )
        fun diz(id: String) = vezAnterior(dias, id, "2026-12-23")
        assertEquals("Última vez há 21 dias", diz("a"))
        assertEquals("Última vez há 23 dias", diz("x"))
        assertEquals("Última vez ontem", diz("b")) // a loja nova ainda não foi guardada
        assertEquals("Primeira vez desde 30/11", diz("z"))
        assertNull(vezAnterior(emptyList(), "z", "2026-12-23"))
    }

    @Test
    fun jaVieramTrazVezesEUltimaDataDaMaisRecenteParaAMaisAntiga() {
        val dias = listOf(dia("2026-12-03", listOf("a")), dia("2026-12-02", listOf("b")), dia("2026-12-01", listOf("a")))
        assertEquals(listOf(JaVeio("a", 2, "2026-12-03"), JaVeio("b", 1, "2026-12-02")), jaVieram(dias))
        assertEquals("01/12, há 22 dias", quandoFoi("2026-12-01", "2026-12-23"))
        assertEquals("23/12, hoje", quandoFoi("2026-12-23", "2026-12-23"))
    }

    @Test
    fun dataCurtaViraDiaMes() {
        assertEquals("02/12", dataCurta("2026-12-02"))
        assertEquals("algo", dataCurta("algo"))
    }
}

private class FonteFalsa(val respostas: MutableList<() -> List<DiaHistorico>?>) : FonteHistorico {
    var chamadas = 0
    override suspend fun historico(chave: String): List<DiaHistorico>? {
        chamadas++
        return respostas.removeAt(0)()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HistoricoViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun depois() = Dispatchers.resetMain()

    @Test
    fun carregaUmaVezSo() = runTest {
        val fonte = FonteFalsa(mutableListOf({ listOf(dia("2026-12-02", listOf("a"))) }))
        val vm = HistoricoViewModel(fonte, { "CHAVE" }, {})
        vm.carregar(0)
        advanceUntilIdle()
        vm.carregar(0)
        advanceUntilIdle()
        assertEquals(1, fonte.chamadas)
        assertEquals(EstadoHistorico.Pronto(listOf(dia("2026-12-02", listOf("a")))), vm.estado.value)
    }

    @Test
    fun sessaoNovaBuscaDeNovo() = runTest {
        val fonte = FonteFalsa(mutableListOf({ null }, { emptyList() }))
        val vm = HistoricoViewModel(fonte, { "CHAVE" }, {})
        vm.carregar(0)
        advanceUntilIdle()
        vm.carregar(1)
        advanceUntilIdle()
        assertEquals(2, fonte.chamadas)
        assertEquals(EstadoHistorico.Pronto(emptyList()), vm.estado.value)
    }

    @Test
    fun falhaViraErroETentarDeNovoBuscaOutraVez() = runTest {
        val fonte = FonteFalsa(mutableListOf({ null }, { emptyList() }))
        val vm = HistoricoViewModel(fonte, { "CHAVE" }, {})
        vm.carregar(0)
        advanceUntilIdle()
        assertEquals(EstadoHistorico.Erro, vm.estado.value)
        vm.recarregar()
        advanceUntilIdle()
        assertEquals(EstadoHistorico.Pronto(emptyList()), vm.estado.value)
    }

    @Test
    fun contaNaoEncontradaChamaContaRemovida() = runTest {
        var removida = false
        val fonte = FonteFalsa(mutableListOf({ throw ContaNaoEncontrada() }))
        val vm = HistoricoViewModel(fonte, { "CHAVE" }, { removida = true })
        vm.carregar(0)
        advanceUntilIdle()
        assertTrue(removida)
    }

    @Test
    fun semChaveEhErro() = runTest {
        val fonte = FonteFalsa(mutableListOf())
        val vm = HistoricoViewModel(fonte, { null }, {})
        vm.carregar(0)
        advanceUntilIdle()
        assertEquals(EstadoHistorico.Erro, vm.estado.value)
        assertEquals(0, fonte.chamadas)
    }
}
