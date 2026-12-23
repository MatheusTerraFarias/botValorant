package br.lojavava.painel

import br.lojavava.historico.DiaHistorico
import br.lojavava.loja.Oferta
import br.lojavava.galera.ResumoChat
import br.lojavava.galera.textoDoAviso
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun entrarFazPostSoComSsidEDevolveConectado() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"nome":"Zeus","chave":"CHAVE-123"}"""))

        assertEquals(Conectado("Zeus", "CHAVE-123"), cliente.entrar("SSID"))

        val pedido = servidor.takeRequest()
        assertEquals("POST", pedido.method)
        assertEquals("/api/app/entrar", pedido.path)
        val corpo = Json.parseToJsonElement(pedido.body.readUtf8()).jsonObject
        assertEquals(setOf("ssid"), corpo.keys)
        assertEquals("SSID", corpo["ssid"]!!.jsonPrimitive.content)
    }

    @Test
    fun entrar403EhLoginInvalido() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(403).setBody("""{"erro":"login inválido"}"""))
        try {
            cliente.entrar("SSID")
            fail("deveria lançar LoginInvalido")
        } catch (_: LoginInvalido) {
        }
    }

    @Test
    fun entrar503EhIOException() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(503).setBody("""{"erro":"tente de novo"}"""))
        try {
            cliente.entrar("SSID")
            fail("deveria lançar IOException")
        } catch (_: LoginInvalido) {
            fail("503 não é login inválido")
        } catch (_: java.io.IOException) {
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
    fun atualizar403DeOutraContaTrazONome() = runTest {
        servidor.enqueue(
            MockResponse().setResponseCode(403).setBody("""{"erro":"outra conta Riot","nome":"Ana"}"""),
        )
        try {
            cliente.atualizar("CHAVE", "SSID")
            fail("deveria lançar OutraContaRiot")
        } catch (e: OutraContaRiot) {
            assertEquals("Ana", e.nome)
        }
    }

    @Test
    fun atualizar403DeLoginEhLoginInvalido() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(403).setBody("""{"erro":"login inválido"}"""))
        try {
            cliente.atualizar("CHAVE", "SSID")
            fail("deveria lançar LoginInvalido")
        } catch (_: LoginInvalido) {
        }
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
    fun estadoTrazAPermissaoDeAvisar() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"nome":"Wallaf","status":"ok","ativo":true,"podeNotificar":true}"""))
        assertEquals(Estado("Wallaf", "ok", true, podeNotificar = true), cliente.estado("CHAVE"))
    }

    @Test
    fun estadoTrazQuemEstaEsperandoAprovacao() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"nome":"W","status":"ok","ativo":true,"podeNotificar":true,"esperando":[{"id":"c9","nome":"Zeus"}]}"""))
        assertEquals(listOf(ContaNova("c9", "Zeus")), cliente.estado("CHAVE")!!.esperando)
    }

    @Test
    fun pedirParaEntrarEOEstadoDoPedido() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"ok":true}"""))
        cliente.pedirParaEntrar("CHAVE")
        assertEquals("/api/app/pedir-galera", servidor.takeRequest().path)
        servidor.enqueue(MockResponse().setBody("""{"nome":"Z","status":"ok","ativo":false,"pediu":true}"""))
        assertTrue(cliente.estado("CHAVE")!!.pediu)
    }

    @Test
    fun loginSite403EhSemPermissao() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(403).setBody("""{"erro":"conta inativa"}"""))
        try {
            cliente.loginSite("CHAVE", "ABCD2345")
            fail("deveria lançar SemPermissao")
        } catch (_: SemPermissao) {
        }
    }

    @Test
    fun decidirContaMandaADecisaoEDizSeValeu() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"ok":true}"""))
        assertTrue(cliente.decidirConta("CHAVE", "c9", aprovar = true))
        val r = servidor.takeRequest()
        assertEquals("/api/app/decidir-conta", r.path)
        assertEquals("""{"chave":"CHAVE","conta":"c9","decisao":"aprovar"}""", r.body.readUtf8())
        servidor.enqueue(MockResponse().setBody("""{"ok":false}"""))
        assertFalse(cliente.decidirConta("CHAVE", "c9", aprovar = false))
        assertTrue("recusar" in servidor.takeRequest().body.readUtf8())
        servidor.enqueue(MockResponse().setResponseCode(403).setBody("""{"erro":"sem permissão"}"""))
        try {
            cliente.decidirConta("CHAVE", "c9", aprovar = true)
            fail("deveria lançar SemPermissao")
        } catch (_: SemPermissao) {
        }
    }

    @Test
    fun registrarDispositivoManda_chave_e_token() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"ok":true}"""))
        cliente.registrarDispositivo("CHAVE", "TOKEN-FCM")
        val pedido = servidor.takeRequest()
        assertEquals("/api/app/dispositivo", pedido.path)
        val corpo = Json.parseToJsonElement(pedido.body.readUtf8()).jsonObject
        assertEquals("CHAVE", corpo["chave"]!!.jsonPrimitive.content)
        assertEquals("TOKEN-FCM", corpo["token"]!!.jsonPrimitive.content)
    }

    @Test
    fun avisarAtualizacaoOk() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"ok":true}"""))
        cliente.avisarAtualizacao("CHAVE")
        assertEquals("/api/app/avisar-atualizacao", servidor.takeRequest().path)
    }

    @Test
    fun avisarAtualizacao403ESemPermissaoE429EMuitosPedidos() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(403).setBody("""{"erro":"sem permissão"}"""))
        try {
            cliente.avisarAtualizacao("CHAVE")
            fail("deveria lançar SemPermissao")
        } catch (_: SemPermissao) {
        }
        servidor.enqueue(MockResponse().setResponseCode(429).setBody("""{"erro":"aguarde um minuto"}"""))
        try {
            cliente.avisarAtualizacao("CHAVE")
            fail("deveria lançar MuitosPedidos")
        } catch (_: MuitosPedidos) {
        }
    }

    @Test
    fun loginSiteMandaChaveECodigo() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"ok":true}"""))
        cliente.loginSite("CHAVE", "ABCD2345")
        val r = servidor.takeRequest()
        assertEquals("/api/app/login-site", r.path)
        assertEquals("""{"chave":"CHAVE","codigo":"ABCD2345"}""", r.body.readUtf8())
    }

    @Test
    fun loginSite410EhCodigoVencido() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(410).setBody("""{"erro":"código vencido"}"""))
        try {
            cliente.loginSite("CHAVE", "ABCD2345")
            fail("deveria lançar CodigoVencido")
        } catch (_: CodigoVencido) {
        }
    }

    @Test
    fun loginSite429EhMuitosPedidos() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(429).setBody("""{"erro":"calma"}"""))
        try {
            cliente.loginSite("CHAVE", "ABCD2345")
            fail("deveria lançar MuitosPedidos")
        } catch (_: MuitosPedidos) {
        }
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

    @Test
    fun grupoDevolveMembros() = runTest {
        servidor.enqueue(
            MockResponse().setBody(
                """{"membros":[{"id":"c1","nome":"Ana","nick":"Ana#1","card":null,"tier":12,"rr":30,"rrSemana":-5,""" +
                    """"partidasSemana":2,"kd":0.9,"hs":18,"vitorias":50,"agenteTop":null,"mapaTop":null,""" +
                    """"lojaHoje":["a"],"loginExpirou":false,"voce":false,"puuid":"P-ANA"}]}""",
            ),
        )
        val m = cliente.grupo("CHAVE")!!.single()
        assertEquals("c1", m.id)
        assertEquals(-5, m.rrSemana)
        assertEquals(listOf("a"), m.lojaHoje)
        assertEquals("p-ana", m.puuid)
        val pedido = servidor.takeRequest()
        assertEquals("/api/app/grupo", pedido.path)
        val corpo = Json.parseToJsonElement(pedido.body.readUtf8()).jsonObject
        assertEquals(setOf("chave"), corpo.keys)
    }

    @Test
    fun grupo404EhContaNaoEncontradaEFalhaEhNulo() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404).setBody("""{"erro":"conta não encontrada"}"""))
        try {
            cliente.grupo("CHAVE")
            fail("deveria lançar ContaNaoEncontrada")
        } catch (_: ContaNaoEncontrada) {
        }
        servidor.enqueue(MockResponse().setResponseCode(500))
        assertNull(cliente.grupo("CHAVE"))
        servidor.enqueue(MockResponse().setBody("""{"membros":[{"id":"x"}]}"""))
        assertNull(cliente.grupo("CHAVE"))
    }

    @Test
    fun partidasMembroMandaContaEDevolvePartidas() = runTest {
        servidor.enqueue(
            MockResponse().setBody(
                """{"partidas":[{"match_id":"m1","inicio":null,"fila":"competitive","mapa":null,"agente":null,""" +
                    """"venceu":false,"k":3,"d":9,"a":1,"score":null,"rounds":13,"hs_cabeca":1,"hs_total":10,"rr":-20}]}""",
            ),
        )
        val p = cliente.partidasMembro("CHAVE", "c2")!!.single()
        assertEquals("m1", p.matchId)
        assertEquals(-20, p.rr)
        val pedido = servidor.takeRequest()
        assertEquals("/api/app/partidas-membro", pedido.path)
        val corpo = Json.parseToJsonElement(pedido.body.readUtf8()).jsonObject
        assertEquals("c2", corpo["conta"]!!.jsonPrimitive.content)
        assertEquals("30", corpo["dias"]!!.toString()) // número, não texto: o painel só aceita número
        assertNull(p.dano)
        assertNull(p.extra)
    }

    @Test
    fun partidasMembroComCamposNovosEDias() = runTest {
        servidor.enqueue(
            MockResponse().setBody(
                """{"partidas":[{"match_id":"m1","inicio":null,"fila":null,"mapa":null,"agente":null,"venceu":true,""" +
                    """"k":1,"d":1,"a":1,"score":null,"rounds":20,"hs_cabeca":null,"hs_total":null,"rr":null,""" +
                    """"dano":3100,"duracao_ms":1800000,"temporada":"ATO-2",""" +
                    """"extra":{"armas":{"VANDAL":{"abates":5,"rounds":9,"roundsGanhos":4}},"aliados":["P-ANA"],"adversarios":["p-x"]}}]}""",
            ),
        )
        val p = cliente.partidasMembro("CHAVE", "c2", 120)!!.single()
        assertEquals(3100, p.dano)
        assertEquals(1_800_000L, p.duracaoMs)
        assertEquals("ato-2", p.temporada)
        assertEquals(
            br.lojavava.perfil.ExtraPartida(
                mapOf("vandal" to br.lojavava.perfil.UsoArma(5, 9, 4)), listOf("p-ana"), listOf("p-x"),
            ),
            p.extra,
        )
        val corpo = Json.parseToJsonElement(servidor.takeRequest().body.readUtf8()).jsonObject
        assertEquals("120", corpo["dias"]!!.toString())
    }

    @Test
    fun partidasMembro404EhNuloSemDeslogar() = runTest {
        // 404 aqui também quer dizer "membro não está mais ativo": não pode apagar a conta de quem pede.
        servidor.enqueue(MockResponse().setResponseCode(404).setBody("""{"erro":"conta não encontrada"}"""))
        assertNull(cliente.partidasMembro("CHAVE", "c2"))
    }

    @Test
    fun grupoSoLevaAGaleraQuandoNaoEAPrincipal() = runTest {
        repeat(2) { servidor.enqueue(MockResponse().setBody("""{"membros":[]}""")) }
        cliente.grupo("CHAVE")
        cliente.grupo("CHAVE", "g1")
        fun corpo() = Json.parseToJsonElement(servidor.takeRequest().body.readUtf8()).jsonObject
        assertEquals(setOf("chave"), corpo().keys)
        assertEquals("g1", corpo()["galera"]!!.jsonPrimitive.content)
    }

    @Test
    fun galeraRecusadaTrazOTextoDoServidor() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(409).setBody("""{"erro":"Essa galera já está cheia (10 pessoas)."}"""))
        try {
            cliente.entrarGalera("CHAVE", "ABCD2345")
            fail("deveria lançar Recusado")
        } catch (e: Recusado) {
            assertEquals("Essa galera já está cheia (10 pessoas).", e.message)
        }
    }

    @Test
    fun estadoTrazAsGaleras() = runTest {
        servidor.enqueue(
            MockResponse().setBody(
                """{"nome":"Zeus","status":"ok","ativo":false,"galeras":[{"id":"g1","nome":"Turma","minha":true,"codigo":"ABCD2345"},{"id":"g2","nome":"Dele","minha":false}]}""",
            ),
        )
        assertEquals(
            listOf(br.lojavava.galera.Galera("g1", "Turma", true, "ABCD2345"), br.lojavava.galera.Galera("g2", "Dele", false)),
            cliente.estado("CHAVE")!!.galeras,
        )
    }

    @Test
    fun chatMandaNumerosComoNumeroEEntendeAsRecusas() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"mensagens":[],"apagadas":[],"modera":false}"""))
        cliente.lerChat("K", "g", depois = 7)
        assertEquals("""{"galera":"g","depois":7,"chave":"K","acao":"ler"}""", servidor.takeRequest().body.readUtf8())
        servidor.enqueue(MockResponse().setBody("""{"id":12}"""))
        assertEquals(12L, cliente.enviarNoChat("K", null, "e", mapOf("texto" to "oi")))
        assertEquals("""{"texto":"oi","chave":"K","acao":"enviar","envio":"e"}""", servidor.takeRequest().body.readUtf8())
        servidor.enqueue(MockResponse().setResponseCode(403).setBody("""{"erro":"x"}"""))
        assertTrue(runCatching { cliente.lerChat("K", "g") }.exceptionOrNull() is SemPermissao)
        servidor.enqueue(MockResponse().setResponseCode(409).setBody("""{"erro":"explica"}"""))
        assertEquals("explica", runCatching { cliente.enviarNoChat("K", null, "e", emptyMap()) }.exceptionOrNull()?.message)
    }

    @Test
    fun avisosDoChatTrazemAsNaoLidasDeCadaGalera() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"galeras":[
            {"galera":null,"nome":null,"mensagens":[{"id":7,"conta":"a","voce":false,"tipo":"texto","texto":"oi @Eu","cartao":null,"em":"2026-12-23T12:00:00+00:00","nome":"Ana","cita":true}]},
            {"galera":"g","nome":"Turma","mensagens":[{"id":8,"conta":"b","voce":false,"tipo":"partida","texto":null,"cartao":{},"em":"2026-12-23T12:00:01+00:00","nome":"Bia","cita":false}, {"id":"torta"}]},
            {"galera":"h","nome":"Vazia","mensagens":[]}]}"""))
        val avisos = cliente.avisosDoChat("K")
        assertEquals("""{"chave":"K","acao":"avisos"}""", servidor.takeRequest().body.readUtf8())
        assertEquals(listOf(null to null, "g" to "Turma"), avisos.map { it.galera to it.nome })
        assertEquals(listOf(true, false), avisos.map { a -> a.mensagens.single().cita })
        assertEquals(listOf("oi @Eu", "Mandou uma partida"), avisos.map { textoDoAviso(it.mensagens.single()) })
    }

    @Test
    fun estadoTrazAsNaoLidasDeCadaChat() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"nome":"A","status":"ok","ativo":true,"chats":[{"galera":null,"naoLidas":3,"silenciada":false},{"galera":"g","naoLidas":0,"silenciada":true}]}"""))
        assertEquals(listOf(ResumoChat(null, 3, false), ResumoChat("g", 0, true)), cliente.estado("K")!!.chats)
    }
}
