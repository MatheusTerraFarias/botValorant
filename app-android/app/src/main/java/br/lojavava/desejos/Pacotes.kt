package br.lojavava.desejos

import br.lojavava.loja.SkinDetalhe

/** Grupo das skins sem tema (linha) conhecido. */
const val PACOTE_OUTRAS = "Outras"

/**
 * Uma linha de skins (tema): [imagem] é a do bundle de mesmo nome quando existe
 * ([banner] = true, mostrar cortada como faixa) ou a da 1ª skin ([banner] = false,
 * mostrar inteira e centralizada).
 */
data class Pacote(val nome: String, val imagem: String?, val skins: List<SkinDetalhe>, val banner: Boolean = false, val sintetico: Boolean = false) {
    /** Chave estável; o grupo sintético "Outras" nunca colide com um tema de mesmo nome. */
    val chave: String get() = if (sintetico) CHAVE_OUTRAS else "tema#$nome"
}

/** Chave do grupo sintético "Outras". */
const val CHAVE_OUTRAS = "outras#sintetico"

private fun chave(nome: String) = nome.trim().lowercase()

/** Skin padrão (tema "Padrão"/"Standard" ou nome terminando assim): não entra nos pacotes. */
private fun ehPadrao(skin: SkinDetalhe, nomeTema: String?): Boolean {
    val t = nomeTema?.let(::chave)
    if (t == "padrão" || t == "standard") return true
    val n = skin.nome.trim()
    return n.endsWith("Padrão", ignoreCase = true) || n.endsWith("Standard", ignoreCase = true)
}

/**
 * Agrupa as skins pela linha (tema, [SkinDetalhe.tema] em [temas]), com o nome do tema
 * no cartão. Se houver bundle de mesmo nome em [bundles] (sem diferenciar maiúsculas,
 * ignorando espaços nas pontas), usa a imagem dele; senão, a da 1ª skin.
 * Linhas em ordem de nome; só skin sem tema vai para [PACOTE_OUTRAS], no fim.
 * Skins padrão, de passe (algum nível em [passe], ver [ehDePasse]) e da linha Champions
 * ([ehChampions]) ficam de fora;
 * pacote sem nenhuma skin não aparece.
 */
fun agruparPacotes(
    detalhes: Map<String, SkinDetalhe>,
    temas: Map<String, String>,
    bundles: Map<String, String?>,
    passe: Set<String> = emptySet(),
): List<Pacote> {
    val imagemBundle = bundles.entries.associate { chave(it.key) to it.value }
    val grupos = linkedMapOf<String, Pair<String, MutableList<SkinDetalhe>>>()
    val outras = mutableListOf<SkinDetalhe>()
    for (skin in detalhes.values) {
        val nomeTema = temas[skin.tema.lowercase()]?.trim()
        if (ehPadrao(skin, nomeTema) || ehDePasse(skin, passe) || ehChampions(nomeTema)) continue
        if (nomeTema.isNullOrEmpty()) {
            outras.add(skin)
            continue
        }
        grupos.getOrPut(chave(nomeTema)) { nomeTema to mutableListOf() }.second.add(skin)
    }
    val porNome = compareBy<SkinDetalhe>({ normalizar(it.nome) }, { it.nivel1 })
    val pacotes = grupos.map { (k, grupo) ->
        val ordenadas = grupo.second.sortedWith(porNome)
        val doBundle = imagemBundle[k]
        if (doBundle != null) Pacote(grupo.first, doBundle, ordenadas, banner = true)
        else Pacote(grupo.first, ordenadas.firstNotNullOfOrNull { it.imagem }, ordenadas)
    }.sortedBy { normalizar(it.nome) }
    if (outras.isEmpty()) return pacotes
    val ordenadas = outras.sortedWith(porNome)
    return pacotes + Pacote(PACOTE_OUTRAS, ordenadas.firstNotNullOfOrNull { it.imagem }, ordenadas, sintetico = true)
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

/** Se algum nível da skin (o 1 ou [SkinDetalhe.outrosNiveis]) é prêmio de contrato ([passe], minúsculos). */
fun ehDePasse(skin: SkinDetalhe, passe: Set<String>): Boolean =
    passe.isNotEmpty() && (skin.nivel1.lowercase() in passe || skin.outrosNiveis.any { it.lowercase() in passe })

/**
 * Linha Champions (tema começando com "Champions", sem diferenciar maiúsculas): foi vendida
 * só durante o torneio e não volta à loja, então fica fora dos pacotes (como as de passe).
 */
fun ehChampions(nomeTema: String?): Boolean =
    nomeTema?.trim()?.startsWith("champions", ignoreCase = true) == true
