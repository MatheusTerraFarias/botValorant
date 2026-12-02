package br.lojavava.perfil

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EloTest {
    private fun fixture(nome: String): JsonObject =
        Json.parseToJsonElement(javaClass.classLoader!!.getResource(nome)!!.readText()).jsonObject

    private fun json(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

    @Test
    fun eloNormalUsaUltimaAtualizacaoEMaiorDoAto() {
        // RR da última partida (52), maior = maior tier com vitória no ato (19).
        assertEquals(Elo(tier = 18, rr = 52, maiorTier = 19), parseElo(fixture("mmr_normal.json"), "aaaa-atual"))
    }

    @Test
    fun semTemporadaInformadaUsaADaUltimaAtualizacao() {
        assertEquals(Elo(18, 52, 19), parseElo(fixture("mmr_normal.json"), null))
    }

    @Test
    fun semPartidasNaTemporadaAtualEhNull() {
        assertNull(parseElo(fixture("mmr_normal.json"), "cccc-nova"))
    }

    @Test
    fun semRanqueadaEhNull() {
        assertNull(parseElo(fixture("mmr_sem_ranqueada.json"), "aaaa-atual"))
        assertNull(parseElo(fixture("mmr_sem_ranqueada.json"), null))
        assertNull(parseElo(json("""{"Subject":"x"}"""), null))
    }

    @Test
    fun ultimaAtualizacaoDeOutroAtoUsaODadoDoAto() {
        val j = json(
            """
            {"QueueSkills":{"competitive":{"SeasonalInfoBySeasonID":{
              "aaaa-atual":{"CompetitiveTier":12,"RankedRating":30,"NumberOfGames":3,"WinsByTier":null}}}},
             "LatestCompetitiveUpdate":{"SeasonID":"bbbb-velha","TierAfterUpdate":21,"RankedRatingAfterUpdate":80}}
            """.trimIndent(),
        )
        assertEquals(Elo(12, 30, 12), parseElo(j, "aaaa-atual"))
    }

    @Test
    fun emClassificatoriaSemTierEhNull() {
        val j = json(
            """
            {"QueueSkills":{"competitive":{"SeasonalInfoBySeasonID":{
              "aaaa-atual":{"CompetitiveTier":0,"RankedRating":0,"NumberOfGames":2}}}},
             "LatestCompetitiveUpdate":{"SeasonID":"aaaa-atual","TierAfterUpdate":0,"RankedRatingAfterUpdate":0}}
            """.trimIndent(),
        )
        assertNull(parseElo(j, "aaaa-atual"))
    }

    @Test
    fun nomeDoTierFicaComIniciaisMaiusculas() {
        assertEquals("Ouro 2", nomeTier("OURO 2"))
        assertEquals("Radiante", nomeTier("RADIANTE"))
    }
}
