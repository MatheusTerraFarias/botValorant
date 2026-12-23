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
    fun premiosEmOrdemComOsCompradosForaDaOrdem() {
        val m = comPosse(montarMaestria(parseContratosAgente(CATALOGO), mapOf("c-yoru" to ProgressoContrato(1, 0))), setOf("t1")).first { it.agente == "ag-yoru" }
        assertEquals(listOf("s1" to true, "c1" to false, "t1" to true, "k1" to false), m.premios.map { (p, tem) -> p.uuid to tem })
    }

    @Test
    fun ordenaEFiltraOsAgentes() {
        val premio = NivelMaestria(0, null, "Spray", "s", 1)
        fun m(agente: String, maestria: Int?, ato: Int?, liberados: Int) =
            Maestria(agente, liberados, 3, null, List(liberados) { premio }, emptyList(), maestria, ato)
        val lista = listOf(m("jett", 16, 1, 1), m("sova", 9, 4, 3), m("omen", null, null, 2))
        val agentes = mapOf("jett" to AgenteInfo("Jett", null, "Duelista"), "sova" to AgenteInfo("Sova", null, "Iniciador"))
        val partidas = mapOf("omen" to 7, "sova" to 2)
        fun ids(ordem: OrdemMaestria, classe: String? = null) = ordenarMaestria(lista, ordem, classe, agentes, partidas).map { it.agente }
        assertEquals(listOf("jett", "sova", "omen"), ids(OrdemMaestria.Maestria))
        assertEquals(listOf("sova", "jett", "omen"), ids(OrdemMaestria.Ato))
        assertEquals(listOf("omen", "sova", "jett"), ids(OrdemMaestria.Partidas))
        assertEquals(listOf("sova", "omen", "jett"), ids(OrdemMaestria.Premios))
        assertEquals(listOf("sova"), ids(OrdemMaestria.Partidas, "Iniciador"))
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
