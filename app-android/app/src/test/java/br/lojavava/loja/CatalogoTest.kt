package br.lojavava.loja

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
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
        "/sprays" to """{"data":[{"uuid":"S-1","displayName":"Spray X","displayIcon":"http://i/s.png","fullTransparentIcon":"http://i/st.png"}]}""",
        "/playercards" to """{"data":[{"uuid":"C-1","displayName":"Card X","displayIcon":"http://i/c.png","wideArt":"http://i/cw.png","largeArt":"http://i/cl.png"}]}""",
        "/weapons" to javaClass.classLoader!!.getResource("weapons_skins.json")!!.readText(),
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
        assertEquals(setOf("lv-1", "lv-3"), d.keys)
        val s = d.getValue("lv-1")
        assertEquals("lv-1", s.nivel1)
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
        val faca = d.getValue("lv-3")
        assertEquals("Faca Padrão", faca.nome)
        assertEquals("Faca", faca.arma)
        assertEquals(null, faca.imagem)
        assertEquals(listOf(Variacao("Faca Padrão", null, null)), faca.niveis)
    }

    @Test
    fun detalhesComCacheDe24h() = runTest {
        catalogo().detalhes()
        catalogo().detalhes()
        assertEquals(1, servidor.requestCount)
    }
}
