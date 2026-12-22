package br.lojavava.dados

/**
 * A última loja que o app leu (o JSON do storefront) e quando. Na abertura, a loja do dia que já foi lida aparece na
 * hora, enquanto a Riot responde; a loja nova a substitui. Some junto com o resto ao desconectar.
 */
interface CacheDaLoja {
    var lojaJson: String?
    var lojaEm: Long
}

/** O cache da loja num arquivo só dele (sem criptografia: são ofertas públicas), longe do arquivo do login. */
class CacheDaLojaPrefs(private val prefs: android.content.SharedPreferences) : CacheDaLoja {
    override var lojaJson: String?
        get() = prefs.getString("json", null)
        set(v) { prefs.edit().apply { if (v == null) remove("json") else putString("json", v) }.apply() }

    override var lojaEm: Long
        get() = prefs.getLong("em", 0L)
        set(v) { prefs.edit().putLong("em", v).apply() }

    fun limpar() {
        prefs.edit().clear().apply()
    }
}

/**
 * O motivo e a hora do último apagamento do login neste aparelho (e conferências de 404 ignoradas), guardado fora do
 * arquivo do login para sobreviver a ele. Aparece em Configurações, para dizer por que o app pediu login de novo.
 */
class Diagnostico(private val prefs: android.content.SharedPreferences) {
    fun registrar(motivo: String) {
        val hora = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm:ss"))
        prefs.edit().putString("ultimo", "$hora · $motivo").apply()
    }

    fun ultimo(): String? = prefs.getString("ultimo", null)
}
