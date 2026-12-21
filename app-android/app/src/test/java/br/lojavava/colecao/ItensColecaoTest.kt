package br.lojavava.colecao

import br.lojavava.loja.Item
import org.junit.Assert.assertEquals
import org.junit.Test

class ItensColecaoTest {
    private val cat = mapOf(
        "a1" to Item("Chaveiro Zeta", null),
        "b2" to Item("Árvore da vida", null),
        "c3" to Item("", null),
    )

    @Test
    fun cruza_ids_com_o_catalogo_por_nome_e_ignora_sem_nome_ou_desconhecido() {
        val r = itensDoTipo(setOf("A1", "b2", "c3", "zz"), cat)
        assertEquals(listOf("b2", "a1"), r.map { it.first })
    }

    @Test
    fun filtra_pelo_nome_sem_acento() {
        assertEquals(listOf("b2"), itensDoTipo(setOf("a1", "b2"), cat, "arvore").map { it.first })
        assertEquals(emptyList<String>(), itensDoTipo(setOf("a1", "b2"), cat, "xyz").map { it.first })
    }

    @Test
    fun ids_dos_tipos_sao_os_da_riot() {
        assertEquals("dd3bf334-87f3-40bd-b043-682a57a8dc3a", TipoItem.Chaveiro.id)
        assertEquals("3f296c07-64c3-494c-923b-fe692a4fa1bd", TipoItem.Card.id)
        assertEquals("de7caa6b-adf7-4588-bbd1-143831e786c6", TipoItem.Titulo.id)
    }
}
