package br.lojavava.desejos

import android.content.SharedPreferences
import br.lojavava.loja.Loja
import br.lojavava.loja.SkinDetalhe
import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * Lista de desejos: uuids (minúsculos) do nível 1 das skins marcadas com ⭐.
 * Fica em prefs comuns (não é dado sensível).
 */
class Desejos(private val prefs: SharedPreferences) {
    fun lista(): Set<String> = prefs.getStringSet(CHAVE, null)?.toSet() ?: emptySet()

    fun contem(nivel1: String): Boolean = nivel1.lowercase() in lista()

    /** Marca ou desmarca a skin. */
    fun alternar(nivel1: String) {
        val id = nivel1.lowercase()
        val atual = lista()
        val nova = if (id in atual) atual - id else atual + id
        prefs.edit().putStringSet(CHAVE, nova).apply()
    }

    /** Marca todas (o "Desejar o pacote todo"). */
    fun adicionarTodos(ids: Collection<String>) {
        prefs.edit().putStringSet(CHAVE, lista() + ids.map { it.lowercase() }).apply()
    }

    /** Desmarca todas (o "Tirar o pacote dos desejos"); as outras marcadas ficam. */
    fun removerTodos(ids: Collection<String>) {
        prefs.edit().putStringSet(CHAVE, lista() - ids.map { it.lowercase() }.toSet()).apply()
    }

    /** Se já pedimos a permissão de notificação (só pedimos na 1ª estrela). */
    var pediuPermissao: Boolean
        get() = prefs.getBoolean(PEDIU, false)
        set(v) = prefs.edit().putBoolean(PEDIU, v).apply()

    private companion object {
        const val CHAVE = "lista"
        const val PEDIU = "pediu_permissao"
    }
}

/** Ids da diária e do mercado noturno que estão na lista de desejos, na ordem da loja. */
fun desejosNaLoja(desejos: Set<String>, loja: Loja): List<String> {
    val alvo = desejos.mapTo(HashSet()) { it.lowercase() }
    val ids = loja.diaria.map { it.id } + loja.mercado.orEmpty().map { it.id }
    return ids.map { it.lowercase() }.filter { it in alvo }.distinct()
}

/** A loja troca às 00:00 UTC; o aviso roda às 00:02 UTC (21h02 de Brasília) e tenta de novo se a loja ainda for a de ontem. */
private val HORA_AVISO: LocalTime = LocalTime.of(0, 2)

/** Quanto falta até a próxima 00:02 UTC (estritamente depois de [agoraUtc]). */
fun proximaExecucao(agoraUtc: Instant): Duration {
    val agora = agoraUtc.atOffset(ZoneOffset.UTC)
    var alvo = agora.toLocalDate().atTime(HORA_AVISO).atOffset(ZoneOffset.UTC)
    if (!alvo.isAfter(agora)) alvo = alvo.plusDays(1)
    return Duration.between(agora, alvo)
}

private val MARCAS = Regex("\\p{Mn}+")

/** Minúsculo e sem acento, para a busca por nome. */
internal fun normalizar(s: String): String =
    MARCAS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase().trim()

/** Skins do catálogo cujo nome contém [termo] (sem diferenciar maiúsculas/acentos). */
fun buscarSkins(todas: Collection<SkinDetalhe>, termo: String): List<SkinDetalhe> {
    val t = normalizar(termo)
    if (t.isEmpty()) return emptyList()
    return todas.filter { normalizar(it.nome).contains(t) }.sortedBy { it.nome }
}
