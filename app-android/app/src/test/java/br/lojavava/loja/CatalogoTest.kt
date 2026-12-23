package br.lojavava.loja

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CatalogoTest {
    @get:Rule val pasta = TemporaryFolder()
    private lateinit var servidor: MockWebServer

    private val respostas = mapOf(
        "/weapons/skinlevels" to """{"data":[{"uuid":"AB-1","displayName":"Vândalo Teste","displayIcon":"http://i/1.png"},{"uuid":"AB-2","displayName":null,"displayIcon":null}]}""",
        "/buddies/levels" to """{"data":[{"uuid":"B-1","displayName":"Chaveiro X","displayIcon":"http://i/b.png"},{"uuid":"B-2","displayName":null}]}""",
        "/sprays" to """{"data":[{"uuid":"S-1","displayName":"Spray X","displayIcon":"http://i/s.png","fullTransparentIcon":"http://i/st.png","animationGif":"http://i/s.gif"},{"uuid":"S-2","displayName":"Spray Parado","displayIcon":null,"fullTransparentIcon":null,"fullIcon":"http://i/sf.png","animationGif":null}]}""",
        "/playercards" to """{"data":[{"uuid":"C-1","displayName":"Card X","displayIcon":"http://i/c.png","wideArt":"http://i/cw.png","largeArt":"http://i/cl.png","smallArt":"http://i/cs.png"},{"uuid":"C-2","displayName":"Sem arte","smallArt":null}]}""",
        "/weapons" to javaClass.classLoader!!.getResource("weapons_skins.json")!!.readText(),
        "/competitivetiers" to """{"data":[
            {"uuid":"EP-1","tiers":[{"tier":18,"tierName":"VELHO","smallIcon":"http://i/v18.png"}]},
            {"uuid":"EP-2","tiers":[{"tier":0,"tierName":"SEM CLASSIFICAÇÃO","smallIcon":"http://i/0.png"},
              {"tier":18,"tierName":"DIAMANTE 1","smallIcon":"http://i/18s.png","largeIcon":"http://i/18.png"}]}]}""",
        "/maps" to """{"data":[{"uuid":"M-1","displayName":"Ascent","mapUrl":"/Game/Maps/Ascent/Ascent","splash":"http://i/ascent-splash.png","listViewIcon":"http://i/ascent-faixa.png"},{"uuid":"M-2","displayName":"Campo","mapUrl":null}]}""",
        "/agents" to """{"data":[{"uuid":"ADD6443A-41BD-E414-F6AD-E58D267F4E95","displayName":"Jett","displayIcon":"http://i/jett.png","fullPortrait":"http://i/jett-corpo.png","backgroundGradientColors":["25607aff","0f1923ff"],"role":{"displayName":"Duelista"}},{"uuid":"X-1","displayName":"Novo","displayIcon":null,"role":null}]}""",
        "/seasons" to """{"data":[
            {"uuid":"EP-9","displayName":"EPISÓDIO 9","type":null,"startTime":"2025-01-01T00:00:00Z","endTime":"2026-12-31T00:00:00Z","parentUuid":null},
            {"uuid":"ATO-1","displayName":"ATO I","type":"EAresSeasonType::Act","startTime":"2025-01-01T00:00:00Z","endTime":"2026-11-01T00:00:00Z","parentUuid":"EP-9"},
            {"uuid":"ATO-2","displayName":"ATO II","type":"EAresSeasonType::Act","startTime":"2026-11-01T00:00:00Z","endTime":"2026-12-31T00:00:00Z","parentUuid":"EP-9"}]}""",
        "/themes" to """{"data":[{"uuid":"TH-1","displayName":"Reaver"},{"uuid":"TH-2","displayName":null}]}""",
        "/bundles" to """{"data":[{"uuid":"BU-1","displayName":"Reaver","displayIcon":"http://i/bu1.png","displayIcon2":"http://i/bu1b.png"},
            {"uuid":"BU-2","displayName":"Sem segunda","displayIcon":"http://i/bu2.png","displayIcon2":null},
            {"uuid":"BU-3","displayName":"Reaver","displayIcon":"http://i/outro.png","displayIcon2":null}]}""",
        "/contracts" to javaClass.classLoader!!.getResource("contracts.json")!!.readText(),
        "/contenttiers" to """{"data":[{"uuid":"CT-PREMIUM","devName":"Premium","displayIcon":"http://i/premium.png","highlightColor":"d1548dff"},{"uuid":"CT-ULTRA","devName":"Ultra"}]}""",
        "/playertitles" to """{"data":[{"uuid":"T-1","displayName":"Título X","titleText":"O Brabo"},{"uuid":"T-2","displayName":"Título Y","titleText":null}]}""",
    )

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                assertEquals("pt-BR", request.requestUrl!!.queryParameter("language"))
                val corpo = respostas[request.requestUrl!!.encodedPath] ?: return MockResponse().setResponseCode(404)
                return MockResponse().setBody(corpo)
            }
        }
        servidor.start()
    }

    @After
    fun encerrar() = servidor.shutdown()

    private fun catalogo() = Catalogo(OkHttpClient(), pasta.root, servidor.url("/").toString())

    @Test
    fun cardsPeloUuidComSmallArt() = runTest {
        assertEquals(mapOf("c-1" to "http://i/cs.png"), catalogo().cards())
    }

    @Test
    fun skinsComCacheDe24h() = runTest {
        assertEquals(
            mapOf("ab-1" to Item("Vândalo Teste", "http://i/1.png"), "ab-2" to Item("", null)),
            catalogo().skins(),
        )
        catalogo().skins()
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun acessoriosComOsMesmosCamposDoBot() = runTest {
        val cat = catalogo().acessorios()
        assertEquals(Item("Chaveiro X", "http://i/b.png"), cat["b-1"])
        assertEquals(Item("", null), cat["b-2"])
        assertEquals(Item("Spray X", "http://i/st.png"), cat["s-1"])
        assertEquals(Item("Card X", "http://i/cw.png", "http://i/cl.png"), cat["c-1"])
        assertEquals(Item("O Brabo", null), cat["t-1"])
        assertEquals(Item("Título Y", null), cat["t-2"])
    }

    @Test
    fun detalheDoSprayAnimado() = runTest {
        val c = catalogo()
        assertEquals(
            AcessorioDetalhe("s-1", "Spray", "Spray X", listOf("Spray" to "http://i/st.png"), "http://i/s.gif", null),
            c.acessorioDetalhe("S-1"),
        )
        assertEquals(
            AcessorioDetalhe("s-2", "Spray", "Spray Parado", listOf("Spray" to "http://i/sf.png"), null, null),
            c.acessorioDetalhe("s-2"),
        )
    }

    @Test
    fun detalheDoCardNasTresArtes() = runTest {
        val c = catalogo()
        assertEquals(
            AcessorioDetalhe(
                "c-1", "Card", "Card X",
                listOf("Em pé" to "http://i/cl.png", "Deitado" to "http://i/cw.png", "Pequeno" to "http://i/cs.png"),
                null, null,
            ),
            c.acessorioDetalhe("c-1"),
        )
        assertEquals(AcessorioDetalhe("c-2", "Card", "Sem arte", emptyList(), null, null), c.acessorioDetalhe("c-2"))
    }

    @Test
    fun detalheDoChaveiroEDoTitulo() = runTest {
        val c = catalogo()
        assertEquals(
            AcessorioDetalhe("b-1", "Chaveiro", "Chaveiro X", listOf("Chaveiro" to "http://i/b.png"), null, null),
            c.acessorioDetalhe("b-1"),
        )
        assertEquals(AcessorioDetalhe("t-1", "Título", "Título X", emptyList(), null, "O Brabo"), c.acessorioDetalhe("t-1"))
        assertEquals(AcessorioDetalhe("t-2", "Título", "Título Y", emptyList(), null, null), c.acessorioDetalhe("t-2"))
        assertEquals(null, c.acessorioDetalhe("nao-existe"))
    }

    @Test
    fun cacheCorrompidoEhApagadoERebaixado() = runTest {
        java.io.File(pasta.root, "catalogo-weapons-skinlevels.json").writeText("""{"data":[{"uuid":"AB""")
        assertEquals(
            mapOf("ab-1" to Item("Vândalo Teste", "http://i/1.png"), "ab-2" to Item("", null)),
            catalogo().skins(),
        )
        assertEquals(1, servidor.requestCount)
        catalogo().skins()
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun cacheCorrompidoSemRedeDaErroLimpo() = runTest {
        val arquivo = java.io.File(pasta.root, "catalogo-weapons-skinlevels.json")
        arquivo.writeText("""{"data":[{"uuid":"AB""")
        val c = Catalogo(OkHttpClient(), pasta.root, "http://127.0.0.1:1/")
        try {
            c.skins()
            org.junit.Assert.fail("deveria lançar IOException")
        } catch (_: java.io.IOException) {
        }
        org.junit.Assert.assertFalse(arquivo.exists())
    }

    @Test
    fun detalhesPorNivel1ComNiveisCoresEArma() = runTest {
        val d = catalogo().detalhes()
        assertEquals(setOf("lv-1", "lv-3", "lv-4"), d.keys)
        val s = d.getValue("lv-1")
        assertEquals("lv-1", s.nivel1)
        assertEquals("sk-1", s.skinId)
        assertEquals("w-1", s.armaId)
        assertEquals(listOf("ch-1", "ch-2"), s.coresIds)
        assertEquals("Vandal Reaver", s.nome)
        assertEquals("Vandal", s.arma)
        assertEquals(listOf("lv-2"), s.outrosNiveis)
        assertEquals("http://i/skin.png", s.imagem)
        assertEquals(
            listOf(
                Variacao("Vandal Reaver", "http://i/l1.png", null),
                Variacao("Vandal Reaver Nível 2", "http://i/skin.png", "http://v/l2.mp4"),
            ),
            s.niveis,
        )
        assertEquals(
            listOf(
                Variacao("Vandal Reaver", "http://i/c1full.png", null),
                Variacao("Vandal Reaver (Variante 1 Vermelho)", "http://i/c2full.png", "http://v/c2.mp4"),
            ),
            s.cores,
        )
        assertEquals("th-1", s.tema)
        val faca = d.getValue("lv-3")
        assertEquals("th-padrao", faca.tema)
        assertEquals("", d.getValue("lv-4").tema)
        assertEquals("Faca Padrão", faca.nome)
        assertEquals("Faca", faca.arma)
        assertEquals(null, faca.imagem)
        assertEquals(listOf(Variacao("Faca Padrão", null, null)), faca.niveis)
    }

    @Test
    fun armasComCategoriaEmPortuguesImagemESkinPadrao() = runTest {
        val a = catalogo().armas()
        assertEquals(
            mapOf(
                "w-1" to ArmaCatalogo("w-1", "Vandal", "Rifles", "http://i/vandal.png", null),
                "w-2" to ArmaCatalogo("w-2", "Faca", "Corpo a corpo", "http://i/faca.png", "sk-3"),
                // sem defaultSkinUuid: acha a padrão pelo nome
                "w-3" to ArmaCatalogo("w-3", "Classic", "Pistolas", null, "sk-4"),
            ),
            a,
        )
    }

    @Test
    fun armasEDetalhesUsamOMesmoDownload() = runTest {
        val cat = catalogo()
        cat.detalhes()
        cat.armas()
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun precosEstimadosPeloTierDeConteudo() = runTest {
        val cat = catalogo()
        assertEquals(mapOf("lv-1" to 1775), cat.precos())
        assertEquals("ct-premium", cat.detalhes().getValue("lv-1").tierConteudo)
    }

    @Test
    fun categoriasDaRiotViramNomesEmPortugues() {
        assertEquals("SMGs", categoriaArma("EEquippableCategory::SMG"))
        assertEquals("Escopetas", categoriaArma("EEquippableCategory::Shotgun"))
        assertEquals("Pesadas", categoriaArma("EEquippableCategory::Heavy"))
        assertEquals("Snipers", categoriaArma("EEquippableCategory::Sniper"))
        assertEquals("Outras", categoriaArma(null))
    }

    @Test
    fun tiersDoUltimoEpisodioComNomeBonito() = runTest {
        val t = catalogo().tiers()
        assertEquals(br.lojavava.perfil.Tier("Diamante 1", "http://i/18.png"), t[18])
        assertEquals("Sem Classificação", t.getValue(0).nome)
    }

    @Test
    fun mapasPeloCaminhoEAgentesPeloUuid() = runTest {
        assertEquals(
            mapOf(
                "/game/maps/ascent/ascent" to
                    br.lojavava.perfil.MapaInfo("Ascent", "http://i/ascent-splash.png", "http://i/ascent-faixa.png"),
            ),
            catalogo().mapas(),
        )
        assertEquals(
            mapOf(
                "add6443a-41bd-e414-f6ad-e58d267f4e95" to br.lojavava.perfil.AgenteInfo("Jett", "http://i/jett.png", "Duelista", "http://i/jett-corpo.png", listOf("25607aff", "0f1923ff")),
                "x-1" to br.lojavava.perfil.AgenteInfo("Novo", null, null),
            ),
            catalogo().agentes(),
        )
    }

    @Test
    fun temporadaAtualEhOAtoEmAndamento() = runTest {
        val dezembro = java.time.Instant.parse("2026-12-02T12:00:00Z").toEpochMilli()
        val c = Catalogo(OkHttpClient(), pasta.root, servidor.url("/").toString(), agora = { dezembro })
        assertEquals("ato-2", c.temporadaAtual())
        val depois = java.time.Instant.parse("2027-02-01T00:00:00Z").toEpochMilli()
        // Cache "vencido" pelo relógio falso: baixa de novo e não acha ato nenhum.
        assertEquals(null, Catalogo(OkHttpClient(), pasta.root, servidor.url("/").toString(), agora = { depois }).temporadaAtual())
    }

    @Test
    fun detalhesComCacheDe24h() = runTest {
        catalogo().detalhes()
        catalogo().detalhes()
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun detalhesFicaEmMemoriaNaMesmaInstancia() = runTest {
        val cat = catalogo()
        val primeiro = cat.detalhes()
        val segundo = cat.detalhes()
        assertSame("a 2ª chamada não interpreta o JSON de novo", primeiro, segundo)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun detalhesReinterpretaQuandoOArquivoEhRenovado() = runTest {
        val cat = catalogo()
        val primeiro = cat.detalhes()
        val arquivo = java.io.File(pasta.root, "catalogo-weapons.json")
        arquivo.setLastModified(arquivo.lastModified() - 60_000) // outro processo regravou o cache
        val segundo = cat.detalhes()
        assertNotSame(primeiro, segundo)
        assertEquals(primeiro, segundo)
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun temasPeloUuidEBundlesPeloNomeComImagem() = runTest {
        val cat = catalogo()
        assertEquals(mapOf("th-1" to "Reaver", "th-2" to ""), cat.temas())
        // displayIcon2 primeiro; nome repetido fica com o primeiro
        assertEquals(mapOf("Reaver" to "http://i/bu1b.png", "Sem segunda" to "http://i/bu2.png"), cat.bundles())
        cat.temas()
        cat.bundles()
        assertEquals(2, servidor.requestCount)
    }
    @Test
    fun niveisDePasseDosContratosComCache() = runTest {
        val cat = catalogo()
        // níveis pagos e grátis de todo contrato; outros tipos de prêmio ficam de fora
        assertEquals(setOf("nivel-passe-1", "nivel-gratis", "nivel-evento"), cat.niveisDePasse())
        cat.niveisDePasse()
        assertEquals(1, servidor.requestCount)
    }

    @Test
    fun atosComNomeDoEpisodioEDatas() = runTest {
        val atos = catalogo().atos()
        assertEquals(setOf("ato-1", "ato-2"), atos.keys) // episódio não é ato
        val a2 = atos.getValue("ato-2")
        assertEquals("E9 · Ato 2", a2.nome)
        assertEquals(java.time.Instant.parse("2026-11-01T00:00:00Z").toEpochMilli(), a2.inicio)
        assertEquals(java.time.Instant.parse("2026-12-31T00:00:00Z").toEpochMilli(), a2.fim)
    }

    @Test
    fun nomesDeAtoForaDoPadraoFicamComoVem() {
        assertEquals("E10 · Ato 3", nomeAto("EPISÓDIO 10", "ATO III"))
        assertEquals("V25 · Ato 6", nomeAto("V25", "ATO 6"))
        assertEquals("Fechado", nomeAto(null, "Fechado"))
    }

    @Test
    fun tiersDeConteudoComIconeECor() = runTest {
        assertEquals(
            mapOf(
                "ct-premium" to TierConteudo("Premium", "http://i/premium.png", "d1548dff"),
                "ct-ultra" to TierConteudo("Ultra", null, null),
            ),
            catalogo().tiersConteudo(),
        )
    }
}
