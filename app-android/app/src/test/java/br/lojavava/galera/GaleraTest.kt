package br.lojavava.galera

import br.lojavava.dados.FonteGrupo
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

private val ROTA_GRUPO = """
    {"membros":[
      {"id":"c1","nome":"Ana","nick":"Ana#BR1","card":"CARD-1","tier":21,"rr":45,"rrSemana":38,
       "partidasSemana":5,"kd":1.25,"hs":27,"vitorias":60,"agenteTop":"AG-1","mapaTop":"/Game/Maps/Ascent/Ascent",
       "lojaHoje":["SK-1","sk-2"],"loginExpirou":false,"voce":true},
      {"id":"c2","nome":"Bia","nick":null,"card":null,"tier":null,"rr":null,"rrSemana":0,
       "partidasSemana":0,"kd":null,"hs":null,"vitorias":null,"agenteTop":null,"mapaTop":null,
       "lojaHoje":[],"loginExpirou":true}
    ]}
""".trimIndent()

fun membro(
    id: String = "c",
    nome: String = "N",
    nick: String? = null,
    tier: Int? = null,
    rr: Int? = null,
    rrSemana: Int = 0,
    partidasSemana: Int = 0,
    kd: Double? = null,
    hs: Int? = null,
    vitorias: Int? = null,
    agenteTop: String? = null,
    mapaTop: String? = null,
    voce: Boolean = false,
) = Membro(id, nome, nick, null, tier, rr, rrSemana, partidasSemana, kd, hs, vitorias, agenteTop, mapaTop, emptyList(), false, voce)

class GaleraTest {
    @Test
    fun parseLeOsMembrosComNulos() {
        val m = parseGrupo(Json.parseToJsonElement(ROTA_GRUPO).jsonObject)
        assertEquals(2, m.size)
        assertEquals(
            Membro(
                "c1", "Ana", "Ana#BR1", "card-1", 21, 45, 38, 5, 1.25, 27, 60, "ag-1", "/game/maps/ascent/ascent",
                listOf("sk-1", "sk-2"), loginExpirou = false, voce = true,
            ),
            m[0],
        )
        assertEquals(membro("c2", "Bia").copy(loginExpirou = true), m[1])
    }

    @Test
    fun parsePartidasDoMembro() {
        val json = Json.parseToJsonElement(
            """{"partidas":[{"match_id":"m1","inicio":"2026-12-01T20:00:00Z","fila":"competitive","mapa":"/Game/Maps/Bind/Bind",
               "agente":"AG","venceu":true,"k":20,"d":10,"a":5,"score":5000,"rounds":22,"hs_cabeca":10,"hs_total":40,"rr":18},
               {"match_id":"m2","inicio":null,"fila":null,"mapa":null,"agente":null,"venceu":null,"k":null,"d":null,"a":null,
               "score":null,"rounds":null,"hs_cabeca":null,"hs_total":null,"rr":null}]}""",
        ).jsonObject
        val p = parsePartidasMembro(json)
        assertEquals(
            PartidaMembro("m1", "2026-12-01T20:00:00Z", "competitive", "/game/maps/bind/bind", "ag", true, 20, 10, 5, 5000, 22, 10, 40, 18),
            p[0],
        )
        assertEquals(PartidaMembro("m2", null, null, null, null, null, null, null, null, null, null, null, null, null), p[1])
    }

    @Test
    fun nomeUsaNickSenaoNome() {
        assertEquals("Ana#BR1", nomeMembro(membro(nome = "Ana", nick = "Ana#BR1")))
        assertEquals("Ana", nomeMembro(membro(nome = "Ana", nick = " ")))
    }

    @Test
    fun textoDoRrDaSemana() {
        assertEquals("+38 RR na semana", textoRrSemana(38))
        assertEquals("−12 RR na semana", textoRrSemana(-12))
        assertEquals("0 RR na semana", textoRrSemana(0))
    }

    @Test
    fun formataKdEPercentual() {
        assertEquals("1,25", textoKd(1.25))
        assertEquals("0,80", textoKd(0.8))
        assertEquals("—", textoKd(null))
        assertEquals("27%", textoPct(27))
        assertEquals("—", textoPct(null))
    }

