package br.lojavava.galera

/** O nome que marca a pessoa: o nick sem a #tag, igual ao que o banco procura para avisar. */
fun nomeParaMarcar(m: Membro): String = nomeMembro(m).substringBefore('#').trim()

/** Onde está o "@" do nome sendo escrito logo antes do [cursor]; -1 = nenhum. */
private fun arroba(texto: String, cursor: Int): Int {
    val i = texto.lastIndexOf('@', cursor - 1)
    return if (i > 0 && texto[i - 1].isLetterOrDigit()) -1 else i
}

/** Quem pode ser marcado com o que já foi escrito depois do "@". */
fun sugestoes(texto: String, cursor: Int, nomes: List<String>): List<String> {
    val i = arroba(texto, cursor)
    return if (i < 0) emptyList() else nomes.filter { it.startsWith(texto.substring(i + 1, cursor), ignoreCase = true) }
}

/** Troca o pedaço escrito pelo [nome] inteiro; devolve o texto e a posição nova do cursor. */
fun marcar(texto: String, cursor: Int, nome: String): Pair<String, Int> {
    val antes = texto.substring(0, arroba(texto, cursor)) + "@$nome "
    return antes + texto.substring(cursor).removePrefix(" ") to antes.length
}

/** Onde estão os "@Nome" de quem é da galera, para destacar. */
fun marcados(texto: String, nomes: List<String>): List<IntRange> {
    if (nomes.isEmpty() || '@' !in texto) return emptyList()
    val opcoes = nomes.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    return Regex("@(?:$opcoes)(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE).findAll(texto).map { it.range }.toList()
}
