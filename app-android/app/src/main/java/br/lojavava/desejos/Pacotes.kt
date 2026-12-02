package br.lojavava.desejos

import br.lojavava.loja.SkinDetalhe

/** Grupo de skins sem pacote (tema sem bundle de mesmo nome, ou skin sem tema). */
const val PACOTE_OUTRAS = "Outras"

/** Um pacote (bundle) da loja: [imagem] do bundle (ou da 1ª skin) e as skins dele, por nome. */
data class Pacote(val nome: String, val imagem: String?, val skins: List<SkinDetalhe>)

private fun chave(nome: String) = nome.trim().lowercase()

/** Skin padrão (tema "Padrão"/"Standard" ou nome terminando assim): não entra nos pacotes. */
private fun ehPadrao(skin: SkinDetalhe, nomeTema: String?): Boolean {
    val t = nomeTema?.let(::chave)
    if (t == "padrão" || t == "standard") return true
    val n = skin.nome.trim()
    return n.endsWith("Padrão", ignoreCase = true) || n.endsWith("Standard", ignoreCase = true)
}

/**
 * Agrupa as skins por pacote: skin → tema ([SkinDetalhe.tema] em [temas]) → bundle de
 * mesmo nome em [bundles] (sem diferenciar maiúsculas, ignorando espaços nas pontas).
 * Pacotes em ordem de nome; sem bundle vai para [PACOTE_OUTRAS], no fim. Skins padrão ficam de fora.
 */
fun agruparPacotes(
    detalhes: Map<String, SkinDetalhe>,
    temas: Map<String, String>,
    bundles: Map<String, String?>,
): List<Pacote> {
    val porChave = bundles.entries.associateBy({ chave(it.key) }, { it.key.trim() to it.value })
    val grupos = linkedMapOf<String, MutableList<SkinDetalhe>>()
    val outras = mutableListOf<SkinDetalhe>()
    for (skin in detalhes.values) {
        val nomeTema = temas[skin.tema.lowercase()]
        if (ehPadrao(skin, nomeTema)) continue
        val k = nomeTema?.let(::chave)
        if (k != null && k.isNotEmpty() && k in porChave) grupos.getOrPut(k) { mutableListOf() }.add(skin)
        else outras.add(skin)
    }
    val porNome = compareBy<SkinDetalhe>({ normalizar(it.nome) }, { it.nivel1 })
    val pacotes = grupos.map { (k, skins) ->
        val (nome, imagem) = porChave.getValue(k)
        val ordenadas = skins.sortedWith(porNome)
        Pacote(nome, imagem ?: ordenadas.firstNotNullOfOrNull { it.imagem }, ordenadas)
    }.sortedBy { normalizar(it.nome) }
    if (outras.isEmpty()) return pacotes
    val ordenadas = outras.sortedWith(porNome)
    return pacotes + Pacote(PACOTE_OUTRAS, ordenadas.firstNotNullOfOrNull { it.imagem }, ordenadas)
}

/** Pacotes cujo nome, ou o nome de alguma skin, contém [termo] (sem acento/maiúsculas). Vazio → todos. */
fun filtrarPacotes(pacotes: List<Pacote>, termo: String): List<Pacote> {
    val t = normalizar(termo)
    if (t.isEmpty()) return pacotes
    return pacotes.filter { p -> normalizar(p.nome).contains(t) || p.skins.any { normalizar(it.nome).contains(t) } }
}

/** "N armas · M marcadas" do cartão do pacote. */
fun textoPacote(pacote: Pacote, desejos: Set<String>): String {
    val n = pacote.skins.size
    val m = pacote.skins.count { it.nivel1.lowercase() in desejos }
    return "$n ${if (n == 1) "arma" else "armas"} · $m ${if (m == 1) "marcada" else "marcadas"}"
}

/** Se todas as [ids] estão marcadas (lista vazia → false). */
fun todosMarcados(ids: Collection<String>, desejos: Set<String>): Boolean =
    ids.isNotEmpty() && ids.all { it.lowercase() in desejos }
