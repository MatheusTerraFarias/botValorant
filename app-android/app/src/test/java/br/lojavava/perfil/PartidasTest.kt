package br.lojavava.perfil

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PartidasTest {
    private fun fixture(nome: String): JsonObject =
        Json.parseToJsonElement(javaClass.classLoader!!.getResource(nome)!!.readText()).jsonObject

    private fun json(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

    private val mapas = mapOf("/game/maps/ascent/ascent" to "Ascent")
    private val agentes = mapOf(
        "add6443a-41bd-e414-f6ad-e58d267f4e95" to "Jett",
        "a3bfb853-43b2-7238-a4f1-ad90e9e46bcc" to "Reyna",
    )

    @Test
    fun historicoDaOsIdsNaOrdem() {
        assertEquals(listOf("m-1", "m-2", "m-3"), parseHistorico(fixture("match_history.json")))
        assertEquals(emptyList<String>(), parseHistorico(json("""{"History":null}""")))
    }

    @Test
    fun vitoria() {
        assertEquals(
            Partida("Ascent", "Jett", "Competitivo", true, 20, 15, 5, "13–9"),
            parsePartida(fixture("match_details.json"), "eu-puuid", mapas, agentes),
        )
    }

    @Test
    fun derrotaMostraOPlacarDoLadoDoJogador() {
        assertEquals(
            Partida("Ascent", "Reyna", "Competitivo", false, 12, 18, 7, "9–13"),
            parsePartida(fixture("match_details.json"), "outro-puuid", mapas, agentes),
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
        assertEquals(
            Partida("Jam", "Agente", "Personalizado", null, 1, 2, 3, ""),
            parsePartida(j, "eu", emptyMap(), emptyMap()),
        )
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
}
