package br.lojavava.perfil

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class BloomlineTest {
    @Test fun leNivelTotalEDoAto() {
        val json = Json.parseToJsonElement(
            """{"Bonsais":[{"BonsaiID":"ADD6443A-41BD-E414-F6AD-E58D267F4E95","Flourish":{"LongLevel":16,"ShortLevel":2}},{"BonsaiID":"x","Flourish":{}}]}"""
        ).jsonObject
        assertEquals(mapOf("add6443a-41bd-e414-f6ad-e58d267f4e95" to NivelBloomline(16, 2)), parseBloomline(json))
    }

    @Test fun ordenaPelaMaestria() {
        val a = Maestria("a", 5, 10, 100, emptyList(), emptyList())
        val b = Maestria("b", 1, 10, 100, emptyList(), emptyList())
        val r = comBloomline(listOf(a, b), mapOf("b" to NivelBloomline(16, null)))
        assertEquals(listOf("b", "a"), r.map { it.agente })
        assertEquals(16, r[0].maestria)
    }

    @Test fun premioQueVoceTemContaComoLiberado() {
        val n1 = NivelMaestria(100, 1000, "Spray", "s1", 1, 1)
        val n2 = NivelMaestria(100, 1000, "PlayerCard", "c2", 1, 2)
        val n3 = NivelMaestria(100, null, "Currency", "k", 5, 3)
        val m = Maestria("a", 0, 3, 100, emptyList(), listOf(n1, n2, n3))
        val r = comPosse(listOf(m), setOf("c2"))[0]
        assertEquals(listOf(n2), r.liberados)
        assertEquals(listOf(n1, n3), r.faltando)
    }
}