    private val nomes = NomesComparacao(
        tier = { "Tier $it" },
        agente = { if (it == "ag-1") "Jett" else null },
        mapa = { if (it == "/game/maps/ascent/ascent") "Ascent" else null },
    )

    @Test
    fun compararDizQuemGanhaCadaLinha() {
        val eu = membro(tier = 21, rr = 10, kd = 1.1, hs = 30, vitorias = 50, partidasSemana = 3, agenteTop = "ag-1", mapaTop = "/game/maps/ascent/ascent", voce = true)
        val ele = membro(tier = 21, rr = 40, kd = 1.1, hs = 20, vitorias = null, partidasSemana = 7)
        val l = comparar(eu, ele, nomes)
        assertEquals(
            listOf("Elo", "K/D", "HS%", "Vitórias", "Partidas na semana", "Agente favorito", "Mapa favorito"),
            l.map { it.rotulo },
        )
        assertEquals(LinhaComparacao("Elo", "Tier 21 · 10 RR", "Tier 21 · 40 RR", Vencedor.Ele), l[0])
        assertEquals(Vencedor.Empate, l[1].vencedor) // K/D igual
        assertEquals(LinhaComparacao("HS%", "30%", "20%", Vencedor.Eu), l[2])
        assertEquals(LinhaComparacao("Vitórias", "50%", "—", Vencedor.Nenhum), l[3]) // sem dado não compara
        assertEquals(Vencedor.Ele, l[4].vencedor)
        assertEquals(LinhaComparacao("Agente favorito", "Jett", "—", Vencedor.Nenhum), l[5])
        assertEquals(LinhaComparacao("Mapa favorito", "Ascent", "—", Vencedor.Nenhum), l[6])
    }

    @Test
    fun eloComTierMaiorGanhaEQuemNaoTemEloPerde() {
        val alto = membro(tier = 24, rr = 0)
        val baixo = membro(tier = 12, rr = 99)
        assertEquals(Vencedor.Eu, comparar(alto, baixo, nomes)[0].vencedor)
        val semElo = membro()
        val l = comparar(semElo, baixo, nomes)[0]
        assertEquals("Sem elo", l.eu)
        assertEquals(Vencedor.Ele, l.vencedor)
        assertEquals(Vencedor.Nenhum, comparar(semElo, semElo, nomes)[0].vencedor)
    }

    @Test
    fun textoDoElo() {
        assertEquals("Sem elo", textoElo(null, null) { "x" })
        assertEquals("Sem elo", textoElo(0, 0) { "Unranked" })
        assertEquals("Ouro 2 · 55 RR", textoElo(13, 55) { "Ouro 2" })
    }
}

private class FonteGrupoFalsa(val respostas: MutableList<() -> List<Membro>?>) : FonteGrupo {
    var chamadas = 0
    val pedidas = mutableListOf<String?>()
    override suspend fun grupo(chave: String, galera: String?): List<Membro>? {
        chamadas++
        pedidas += galera
        return respostas.removeAt(0)()
    }

    override suspend fun partidasMembro(chave: String, conta: String, dias: Int, galera: String?): List<PartidaMembro>? = null
}

@OptIn(ExperimentalCoroutinesApi::class)
class GaleraViewModelTest {
    @Before
    fun antes() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun depois() = Dispatchers.resetMain()

