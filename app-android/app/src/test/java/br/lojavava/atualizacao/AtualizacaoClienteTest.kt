package br.lojavava.atualizacao

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.ServerSocket

class AtualizacaoClienteTest {
    @get:Rule
    val pasta = TemporaryFolder()

    private lateinit var servidor: MockWebServer
    private lateinit var cliente: AtualizacaoCliente

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        cliente = AtualizacaoCliente(OkHttpClient(), servidor.url("/app/").toString())
    }

    @After
    fun encerrar() = servidor.shutdown()

    @Test
    fun versaoNovaDevolveVersao() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"versionCode": 3, "versionName": "1.2"}"""))
        assertEquals(Versao(3, "1.2"), cliente.verificar(2))
        val pedido = servidor.takeRequest()
        assertEquals("GET", pedido.method)
        assertEquals("/app/versao.json", pedido.path)
    }

    @Test
    fun mesmaVersaoOuMaisVelhaEhNulo() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"versionCode": 2, "versionName": "1.1"}"""))
        assertNull(cliente.verificar(2))
        servidor.enqueue(MockResponse().setBody("""{"versionCode": 1, "versionName": "1.0"}"""))
        assertNull(cliente.verificar(2))
    }

    @Test
    fun erro404EhNulo() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404))
        assertNull(cliente.verificar(2))
    }

    @Test
    fun jsonQuebradoEhNulo() = runTest {
        servidor.enqueue(MockResponse().setBody("não é json"))
        assertNull(cliente.verificar(2))
        servidor.enqueue(MockResponse().setBody("""{"versionName": "1.2"}"""))
        assertNull(cliente.verificar(2))
        servidor.enqueue(MockResponse().setBody("""{"versionCode": "abc", "versionName": "1.2"}"""))
        assertNull(cliente.verificar(2))
    }

    @Test
    fun servidorForaEhNulo() = runTest {
        val porta = ServerSocket(0).use { it.localPort } // porta livre, nada escutando
        val fora = AtualizacaoCliente(OkHttpClient(), "http://127.0.0.1:$porta/app/")
        assertNull(fora.verificar(2))
    }

    @Test
    fun baseVaziaEhNuloSemPedido() = runTest {
        val semUrl = AtualizacaoCliente(OkHttpClient(), "")
        assertNull(semUrl.verificar(2))
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun baixarGravaOApk() = runTest {
        val bytes = ByteArray(10_000) { (it % 251).toByte() }
        servidor.enqueue(MockResponse().setBody(Buffer().write(bytes)))
        val destino = pasta.root.resolve("vitrine.apk")

        val arquivo = cliente.baixar(destino)

        assertEquals(destino, arquivo)
        assertArrayEquals(bytes, destino.readBytes())
        assertEquals("/app/vitrine.apk", servidor.takeRequest().path)
        assertFalse(pasta.root.resolve("vitrine.apk.parcial").exists())
    }

    @Test
    fun baixarComErroNaoDeixaArquivo() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(500))
        val destino = pasta.root.resolve("vitrine.apk")
        try {
            cliente.baixar(destino)
            org.junit.Assert.fail("deveria lançar")
        } catch (_: java.io.IOException) {
        }
        assertFalse(destino.exists())
        assertFalse(pasta.root.resolve("vitrine.apk.parcial").exists())
    }
}
