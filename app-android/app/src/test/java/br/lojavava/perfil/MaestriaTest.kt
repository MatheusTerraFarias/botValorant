package br.lojavava.perfil

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun json(t: String): JsonObject = Json.parseToJsonElement(t).jsonObject

private fun nivel(xp: Int, tipo: String, uuid: String, custo: Int = 1000, qtd: Int = 1) =
    """{"xp":$xp,"doughCost":$custo,"isPurchasableWithDough":true,"reward":{"type":"$tipo","uuid":"$uuid","amount":$qtd}}"""

/** Dois contratos de agente (Yoru com 4 níveis em 2 capítulos, Jett com 2) e um de temporada. */
private val CATALOGO = Json.parseToJsonElement(
    """[
      {"uuid":"C-YORU","content":{"relationType":"Agent","relationUuid":"AG-YORU","chapters":[
        {"levels":[${nivel(100, "Spray", "s1")},${nivel(200, "PlayerCard", "c1")}],"freeRewards":null},
        {"levels":[${nivel(300, "Title", "t1")},${nivel(400, "EquippableSkinLevel", "k1", custo = 8000)}]}
      ]}},
      {"uuid":"c-jett","content":{"relationType":"Agent","relationUuid":"ag-jett","chapters":[
        {"levels":[${nivel(100, "Currency", MOEDA_KC, custo = 0, qtd = 2000)},${nivel(200, "EquippableCharmLevel", "b1")}]}
      ]}},
      {"uuid":"c-passe","content":{"relationType":"Season","relationUuid":"x","chapters":[{"levels":[${nivel(1, "Spray", "z")}]}]}},
      {"uuid":"c-vazio","content":null}
    ]""",
).jsonArray.map { it.jsonObject }

class MaestriaTest {
    @Test
    fun catalogoSoContratosDeAgenteComNiveisDeTodosOsCapitulos() {
        val c = parseContratosAgente(CATALOGO)
        assertEquals(setOf("c-yoru", "c-jett"), c.keys)
        val yoru = c.getValue("c-yoru")
        assertEquals("ag-yoru", yoru.agente)
        assertEquals(listOf(100, 200, 300, 400), yoru.niveis.map { it.xp })
        assertEquals(NivelMaestria(400, 8000, "EquippableSkinLevel", "k1", 1, 4), yoru.niveis[3])
        assertEquals(2000, c.getValue("c-jett").niveis[0].quantidade)
    }

    @Test
    fun progressoDaRiot() {
        val p = parseProgressoContratos(
            json("""{"Contracts":[{"ContractDefinitionID":"C-YORU","ProgressionLevelReached":2,"ProgressionTowardsNextLevel":120}]}"""),
        )
        assertEquals(mapOf("c-yoru" to ProgressoContrato(2, 120)), p)
    }

    @Test
    fun nivelXpQueFaltaERecompensasQueFaltam() {
        val m = montarMaestria(parseContratosAgente(CATALOGO), mapOf("c-yoru" to ProgressoContrato(2, 120)))
        val yoru = m.first { it.agente == "ag-yoru" }
        assertEquals(2, yoru.nivel)
        assertEquals(4, yoru.total)
        assertEquals(180, yoru.xpFalta) // nível 3 pede 300 XP; já tem 120
        assertEquals(listOf("s1", "c1"), yoru.liberados.map { it.uuid })
        assertEquals(listOf("t1", "k1"), yoru.faltando.map { it.uuid })
        assertEquals(9000, yoru.kcFalta)
        // Mais alto primeiro; agente sem progresso aparece no nível 0.
        assertEquals(listOf("ag-yoru", "ag-jett"), m.map { it.agente })
        assertEquals(0, m[1].nivel)
        assertEquals(100, m[1].xpFalta)
    }

    @Test
    fun agenteCompletoNaoTemXpNemFaltando() {
        val m = montarMaestria(parseContratosAgente(CATALOGO), mapOf("c-jett" to ProgressoContrato(5, 0)))
        val jett = m.first { it.agente == "ag-jett" }
        assertEquals(2, jett.nivel)
        assertTrue(jett.completa)
        assertNull(jett.xpFalta)
        assertTrue(jett.faltando.isEmpty())
        assertEquals(0, jett.kcFalta)
    }

    @Test
    fun contratoDaRiotSemCatalogoFicaDeFora() {
        val m = montarMaestria(parseContratosAgente(CATALOGO), mapOf("c-sumiu" to ProgressoContrato(3, 0)))
        assertEquals(setOf("ag-yoru", "ag-jett"), m.map { it.agente }.toSet())
        assertTrue(m.all { it.nivel == 0 })
    }

    @Test
    fun nomesDosTipos() {
        assertEquals("Card", tipoRecompensa("PlayerCard", "x"))
        assertEquals("Título", tipoRecompensa("Title", "x"))
        assertEquals("Chaveiro", tipoRecompensa("EquippableCharmLevel", "x"))
        assertEquals("Skin", tipoRecompensa("EquippableSkinLevel", "x"))
        assertEquals("Créditos do Reino", tipoRecompensa("Currency", MOEDA_KC))
        assertEquals("Radianita", tipoRecompensa("Currency", MOEDA_RADIANITA))
        assertEquals("Spray", tipoRecompensa("Spray", "x"))
    }
}
