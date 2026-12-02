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
                pd = base,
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

    private fun enfileirarLogin() {
        servidor.enqueue(
            MockResponse().setResponseCode(303)
                .setHeader("Location", "https://playvalorant.com/opt_in#access_token=TOK")
                .addHeader("Set-Cookie", "ssid=NOVO; Path=/")
        )
        servidor.enqueue(MockResponse().setBody("""{"entitlements_token":"ENT"}"""))
        servidor.enqueue(MockResponse().setBody("""{"sub":"PUUID-1"}"""))
        servidor.enqueue(MockResponse().setBody("""{"data":{"riotClientVersion":"release-99"}}"""))
    }

    @Test
    fun sessaoAbreUmaVezELojaECarteiraReusamOToken() = runTest {
        enfileirarLogin()
        servidor.enqueue(MockResponse().setBody("""{"SkinsPanelLayout":{}}"""))
        servidor.enqueue(MockResponse().setBody("""{"Balances":{"x":1}}"""))

        val s = cliente.abrirSessao("VELHO")
        assertEquals(SessaoRiot("TOK", "ENT", "PUUID-1", "release-99", "NOVO"), s)
        assertEquals(4, servidor.requestCount)

        cliente.loja(s)
        val carteira = cliente.carteira(s)
        assertEquals(6, servidor.requestCount)
        assertTrue(carteira.containsKey("Balances"))

        repeat(4) { servidor.takeRequest() }
        val loja = servidor.takeRequest()
        assertEquals("POST", loja.method)
        assertEquals("/store/PUUID-1", loja.path)
        val wallet = servidor.takeRequest()
        assertEquals("GET", wallet.method)
        assertEquals("/store/v1/wallet/PUUID-1", wallet.path)
        assertEquals("Bearer TOK", wallet.getHeader("Authorization"))
        assertEquals("ENT", wallet.getHeader("X-Riot-Entitlements-JWT"))
        assertEquals("release-99", wallet.getHeader("X-Riot-ClientVersion"))
        assertEquals(CLIENT_PLATFORM, wallet.getHeader("X-Riot-ClientPlatform"))
    }

    @Test
    fun nickVemDoAcctDoUserinfo() = runTest {
        servidor.enqueue(
            MockResponse().setResponseCode(303)
                .setHeader("Location", "https://playvalorant.com/opt_in#access_token=TOK"),
        )
        servidor.enqueue(MockResponse().setBody("""{"entitlements_token":"ENT"}"""))
        servidor.enqueue(
            MockResponse().setBody("""{"sub":"P","acct":{"type":0,"state":"ENABLED","game_name":"Matheco","tag_line":"BR1"}}"""),
        )
        servidor.enqueue(MockResponse().setBody("""{"data":{"riotClientVersion":"v"}}"""))

        val s = cliente.abrirSessao("VELHO")
        assertEquals("Matheco", s.nick)
        assertEquals("P", s.puuid)
        assertTrue("toString não mostra token", !s.toString().contains("TOK"))
    }

    @Test
    fun semAcctNickNulo() = runTest {
        servidor.enqueue(
            MockResponse().setResponseCode(303)
                .setHeader("Location", "https://playvalorant.com/opt_in#access_token=TOK"),
        )
        servidor.enqueue(MockResponse().setBody("""{"entitlements_token":"ENT"}"""))
        servidor.enqueue(MockResponse().setBody("""{"sub":"P","acct":{"game_name":""}}"""))
        servidor.enqueue(MockResponse().setBody("""{"data":{"riotClientVersion":"v"}}"""))
        assertEquals(null, cliente.abrirSessao("VELHO").nick)

        enfileirarLogin()
        assertEquals(null, cliente.abrirSessao("VELHO").nick)
    }

    @Test
    fun getUsaCaminhoNoPdComCabecalhos() = runTest {
        val s = SessaoRiot("TOK", "ENT", "P", "v", "S")
        servidor.enqueue(MockResponse().setBody("""{"ok":true}"""))
        val json = cliente.get(s, "mmr/v1/players/P")
        assertTrue(json.containsKey("ok"))
        val r = servidor.takeRequest()
        assertEquals("GET", r.method)
        assertEquals("/mmr/v1/players/P", r.path)
        assertEquals("Bearer TOK", r.getHeader("Authorization"))
        assertEquals("ENT", r.getHeader("X-Riot-Entitlements-JWT"))
        assertEquals("v", r.getHeader("X-Riot-ClientVersion"))
        assertEquals(CLIENT_PLATFORM, r.getHeader("X-Riot-ClientPlatform"))
    }

    @Test
    fun carteira500LancaErro() = runTest {
        val s = SessaoRiot("TOK", "ENT", "P", "v", "S")
        servidor.enqueue(MockResponse().setResponseCode(500))
        try {
            cliente.carteira(s)
            fail("deveria lançar")
        } catch (_: java.io.IOException) {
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
        assertEquals("https://pd.na.a.pvp.net", u.pd)
    }
}
