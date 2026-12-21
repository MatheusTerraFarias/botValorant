package br.lojavava.miras

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Lista de miras salvas → texto JSON (guardado nas preferências). */
fun salvasParaJson(lista: List<MiraSalva>): String =
    JsonArray(lista.map { JsonObject(mapOf("nome" to JsonPrimitive(it.nome), "codigo" to JsonPrimitive(it.codigo))) }).toString()

/** Texto JSON → miras salvas; texto ruim ou entrada sem código lido vira lista vazia / some. */
fun salvasDeJson(texto: String?): List<MiraSalva> = try {
    (Json.parseToJsonElement(texto ?: "[]") as JsonArray).mapNotNull { e ->
        val o = e.jsonObject
        val nome = o["nome"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        val codigo = o["codigo"]?.jsonPrimitive?.contentOrNull?.let(::codigoValido) ?: return@mapNotNull null
        MiraSalva(nome, codigo)
    }
} catch (_: Exception) {
    emptyList()
}

/**
 * As miras que a pessoa salvou ("Personalizadas"), guardadas neste aparelho. Nome vazio vira "Minha mira";
 * o mesmo código não entra duas vezes (a nova substitui o nome da antiga).
 */
class MirasSalvas(private val prefs: SharedPreferences) {
    fun lista(): List<MiraSalva> = salvasDeJson(prefs.getString(CHAVE, null))

    /** Salva [codigo] (já limpo) com [nome]; devolve a lista nova. */
    fun salvar(nome: String, codigo: String): List<MiraSalva> {
        val limpo = nome.trim().ifEmpty { "Minha mira" }.take(40)
        val nova = listOf(MiraSalva(limpo, codigo)) + lista().filter { it.codigo != codigo }
        prefs.edit().putString(CHAVE, salvasParaJson(nova)).apply()
        return nova
    }

    fun remover(codigo: String): List<MiraSalva> {
        val nova = lista().filter { it.codigo != codigo }
        prefs.edit().putString(CHAVE, salvasParaJson(nova)).apply()
        return nova
    }

    private companion object {
        const val CHAVE = "salvas"
    }
}

fun prefsMiras(ctx: Context): SharedPreferences = ctx.getSharedPreferences("miras", Context.MODE_PRIVATE)
