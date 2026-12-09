package br.lojavava.perfil

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartidasTest {
    private fun fixture(nome: String): JsonObject =
        Json.parseToJsonElement(javaClass.classLoader!!.getResource(nome)!!.readText()).jsonObject

    private fun json(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

    private val mapas = mapOf(
        "/game/maps/ascent/ascent" to MapaInfo("Ascent", "http://i/splash.png", "http://i/faixa.png"),
    )
    private val agentes = mapOf(
        "add6443a-41bd-e414-f6ad-e58d267f4e95" to AgenteInfo("Jett", "http://i/jett.png"),
        "a3bfb853-43b2-7238-a4f1-ad90e9e46bcc" to AgenteInfo("Reyna", "http://i/reyna.png"),
    )

    /** Só os campos da linha do Perfil (os do placar têm testes próprios). */
    private fun Partida.resumo() = listOf(mapa, agente, modo, venceu, k, d, a, placar)

    @Test
    fun historicoDaOsIdsNaOrdem() {
        assertEquals(listOf("m-1", "m-2", "m-3"), parseHistorico(fixture("match_history.json")))
        assertEquals(emptyList<String>(), parseHistorico(json("""{"History":null}""")))
    }

    @Test
    fun vitoria() {
        assertEquals(
            listOf("Ascent", "Jett", "Competitivo", true, 20, 15, 5, "13–9"),
            parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes).resumo(),
        )
    }

    @Test
    fun derrotaMostraOPlacarDoLadoDoJogador() {
        assertEquals(
            listOf("Ascent", "Reyna", "Competitivo", false, 12, 18, 7, "9–13"),
            parsePartida(fixture("match_details.json"), "outro-puuid", mapas, agentes).resumo(),
        )
    }

    @Test
    fun jogadorAusenteFicaSemResultado() {
        val p = parsePartida(fixture("match_details.json"), "ninguem", mapas, agentes)
        assertNull(p.venceu)
        assertEquals(0, p.k)
        assertEquals("—", p.agente)
        assertEquals("Ascent", p.mapa)
    }

    @Test
    fun semCatalogoUsaONomeDoCaminhoEModoPersonalizado() {
        val j = json(
            """
            {"matchInfo":{"mapId":"/Game/Maps/Jam/Jam","queueID":""},
             "players":[{"subject":"eu","teamId":"Red","characterId":"x","stats":{"kills":1,"deaths":2,"assists":3}}],
             "teams":null}
            """.trimIndent(),
        )
        val p = parsePartida(j, "eu", emptyMap(), emptyMap())
        assertEquals(listOf("Jam", "Agente", "Personalizado", null, 1, 2, 3, ""), p.resumo())
        assertNull(p.mapaSplash)
        assertNull(p.mapaFaixa)
        assertEquals("", p.id)
        // Chaves cruas (minúsculas) para juntar com as partidas do servidor nas estatísticas.
        assertEquals("/game/maps/jam/jam", p.mapaId)
        assertEquals("x", p.agenteId)
    }

    @Test
    fun nomesDosModos() {
        assertEquals("Sem classificação", nomeModo("unrated"))
        assertEquals("Frenético", nomeModo("swiftplay"))
        assertEquals("Disputa da Spike", nomeModo("spikerush"))
        assertEquals("Mata-mata", nomeModo("deathmatch"))
        assertEquals("Escalada", nomeModo("ggteam"))
        assertEquals("Mata-mata em equipe", nomeModo("hurm"))
        assertEquals("Personalizado", nomeModo(""))
        assertEquals("premier", nomeModo("premier"))
    }

    @Test
    fun semRodadasNaoMostraPlacar() {
        val j = json(
            """
            {"matchInfo":{"mapId":"/Game/Maps/Ascent/Ascent","queueID":"deathmatch"},
             "players":[{"subject":"eu","teamId":"eu","characterId":"add6443a-41bd-e414-f6ad-e58d267f4e95","stats":{"kills":30,"deaths":10,"assists":2}}],
             "teams":[{"teamId":"eu","won":true,"roundsWon":0},{"teamId":"outro","won":false,"roundsWon":0}]}
            """.trimIndent(),
        )
        assertEquals("", parsePartida(j, "eu", mapas, agentes).placar)

        val escalada = json(
            """
            {"matchInfo":{"mapId":"/Game/Maps/Ascent/Ascent","queueID":"ggteam"},
             "players":[{"subject":"eu","teamId":"Red","characterId":"x","stats":{"kills":5,"deaths":5,"assists":0}}],
             "teams":[{"teamId":"Red","won":true},{"teamId":"Blue","won":false}]}
            """.trimIndent(),
        )
        assertEquals("", parsePartida(escalada, "eu", mapas, agentes).placar)
    }

    @Test
    fun placarComMapaHorarioERounds() {
        val p = parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes)
        assertEquals("m-1", p.id)
        assertEquals("http://i/splash.png", p.mapaSplash)
        assertEquals("http://i/faixa.png", p.mapaFaixa)
        assertEquals("Blue", p.meuTime)
        assertEquals(22, p.rounds)
        assertEquals(1764000000000L, p.inicio)
        assertEquals(4, p.jogadores.size)
    }

    @Test
    fun acsEhScorePorRound() {
        val p = parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes)
        val eu = p.jogadores.single { it.voce }
        assertEquals(JogadorPartida("Eu", "Jett", "http://i/jett.png", 20, 15, 5, 272, "Blue", true, hs = 23, gameName = "Eu", tag = "BR1", puuid = "eu-puuid"), eu)
        // sem rounds (nem times nem roundResults): divide por 1
        val j = json(
            """
            {"matchInfo":{"mapId":"x","queueID":"deathmatch"},
             "players":[{"subject":"eu","gameName":"Eu","teamId":"eu","characterId":"x","stats":{"score":1500,"kills":1,"deaths":0,"assists":0}}]}
            """.trimIndent(),
        )
        assertEquals(0, parsePartida(j, "eu", mapas, agentes).rounds)
        assertEquals(1500, parsePartida(j, "eu", mapas, agentes).jogadores.single().acs)
    }

    @Test
    fun roundsPeloRoundResultsQuandoTimesNaoTem() {
        val j = json(
            """
            {"matchInfo":{"mapId":"x","queueID":"unrated"},
             "players":[{"subject":"eu","teamId":"Red","characterId":"x","stats":{"score":1000}}],
             "teams":[{"teamId":"Red","won":true,"roundsWon":2}],
             "roundResults":[{},{},{},{}]}
            """.trimIndent(),
        )
        val p = parsePartida(j, "eu", mapas, agentes)
        assertEquals(4, p.rounds)
        assertEquals(250, p.jogadores.single().acs)
    }

    @Test
    fun seuTimePrimeiroOrdenadoPorAcs() {
        val p = parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes)
        val g = gruposPartida(p)
        assertEquals(listOf("Seu time", "Time inimigo"), g.map { it.titulo })
        assertEquals(listOf("Aliado", "Eu"), g[0].jogadores.map { it.nick })
        assertEquals(listOf("Rival", "Reyna"), g[1].jogadores.map { it.nick })

        // do outro lado: o time vermelho vem primeiro
        val doOutro = gruposPartida(parsePartida(fixture("match_details.json"), "outro-puuid", mapas, agentes))
        assertEquals(listOf("Rival", "Reyna"), doOutro[0].jogadores.map { it.nick })
        assertTrue(doOutro[0].jogadores.single { it.nick == "Reyna" }.voce)
    }

    @Test
    fun nickAusenteViraNomeDoAgente() {
        val p = parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes)
        val semNick = p.jogadores.single { it.time == "Red" && it.agente == "Reyna" }
        assertEquals("Reyna", semNick.nick)
        val desconhecido = p.jogadores.single { it.nick == "Rival" }
        assertEquals("Agente", desconhecido.agente)
        assertNull(desconhecido.agenteIcone)
    }

    @Test
    fun mataMataEhUmGrupoSo() {
        // Mata-mata: cada jogador no seu próprio "time".
        val dm = json(
            """
            {"matchInfo":{"mapId":"x","queueID":"deathmatch"},
             "players":[
               {"subject":"a","gameName":"A","teamId":"a","characterId":"x","stats":{"score":100}},
               {"subject":"b","gameName":"B","teamId":"b","characterId":"x","stats":{"score":300}},
               {"subject":"c","gameName":"C","teamId":"c","characterId":"x","stats":{"score":200}}],
             "teams":[{"teamId":"a","won":false,"roundsWon":0},{"teamId":"b","won":true,"roundsWon":0},{"teamId":"c","won":false,"roundsWon":0}]}
            """.trimIndent(),
        )
        val g = gruposPartida(parsePartida(dm, "a", mapas, agentes))
        assertEquals(listOf("Jogadores"), g.map { it.titulo })
        assertEquals(listOf("B", "C", "A"), g.single().jogadores.map { it.nick })

        // sem times / todos no mesmo time
        val mesmoTime = json(
            """
            {"matchInfo":{"mapId":"x","queueID":"deathmatch"},
             "players":[
               {"subject":"a","gameName":"A","teamId":"Red","characterId":"x","stats":{"score":100}},
               {"subject":"b","gameName":"B","teamId":"Red","characterId":"x","stats":{"score":300}}],
             "teams":null}
            """.trimIndent(),
        )
        assertEquals(listOf("Jogadores"), gruposPartida(parsePartida(mesmoTime, "a", mapas, agentes)).map { it.titulo })
    }

    @Test
    fun horarioEmBrasilia() {
        // 1764000000000 = 2025-11-24T16:00:00Z → 13:00 em Brasília
        assertEquals("24/11 13:00", horarioPartida(1764000000000L))
    }
    @Test
    fun hsSomaOsTirosDoSeuSubjectEmTodasAsRodadas() {
        // EU: cabeça 2+1+0, corpo 3+2+4, perna 0+1+0 → 3/13 = 23%
        val p = parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes)
        assertEquals(23, p.hs)
        assertEquals(3, p.tirosCabeca)
        assertEquals(13, p.tirosTotal)
        // do ponto de vista de outro jogador: os tiros dele, não os seus
        val aliado = parsePartida(fixture("match_details.json"), "aliado-puuid", mapas, agentes)
        assertEquals(0, aliado.hs)
        assertEquals(5, aliado.tirosTotal)
    }

    @Test
    fun hsSemTirosEhNull() {
        // outro-puuid: damage vazio/null; rival-puuid: sem damage
        assertNull(parsePartida(fixture("match_details.json"), "outro-puuid", mapas, agentes).hs)
        assertNull(parsePartida(fixture("match_details.json"), "rival-puuid", mapas, agentes).hs)
        assertNull(parsePartida(fixture("match_details.json"), "ninguem", mapas, agentes).hs)
        // sem roundResults
        val j = json(
            """
            {"matchInfo":{"mapId":"x","queueID":"unrated"},
             "players":[{"subject":"eu","teamId":"Red","characterId":"x","stats":{"kills":1}}]}
            """.trimIndent(),
        )
        val p = parsePartida(j, "eu", mapas, agentes)
        assertNull(p.hs)
        assertEquals(0, p.tirosTotal)
    }

    @Test
    fun hsDeCadaJogadorNoPlacar() {
        val p = parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes)
        val porNick = p.jogadores.associate { it.nick to it.hs }
        assertEquals(mapOf("Eu" to 23, "Aliado" to 0, "Reyna" to null, "Rival" to null), porNick)
    }

    @Test
    fun hsArredonda() {
        val j = json(
            """
            {"matchInfo":{"mapId":"x","queueID":"unrated"},
             "players":[{"subject":"eu","teamId":"Red","characterId":"x","stats":{}}],
             "roundResults":[{"playerStats":[{"subject":"EU","damage":[{"headshots":1,"bodyshots":1,"legshots":0},{"headshots":0,"bodyshots":1,"legshots":0}]}]}]}
            """.trimIndent(),
        )
        assertEquals(33, parsePartida(j, "eu", mapas, agentes).hs) // 1/3 = 33,3%
        assertEquals(67, hsPercentual(2, 3))
        assertNull(hsPercentual(0, 0))
    }

    @Test
    fun hsMedioPonderadoPelosTiros() {
        val a = Partida("m", "a", "x", true, 0, 0, 0, "", tirosCabeca = 3, tirosTotal = 13)
        val b = Partida("m", "a", "x", true, 0, 0, 0, "", tirosCabeca = 30, tirosTotal = 100)
        val semDado = Partida("m", "a", "x", true, 0, 0, 0, "")
        assertEquals(29, hsMedio(listOf(a, b, semDado, null))) // 33/113 = 29,2%
        assertNull(hsMedio(listOf(semDado, null)))
        assertNull(hsMedio(emptyList()))
    }

    @Test
    fun rrPorMatchIdEmMinusculas() {
        val rr = parseRr(fixture("competitive_updates.json"))
        assertEquals(mapOf("m-1" to 18, "m-3" to -15, "m-zero" to 0), rr)
        assertEquals(emptyMap<String, Int>(), parseRr(json("""{"Matches":null}""")))
    }

    @Test
    fun rrSoEntraNasCompetitivas() {
        val rr = mapOf("m-1" to 18)
        val comp = parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes)
        assertEquals("competitive", comp.fila)
        assertEquals(18, comRr(comp, "M-1", rr).rr)
        assertNull(comRr(comp, "m-2", rr).rr)
        val outra = comp.copy(fila = "unrated")
        assertNull(comRr(outra, "m-1", rr).rr)
    }

    @Test
    fun textoDoRr() {
        assertEquals("+18 RR", textoRr(18))
        assertEquals("−15 RR", textoRr(-15))
        assertEquals("0 RR", textoRr(0))
    }

    @Test
    fun roundsComVencedorFimEAbates() {
        val j = json(
            """
            {"matchInfo":{"mapId":"x","queueID":"competitive"},
             "players":[
               {"subject":"EU","gameName":"Eu","teamId":"Blue","characterId":"add6443a-41bd-e414-f6ad-e58d267f4e95","stats":{}},
               {"subject":"rv","teamId":"Red","characterId":"a3bfb853-43b2-7238-a4f1-ad90e9e46bcc","stats":{}}],
             "roundResults":[
               {"roundNum":0,"winningTeam":"Blue","roundResultCode":"Elimination","bombPlanter":null},
               {"roundNum":1,"winningTeam":"Red","roundResultCode":"Bomb detonated","bombPlanter":"rv"},
               {"roundNum":2,"winningTeam":"Blue","roundResultCode":"Defuse","bombPlanter":"rv","bombDefuser":"eu"},
               {"roundNum":3,"winningTeam":"Red","roundResultCode":""}],
             "kills":[
               {"round":1,"killer":"rv","victim":"eu","timeSinceRoundStartMillis":9000},
               {"round":0,"killer":"EU","victim":"rv","timeSinceRoundStartMillis":5000},
               {"round":0,"killer":"zz","victim":"rv","timeSinceRoundStartMillis":1000}]}
            """.trimIndent(),
        )
        val r = parsePartida(j, "eu", mapas, agentes).detalhesRounds
        assertEquals(listOf(1, 2, 3, 4), r.map { it.numero })
        assertEquals(listOf("Blue", "Red", "Blue", "Red"), r.map { it.vencedor })
        assertEquals(listOf("Eliminação", "Spike explodiu", "Spike desarmada", "Tempo esgotado"), r.map { it.fim })
        assertEquals(listOf(false, true, true, false), r.map { it.plantou })
        assertEquals(listOf(false, false, true, false), r.map { it.desarmou })
        // ordem por tempo; matador desconhecido fica null
        assertEquals(listOf(null, "Eu"), r[0].abates.map { it.matador?.nick })
        assertEquals("Reyna", r[0].abates[0].vitima?.nick)
        assertEquals("Reyna", r[1].abates.single().matador?.nick)
        assertTrue(r[1].abates.single().vitima!!.voce)
        assertEquals(emptyList<AbateInfo>(), r[2].abates)
    }

    @Test
    fun roundsComAbatesSoNoPlayerStats() {
        val j = json(
            """
            {"matchInfo":{"mapId":"x","queueID":"unrated"},
             "players":[{"subject":"a","gameName":"A","teamId":"Red","characterId":"x","stats":{}},
                        {"subject":"b","gameName":"B","teamId":"Blue","characterId":"x","stats":{}}],
             "roundResults":[{"roundNum":0,"winningTeam":"Red","roundResultCode":"Surrendered",
               "playerStats":[{"subject":"a","kills":[{"killer":"a","victim":"b"}]},{"subject":"b","kills":null}]}]}
            """.trimIndent(),
        )
        val r = parsePartida(j, "a", mapas, agentes).detalhesRounds.single()
        assertEquals("Rendição", r.fim)
        assertEquals(listOf("A" to "B"), r.abates.map { it.matador!!.nick to it.vitima!!.nick })
    }

    @Test
    fun semRoundResultsNaoTemDetalhes() {
        assertEquals(emptyList<RoundInfo>(), parsePartida(json("""{"matchInfo":{"mapId":"x"},"players":[]}"""), "a", mapas, agentes).detalhesRounds)
        assertEquals("Tempo esgotado", fimDoRound(null))
        assertEquals("Tempo esgotado", fimDoRound("Qualquer"))
    }

    @Test
    fun danoDuracaoTemporadaArmasEAliadosDoDetalhe() {
        val detalhe = json(
            """{"matchInfo":{"mapId":"x","gameLengthMillis":1800000,"seasonId":"ATO-2"},
            "players":[{"subject":"EU","teamId":"Blue"},{"subject":"ALI","teamId":"Blue"},{"subject":"INI","teamId":"Red"}],
            "roundResults":[
              {"roundNum":0,"winningTeam":"Blue","playerStats":[
                {"subject":"EU","damage":[{"damage":150},{"damage":50}],"economy":{"weapon":"VANDAL"}},
                {"subject":"INI","damage":[{"damage":999}],"economy":{"weapon":"OP"}}]},
              {"roundNum":1,"winningTeam":"Red","playerStats":[
                {"subject":"EU","damage":[{"damage":100}],"economy":{"weapon":"VANDAL"}}]},
              {"roundNum":2,"winningTeam":"Blue","playerStats":[
                {"subject":"EU","economy":{"weapon":""}}]}],
            "kills":[
              {"round":0,"killer":"EU","victim":"INI","finishingDamage":{"damageType":"Weapon","damageItem":"VANDAL"}},
              {"round":1,"killer":"EU","victim":"INI","finishingDamage":{"damageType":"Weapon","damageItem":"FACA"}},
              {"round":1,"killer":"EU","victim":"INI","finishingDamage":{"damageType":"Ability","damageItem":"Ultimate"}},
              {"round":1,"killer":"INI","victim":"EU","finishingDamage":{"damageType":"Weapon","damageItem":"OP"}}]}""",
        )
        val p = parsePartida(detalhe, "eu", mapas, agentes)
        assertEquals(300, p.dano)
        assertEquals(1_800_000L, p.duracaoMs)
        assertEquals("ato-2", p.temporada)
        assertEquals(
            ExtraPartida(
                armas = mapOf("vandal" to UsoArma(1, 2, 1), "faca" to UsoArma(1, 0, 0)),
                aliados = listOf("ali"),
                adversarios = listOf("ini"),
            ),
            p.extra,
        )
    }

    @Test
    fun semDadosOsCamposNovosFicamNulos() {
        val p = parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes)
        assertEquals(340, p.dano)
        assertEquals(2_400_000L, p.duracaoMs)
        assertNull(p.temporada)
        assertEquals(listOf("aliado-puuid"), p.extra!!.aliados)
        val semRounds = parsePartida(json("""{"matchInfo":{"mapId":"x"},"players":[{"subject":"a","teamId":"Blue"}]}"""), "a", mapas, agentes)
        assertNull(semRounds.dano)
        assertNull(semRounds.duracaoMs)
        val ausente = parsePartida(fixture("match_details.json"), "ninguem", mapas, agentes)
        assertNull(ausente.dano)
        assertNull(ausente.extra)
    }
}

class NomeJogadorTest {
    private fun jog(gameName: String = "", tag: String = "", voce: Boolean = false, puuid: String = "") =
        br.lojavava.perfil.JogadorPartida("x", "Jett", null, 0, 0, 0, 0, "Blue", voce, null, gameName, tag, puuid)

    private val bot = mapOf("abc" to "Zeus")

    @org.junit.Test
    fun nomeJogadorCobreAsQuatroRegras() {
        org.junit.Assert.assertEquals(br.lojavava.perfil.NomeJogador("Ana", "#BR1"), nomeJogador(jog("Ana", "BR1", puuid = "abc"), "Eu", bot))
        org.junit.Assert.assertEquals(br.lojavava.perfil.NomeJogador("Eu"), nomeJogador(jog(voce = true), "Eu", bot))
        org.junit.Assert.assertEquals(br.lojavava.perfil.NomeJogador("Zeus"), nomeJogador(jog(puuid = "ABC"), "Eu", bot))
        org.junit.Assert.assertEquals(br.lojavava.perfil.NomeJogador("Jett"), nomeJogador(jog(puuid = "zzz"), "Eu", bot))
    }
}
