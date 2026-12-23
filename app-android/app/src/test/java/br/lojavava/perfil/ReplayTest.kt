package br.lojavava.perfil

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Mesmo arquivo e mesmos valores do teste do site (painel/lib/perfil/replay.test.ts). */
class ReplayTest {
    private val json = Json.parseToJsonElement(javaClass.getResource("/replay.json")!!.readText()) as JsonObject
    private val mini = MiniMapa("mini", 0.0001, -0.0001, 0.5, 0.5)
    private val vandal = "9c82e19d-4575-0200-1a81-3eacf00cf872"

    private fun perto(x: Double, y: Double, p: Ponto?) {
        assertEquals(x, p!!.x.toDouble(), 0.0001)
        assertEquals(y, p.y.toDouble(), 0.0001)
    }

    @Test
    fun momentosEmOrdemComPosicoesDoMapa() {
        val (r1, r2) = parseReplay(json, mini)
        assertEquals(listOf(10000, 20000, 30000, 50000), r1.map { it.ms })
        assertEquals(listOf(TipoMomento.Abate, TipoMomento.Plantou, TipoMomento.Abate, TipoMomento.Desarmou), r1.map { it.tipo })
        assertEquals(listOf(null, "rival", "eu", "eu"), r1.map { it.quem })
        assertEquals(listOf("eu", null, "rival", null), r1.map { it.vitima })
        assertEquals(listOf(null, null, vandal, null), r1.map { it.arma })
        assertEquals(listOf("Habilidade", "B", "", ""), r1.map { it.com })
        perto(0.6, 0.5, r1[0].onde)
        perto(0.7, 0.4, r1[1].onde)
        perto(0.5, 0.5, r1[1].vivos["eu"])
        assertEquals(emptyList<Momento>(), r2)
    }

    @Test
    fun partidaLevaOReplaySoComMapaComEscalaEVoceNela() {
        val info = MapaInfo("Ascent", null, null)
        fun partida(puuid: String, i: MapaInfo) = parsePartida(json, puuid, mapOf("/game/maps/ascent/ascent" to i), emptyMap())
        val p = partida("eu", info.copy(mini = mini))
        assertEquals("mini", p.replay!!.imagem)
        assertEquals(listOf(4, 0), p.replay!!.rounds.map { it.size })
        assertEquals(listOf(true, false), p.detalhesRounds.map { it.atacando })
        assertNull(partida("eu", info).replay)
        assertNull(partida("ninguem", info.copy(mini = mini)).replay)
    }

    @Test
    fun cenaMarcaQuemMorreuAteReaparecerVivo() {
        val r1 = parseReplay(json, mini)[0]
        assertEquals(setOf("eu"), cena(r1, 0).mortos.keys)
        assertNull(cena(r1, 0).spike)
        assertEquals(setOf("eu"), cena(r1, 1).vivos.keys)
        assertEquals(emptySet<String>(), cena(r1, 1).mortos.keys)
        perto(0.7, 0.4, cena(r1, 1).spike)
        // Desarme sem posições: ficam as do momento anterior.
        assertEquals(setOf("eu"), cena(r1, 3).vivos.keys)
        assertEquals(setOf("rival"), cena(r1, 3).mortos.keys)
    }

    @Test
    fun relogioDoRound() = assertEquals(listOf("0:00", "0:09", "1:30"), listOf(0, 9900, 90419).map(::relogio))
}