    @Test
    fun carregaUmaVezPorSessao() = runTest {
        val lista = listOf(membro("c1"))
        val fonte = FonteGrupoFalsa(mutableListOf({ lista }, { emptyList() }))
        val vm = GaleraViewModel(fonte, { "CHAVE" }, {})
        vm.carregar(0)
        advanceUntilIdle()
        vm.carregar(0)
        advanceUntilIdle()
        assertEquals(1, fonte.chamadas)
        assertEquals(EstadoGalera.Pronto(lista), vm.estado.value)
        vm.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoGalera.Pronto(emptyList()), vm.estado.value)
    }

    @Test
    fun trocarDeGaleraLeDeNovo() = runTest {
        var aberta: String? = null
        val fonte = FonteGrupoFalsa(mutableListOf({ emptyList() }, { listOf(membro("c1")) }))
        val vm = GaleraViewModel(fonte, { "CHAVE" }, {}, { aberta })
        vm.carregar(0)
        advanceUntilIdle()
        aberta = "g1"
        vm.carregar(0)
        advanceUntilIdle()
        assertEquals(listOf(null, "g1"), fonte.pedidas)
        assertEquals(EstadoGalera.Pronto(listOf(membro("c1"))), vm.estado.value)
    }

    @Test
    fun atualizarSilenciosoNaoApagaATelaSeFalhar() = runTest {
        val fonte = FonteGrupoFalsa(mutableListOf({ listOf(membro("c1")) }, { null }))
        val vm = GaleraViewModel(fonte, { "CHAVE" }, {})
        vm.carregar(0)
        advanceUntilIdle()
        vm.recarregar(silencioso = true)
        advanceUntilIdle()
        assertEquals(2, fonte.chamadas)
        assertEquals(EstadoGalera.Pronto(listOf(membro("c1"))), vm.estado.value)
    }

    @Test
    fun falhaViraErroETentarDeNovo() = runTest {
        val fonte = FonteGrupoFalsa(mutableListOf({ null }, { emptyList() }))
        val vm = GaleraViewModel(fonte, { "CHAVE" }, {})
        vm.carregar(0)
        advanceUntilIdle()
        assertEquals(EstadoGalera.Erro, vm.estado.value)
        vm.recarregar()
        advanceUntilIdle()
        assertEquals(EstadoGalera.Pronto(emptyList()), vm.estado.value)
    }

    @Test
    fun contaNaoEncontradaChamaContaRemovida() = runTest {
        var removida = false
        val vm = GaleraViewModel(FonteGrupoFalsa(mutableListOf({ throw ContaNaoEncontrada() })), { "CHAVE" }, { removida = true })
        vm.carregar(0)
        advanceUntilIdle()
        assertTrue(removida)
    }

    @Test
    fun semChaveEhErroEPararEsquece() = runTest {
        val fonte = FonteGrupoFalsa(mutableListOf())
        val vm = GaleraViewModel(fonte, { null }, {})
        vm.carregar(0)
        advanceUntilIdle()
        assertEquals(EstadoGalera.Erro, vm.estado.value)
        assertEquals(0, fonte.chamadas)
        vm.parar()
        assertEquals(EstadoGalera.Carregando, vm.estado.value)
    }

    @Test
    fun euEhOMembroMarcadoComoVoce() {
        assertEquals("c2", eu(listOf(membro("c1"), membro("c2", voce = true)))?.id)
        assertNull(eu(listOf(membro("c1"))))
    }

    @Test
    fun noPeriodoContaSoOModoEscolhido() {
        fun p(dia: String, fila: String, k: Int = 10, rr: Int? = null, agente: String = "sova", venceu: Boolean = true) =
            br.lojavava.perfil.PartidaStat("$dia$fila$k", java.time.Instant.parse("${dia}T12:00:00Z").toEpochMilli(), fila, null, agente, venceu, k, 10, 0, 0, rr)
        fun ms(t: String) = java.time.Instant.parse(t).toEpochMilli()
        val ps = listOf(
            p("2026-12-10", "competitive", rr = 20),
            p("2026-12-10", "swiftplay", k = 30, agente = "jett"),
            p("2026-12-01", "swiftplay", agente = "jett", venceu = false),
            p("2026-01-01", "swiftplay", k = 99),
        )
        val semana = inicioSemana(java.time.Instant.parse("2026-12-14T02:00:00Z")) // ainda domingo em Brasília
        assertEquals(ms("2026-12-07T03:00:00Z"), semana)
        val r = noPeriodo(membro(rrSemana = 99), ps, "swiftplay", semana, ms("2026-11-15T00:00:00Z"))
        assertEquals(listOf<Any?>(0, 1, 2.0, 50, "jett"), listOf(r.rrSemana, r.partidasSemana, r.kd, r.vitorias, r.agenteTop))
        assertEquals(20, noPeriodo(membro(), ps, null, semana).rrSemana)
        val nunca = noPeriodo(membro(kd = 3.0), ps, "hurm", semana)
        assertEquals(0, nunca.partidasSemana)
        assertNull(nunca.kd)
    }
}
