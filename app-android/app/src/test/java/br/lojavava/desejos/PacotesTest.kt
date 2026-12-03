package br.lojavava.desejos

import android.content.SharedPreferences
import br.lojavava.loja.SkinDetalhe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun skin(id: String, nome: String, tema: String, arma: String = "Vandal", imagem: String? = null) =
    SkinDetalhe(id, nome, imagem, emptyList(), emptyList(), arma, tema = tema)

/** SharedPreferences em memória, só com o que [Desejos] usa. */
private class PrefsFalsas : SharedPreferences {
    val dados = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = dados

    override fun getString(key: String?, defValue: String?) = dados[key] as String? ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?) =
        (dados[key] as Set<String>?)?.toMutableSet() ?: defValues

    override fun getInt(key: String?, defValue: Int) = dados[key] as Int? ?: defValue

    override fun getLong(key: String?, defValue: Long) = dados[key] as Long? ?: defValue

    override fun getFloat(key: String?, defValue: Float) = dados[key] as Float? ?: defValue

    override fun getBoolean(key: String?, defValue: Boolean) = dados[key] as Boolean? ?: defValue

    override fun contains(key: String?) = key in dados

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    private inner class Editor : SharedPreferences.Editor {
        override fun putString(key: String, value: String?) = apply { dados[key] = value }

        override fun putStringSet(key: String, values: MutableSet<String>?) = apply { dados[key] = values?.toSet() }

        override fun putInt(key: String, value: Int) = apply { dados[key] = value }

        override fun putLong(key: String, value: Long) = apply { dados[key] = value }

        override fun putFloat(key: String, value: Float) = apply { dados[key] = value }

        override fun putBoolean(key: String, value: Boolean) = apply { dados[key] = value }

        override fun remove(key: String) = apply { dados.remove(key) }

        override fun clear() = apply { dados.clear() }

        override fun commit() = true

        override fun apply() {}
    }
}

class PacotesTest {
    private val temas = mapOf("t-reaver" to "Reaver", "t-prime" to " PRIME ", "t-sem" to "Tema Sem Bundle", "t-padrao" to "Padrão")
    private val bundles = mapOf("Reaver" to "http://i/reaver.png", "Prime" to null)

    private val detalhes = listOf(
        skin("v-reaver", "Vandal Reaver", "t-reaver"),
        skin("s-reaver", "Sheriff Reaver", "t-reaver", arma = "Sheriff"),
        skin("p-prime", "Phantom Prime", "t-prime", arma = "Phantom", imagem = "http://i/pp.png"),
        skin("x-sem", "Spectre Avulsa", "t-sem", arma = "Spectre", imagem = "http://i/x.png"),
        skin("y-nada", "Bulldog Misteriosa", "", arma = "Bulldog"),
        skin("c-padrao", "Classic Padrão", "t-padrao", arma = "Classic"),
        skin("f-padrao", "Faca Padrão", "", arma = "Faca"),
    ).associateBy { it.nivel1 }

    @Test
    fun `agrupa pela linha com o nome do tema e imagem do bundle de mesmo nome`() {
        val p = agruparPacotes(detalhes, temas, bundles)
        assertEquals(listOf("PRIME", "Reaver", "Tema Sem Bundle", PACOTE_OUTRAS), p.map { it.nome })
        val reaver = p[1]
        assertEquals("http://i/reaver.png", reaver.imagem)
        assertTrue(reaver.banner)
        assertEquals(listOf("s-reaver", "v-reaver"), reaver.skins.map { it.nivel1 }) // por nome
        // bundle sem imagem: usa a da 1ª skin, inteira
        assertEquals("http://i/pp.png", p[0].imagem)
        assertFalse(p[0].banner)
    }

    @Test
    fun `linha Champions fica fora dos pacotes e da busca`() {
        val d = detalhes + listOf(
            skin("ch-23", "Vandal Champions 2023", "t-ch23"),
            skin("ch-21", "Faca Champions 2021", "t-ch21", arma = "Faca"),
        ).associateBy { it.nivel1 }
        val t = temas + mapOf("t-ch23" to "Champions 2023", "t-ch21" to "  champions 2021 ")
        val p = agruparPacotes(d, t, bundles)
        assertFalse(p.any { it.nome.contains("Champions", ignoreCase = true) })
        assertFalse(p.flatMap { it.skins }.any { it.nivel1.startsWith("ch-") })
        assertTrue(filtrarPacotes(p, "champions").isEmpty())
        assertTrue(ehChampions(" CHAMPIONS 2025"))
        assertFalse(ehChampions("Pós-Champions"))
        assertFalse(ehChampions(null))
    }

    @Test
    fun `tema sem bundle vira grupo proprio com imagem da skin`() {
        val sem = agruparPacotes(detalhes, temas, bundles).first { it.nome == "Tema Sem Bundle" }
        assertEquals(listOf("x-sem"), sem.skins.map { it.nivel1 })
        assertEquals("http://i/x.png", sem.imagem)
        assertFalse(sem.banner)
    }

