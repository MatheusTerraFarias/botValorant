package br.lojavava.perfil

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class NomesPartidaTest {
    private val json = Json.parseToJsonElement(
        """{"players":[{"subject":"AAA","gameName":""},{"subject":"bbb","gameName":"Eu","tagLine":"BR1"},{"subject":"ccc"}]}"""
    ).jsonObject

    @Test fun listaSoQuemVeioSemNome() = assertEquals(listOf("aaa", "ccc"), semNome(json))

    @Test fun preencheSemSobrescrever() {
        val r = comNomes(json, mapOf("aaa" to ("Fulano" to "123"), "bbb" to ("Outro" to "X"), "ccc" to ("" to "")))
        val ps = r["players"]!!.jsonArray.map { it.jsonObject }
        assertEquals("Fulano", ps[0]["gameName"]!!.jsonPrimitive.content)
        assertEquals("123", ps[0]["tagLine"]!!.jsonPrimitive.content)
        assertEquals("Eu", ps[1]["gameName"]!!.jsonPrimitive.content)
        assertEquals(null, ps[2]["gameName"])
    }
}
