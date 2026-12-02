package br.lojavava.painel

import br.lojavava.historico.DiaHistorico
import br.lojavava.loja.Oferta
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.ServerSocket

class PainelClienteTest {
    private lateinit var servidor: MockWebServer
    private lateinit var cliente: PainelCliente

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        cliente = PainelCliente(OkHttpClient(), servidor.url("/").toString().trimEnd('/'))
    }

    @After
    fun encerrar() = servidor.shutdown()

    @Test
    fun conectarFazPostEDevolveConectado() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"nome":"Fulano","chave":"CHAVE-123"}"""))

        assertEquals(Conectado("Fulano", "CHAVE-123"), cliente.conectar("abcd-1234", "SSID"))

        val pedido = servidor.takeRequest()
        assertEquals("POST", pedido.method)
        assertEquals("/api/app/conectar", pedido.path)
        val corpo = Json.parseToJsonElement(pedido.body.readUtf8()).jsonObject
        assertEquals("abcd-1234", corpo["codigo"]!!.jsonPrimitive.content)
        assertEquals("SSID", corpo["ssid"]!!.jsonPrimitive.content)
    }

    @Test
    fun conectar403EhConviteInvalido() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(403).setBody("""{"erro":"convite inválido"}"""))
        try {
            cliente.conectar("X", "SSID")
            fail("deveria lançar ConviteInvalido")
        } catch (_: ConviteInvalido) {
        }
    }

    @Test
    fun conectar400EhConviteInvalido() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(400).setBody("""{"erro":"código malformado"}"""))
        try {
            cliente.conectar("X", "SSID")
            fail("deveria lançar ConviteInvalido")
        } catch (_: ConviteInvalido) {
        }
    }

    @Test
    fun atualizarDevolveNome() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"nome":"Fulano"}"""))
        assertEquals("Fulano", cliente.atualizar("CHAVE", "SSID"))
        val pedido = servidor.takeRequest()
        assertEquals("/api/app/atualizar", pedido.path)
        val corpo = Json.parseToJsonElement(pedido.body.readUtf8()).jsonObject
        assertEquals("CHAVE", corpo["chave"]!!.jsonPrimitive.content)
        assertEquals("SSID", corpo["ssid"]!!.jsonPrimitive.content)
    }

    @Test
    fun atualizar404EhContaNaoEncontrada() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404).setBody("""{"erro":"conta não encontrada"}"""))
        try {
            cliente.atualizar("CHAVE", "SSID")
            fail("deveria lançar ContaNaoEncontrada")
        } catch (_: ContaNaoEncontrada) {
        }
    }

    @Test
    fun estadoDevolveEstado() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"nome":"Fulano","status":"ok","ativo":true}"""))
        assertEquals(Estado("Fulano", "ok", true), cliente.estado("CHAVE"))
        assertEquals("/api/app/estado", servidor.takeRequest().path)
    }

    @Test
    fun estado404EhContaNaoEncontrada() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404).setBody("""{"erro":"conta não encontrada"}"""))
        try {
            cliente.estado("CHAVE")
            fail("deveria lançar ContaNaoEncontrada")
        } catch (_: ContaNaoEncontrada) {
        }
    }

    @Test
    fun estadoComJsonQuebradoEhNulo() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"nome":"Fulano"}"""))
        assertNull(cliente.estado("CHAVE"))
        servidor.enqueue(MockResponse().setBody("não é json"))
        assertNull(cliente.estado("CHAVE"))
    }

    @Test
    fun estadoComErro500EhNulo() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(500))
        assertNull(cliente.estado("CHAVE"))
    }

    @Test
    fun estadoComServidorForaEhNulo() = runTest {
        val porta = ServerSocket(0).use { it.localPort } // porta livre, nada escutando
        val fora = PainelCliente(OkHttpClient(), "http://127.0.0.1:$porta")
        assertNull(fora.estado("CHAVE"))
    }

    @Test
    fun historicoDevolveDias() = runTest {
        servidor.enqueue(
            MockResponse().setBody(
                """{"dias":[{"data":"2026-12-02","diaria":[{"id":"aaaa","preco":1775}],"mercado":null,"acessorios":null}]}""",
            ),
        )
        assertEquals(
            listOf(DiaHistorico("2026-12-02", listOf(Oferta("aaaa", 1775)), null, null)),
            cliente.historico("CHAVE"),
        )
        val pedido = servidor.takeRequest()
        assertEquals("/api/app/historico", pedido.path)
        val corpo = Json.parseToJsonElement(pedido.body.readUtf8()).jsonObject
        assertEquals("CHAVE", corpo["chave"]!!.jsonPrimitive.content)
    }

    @Test
    fun historico404EhContaNaoEncontrada() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404).setBody("""{"erro":"conta não encontrada"}"""))
        try {
            cliente.historico("CHAVE")
            fail("deveria lançar ContaNaoEncontrada")
        } catch (_: ContaNaoEncontrada) {
        }
    }

    @Test
    fun historicoComFalhaEhNulo() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(500))
        assertNull(cliente.historico("CHAVE"))
        servidor.enqueue(MockResponse().setBody("""{"dias":[{"data":"x"}]}"""))
        assertNull(cliente.historico("CHAVE"))
        servidor.enqueue(MockResponse().setBody("não é json"))
        assertNull(cliente.historico("CHAVE"))
    }

    private val html404 = "<!DOCTYPE html><html><body>404: This page could not be found.</body></html>"

    @Test
    fun historico404GenericoEhNuloENaoContaNaoEncontrada() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404).setBody(html404))
        assertNull(cliente.historico("CHAVE"))
        servidor.enqueue(MockResponse().setResponseCode(404))
        assertNull(cliente.historico("CHAVE"))
        servidor.enqueue(MockResponse().setResponseCode(404).setBody("""{"erro":"outra coisa"}"""))
        assertNull(cliente.historico("CHAVE"))
    }

    @Test
    fun estado404GenericoEhNulo() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404).setBody(html404))
        assertNull(cliente.estado("CHAVE"))
    }

    @Test
    fun atualizar404GenericoEhIOException() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404).setBody(html404))
        try {
            cliente.atualizar("CHAVE", "SSID")
            fail("deveria lançar IOException")
        } catch (_: ContaNaoEncontrada) {
            fail("404 genérico não é ContaNaoEncontrada")
        } catch (_: java.io.IOException) {
        }
    }
}