    @Test
    fun `Outras sintetico tem chave propria mesmo com tema chamado Outras`() {
        val d = detalhes + skin("z-tema", "Zeta", "t-outras", arma = "Faca").let { it.nivel1 to it }
        val p = agruparPacotes(d, temas + ("t-outras" to "Outras"), bundles)
        val chaves = p.map { it.chave }
        assertEquals(chaves.size, chaves.toSet().size)
        assertEquals(2, p.count { it.nome == PACOTE_OUTRAS })
        assertEquals(CHAVE_OUTRAS, p.last().chave)
        assertTrue(p.last().sintetico)
        assertFalse(p.dropLast(1).any { it.sintetico })
    }

    @Test
    fun `so skin sem tema vai para Outras no fim e padrao fica de fora`() {
        val p = agruparPacotes(detalhes, temas, bundles)
        val outras = p.last()
        assertEquals(PACOTE_OUTRAS, outras.nome)
        assertEquals(listOf("y-nada"), outras.skins.map { it.nivel1 })
        assertFalse(p.flatMap { it.skins }.any { it.nivel1 == "c-padrao" || it.nivel1 == "f-padrao" })
    }

    @Test
    fun `sem temas nem bundles tudo vai para Outras`() {
        val p = agruparPacotes(detalhes, emptyMap(), emptyMap())
        assertEquals(listOf(PACOTE_OUTRAS), p.map { it.nome })
        assertEquals(5, p.single().skins.size)
        assertTrue(agruparPacotes(emptyMap(), temas, bundles).isEmpty())
    }

    @Test
    fun `busca acha pacote pelo nome do pacote ou de uma skin`() {
        val p = agruparPacotes(detalhes, temas, bundles)
        assertEquals(listOf("Reaver"), filtrarPacotes(p, "réaver").map { it.nome })
        assertEquals(listOf("Reaver"), filtrarPacotes(p, "sheriff").map { it.nome })
        assertEquals(listOf(PACOTE_OUTRAS), filtrarPacotes(p, "bulldog").map { it.nome })
        assertEquals(listOf("Tema Sem Bundle"), filtrarPacotes(p, "spectre").map { it.nome })
        assertEquals(p, filtrarPacotes(p, "  "))
    }

    @Test
    fun `texto do cartao conta armas e marcadas`() {
        val reaver = agruparPacotes(detalhes, temas, bundles).first { it.nome == "Reaver" }
        assertEquals("2 armas · 0 marcadas", textoPacote(reaver, emptySet()))
        assertEquals("2 armas · 1 marcada", textoPacote(reaver, setOf("v-reaver")))
        val prime = agruparPacotes(detalhes, temas, bundles).first { it.nome == "PRIME" }
        assertEquals("1 arma · 1 marcada", textoPacote(prime, setOf("p-prime")))
    }

    @Test
    fun `desejar o pacote todo marca tudo e tirar desmarca so o pacote`() {
        val d = Desejos(PrefsFalsas())
        d.alternar("outra")
        val reaver = agruparPacotes(detalhes, temas, bundles).first { it.nome == "Reaver" }
        val ids = reaver.skins.map { it.nivel1 }
        assertFalse(todosMarcados(ids, d.lista()))
        d.adicionarTodos(ids.map { it.uppercase() })
        assertEquals(setOf("outra", "v-reaver", "s-reaver"), d.lista())
        assertTrue(todosMarcados(ids, d.lista()))
        d.removerTodos(ids)
        assertEquals(setOf("outra"), d.lista())
        assertFalse(todosMarcados(emptyList(), d.lista()))
    }
    @Test
    fun `skin de passe fica fora dos pacotes e pacote vazio some`() {
        val comNiveis = detalhes + skin("v-passe", "Vandal do Passe", "t-reaver").copy(outrosNiveis = listOf("v-passe-2")).let { it.nivel1 to it }
        // p-prime pelo nível 1; v-passe por um dos outros níveis
        val passe = setOf("p-prime", "v-passe-2")
        val p = agruparPacotes(comNiveis, temas, bundles, passe)
        assertFalse(p.any { it.nome == "PRIME" }) // único item era de passe: pacote some
        val reaver = p.first { it.nome == "Reaver" }
        assertEquals(listOf("s-reaver", "v-reaver"), reaver.skins.map { it.nivel1 })
        assertFalse(p.flatMap { it.skins }.any { it.nivel1 in setOf("p-prime", "v-passe") })
        // a busca também não acha
        assertTrue(filtrarPacotes(p, "phantom").isEmpty())
        // sem conjunto de passe (catálogo falhou): igual a hoje
        assertEquals(agruparPacotes(detalhes, temas, bundles), agruparPacotes(detalhes, temas, bundles, emptySet()))
    }

    @Test
    fun `ehDePasse olha nivel 1 e outros niveis sem diferenciar maiusculas`() {
        val s = skin("A-1", "X", "").copy(outrosNiveis = listOf("a-2"))
        assertTrue(ehDePasse(s, setOf("a-1")))
        assertTrue(ehDePasse(s, setOf("a-2")))
        assertFalse(ehDePasse(s, setOf("b")))
        assertFalse(ehDePasse(s, emptySet()))
    }
}
