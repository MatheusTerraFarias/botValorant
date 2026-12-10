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
}
