package br.lojavava.riot

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class RiotClienteTest {
    private lateinit var servidor: MockWebServer
    private lateinit var cliente: RiotCliente

    @Before
    fun preparar() {
        servidor = MockWebServer()
        servidor.start()
        val base = servidor.url("/").toString().trimEnd('/')
        cliente = RiotCliente(
            OkHttpClient(),
            RiotUrls(
                authorize = "$base/authorize?client_id=play-valorant-web-prod",
                entitlements = "$base/entitlements",
                userinfo = "$base/userinfo",
                versao = "$base/version",
                loja = "$base/store/{puuid}",
            ),
        )
    }

    @After
    fun encerrar() {
        servidor.shutdown()
    }

    @Test
    fun buscaLojaComTokenERenovaSsid() = runTest {
        servidor.enqueue(
            MockResponse().setResponseCode(303)
                .setHeader("Location", "https://playvalorant.com/opt_in#access_token=TOK&scope=openid&token_type=Bearer")
                .addHeader("Set-Cookie", "ssid=NOVO; Path=/; HttpOnly")
        )
        servidor.enqueue(MockResponse().setBody("""{"entitlements_token":"ENT"}"""))
        servidor.enqueue(MockResponse().setBody("""{"sub":"PUUID-1"}"""))
        servidor.enqueue(MockResponse().setBody("""{"data":{"riotClientVersion":"release-99"}}"""))
        servidor.enqueue(MockResponse().setBody("""{"SkinsPanelLayout":{"SingleItemOffersRemainingDurationInSeconds":7}}"""))

        val (json, ssid) = cliente.buscarLoja("VELHO")

        assertEquals("NOVO", ssid)
        assertEquals(
            7,
            json["SkinsPanelLayout"]!!.let { (it as kotlinx.serialization.json.JsonObject)["SingleItemOffersRemainingDurationInSeconds"]!!.jsonPrimitive.int },
        )

        val authorize = servidor.takeRequest()
        assertEquals("GET", authorize.method)
        assertEquals("ssid=VELHO", authorize.getHeader("Cookie"))
        assertEquals(USER_AGENT, authorize.getHeader("User-Agent"))

        val ent = servidor.takeRequest()
        assertEquals("POST", ent.method)
        assertEquals("Bearer TOK", ent.getHeader("Authorization"))

        val info = servidor.takeRequest()
        assertEquals("GET", info.method)
        assertEquals("Bearer TOK", info.getHeader("Authorization"))

        servidor.takeRequest() // versão

        val loja = servidor.takeRequest()
        assertEquals("POST", loja.method)
        assertEquals("/store/PUUID-1", loja.path)
        assertEquals("Bearer TOK", loja.getHeader("Authorization"))
        assertEquals("ENT", loja.getHeader("X-Riot-Entitlements-JWT"))
        assertEquals("release-99", loja.getHeader("X-Riot-ClientVersion"))
        assertEquals(CLIENT_PLATFORM, loja.getHeader("X-Riot-ClientPlatform"))
    }

    @Test
    fun mantemSsidSemSetCookie() = runTest {
        servidor.enqueue(
            MockResponse().setResponseCode(303)
                .setHeader("Location", "https://playvalorant.com/opt_in#access_token=TOK")
        )
        servidor.enqueue(MockResponse().setBody("""{"entitlements_token":"ENT"}"""))
        servidor.enqueue(MockResponse().setBody("""{"sub":"P"}"""))
        servidor.enqueue(MockResponse().setBody("""{"data":{"riotClientVersion":"v"}}"""))
        servidor.enqueue(MockResponse().setBody("""{}"""))

        assertEquals("VELHO", cliente.buscarLoja("VELHO").second)
    }

    @Test
    fun redirecionamentoSemTokenEhCookieExpirado() = runTest {
        servidor.enqueue(
            MockResponse().setResponseCode(303)
                .setHeader("Location", "https://authenticate.riotgames.com/?client_id=play-valorant-web-prod")
        )
        try {
            cliente.buscarLoja("VELHO")
            fail("deveria lançar CookieExpirado")
        } catch (e: CookieExpirado) {
            assertTrue(servidor.requestCount == 1)
        }
    }

    @Test
    fun urlsPadraoIguaisAoBot() {
        val u = RiotUrls()
        assertEquals(
            "https://auth.riotgames.com/authorize?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in" +
                "&client_id=play-valorant-web-prod&response_type=token%20id_token&nonce=1&scope=account%20openid",
            u.authorize,
        )
        assertEquals("https://pd.na.a.pvp.net/store/v3/storefront/{puuid}", u.loja)
    }
}
