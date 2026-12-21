package br.lojavava.miras

/*
 * Miras do Valorant. O código de importação (ex.: "0;s;1;P;c;5;h;0;0l;4;0o;2;0a;1;0f;0;1b;0") não é
 * documentado pela Riot; a leitura abaixo segue o que a comunidade descobriu (projeto aberto
 * genesy/crosshair-codes, licença MIT). Por isso a prévia é aproximada e chave desconhecida é ignorada.
 */

/** Cores predefinidas (índice `c` → RRGGBB); 8 = personalizada (hex em `u`). */
val CORES_MIRA = listOf("FFFFFF", "00FF00", "7FFF00", "DFFF00", "FFFF00", "00FFFF", "FF00FF", "FF0000")

/** Um grupo de linhas da mira (internas ou externas). */
data class LinhasMira(
    val mostrar: Boolean,
    val opacidade: Float,
    val comprimento: Float,
    val comprimentoVertical: Float,
    val espessura: Float,
    val distancia: Float,
)

/** A mira principal (ou da mira ao ADS): cor, contorno, ponto central e os dois grupos de linhas. */
data class SecaoMira(
    /** RRGGBBAA; já resolvida a partir do índice `c` ou do hex `u`. */
    val cor: String,
    val contorno: Boolean,
    val espessuraContorno: Float,
    val opacidadeContorno: Float,
    val ponto: Boolean,
    val tamanhoPonto: Float,
    val opacidadePonto: Float,
    val internas: LinhasMira,
    val externas: LinhasMira,
)

/** Uma mira lida de um código. [ads] = a mira diferente ao mirar (null quando copia a principal). */
data class Mira(val principal: SecaoMira, val ads: SecaoMira?)

private val NUMERICAS = setOf(
    "t", "o", "z", "a",
    "0a", "0l", "0v", "0t", "0o", "0s", "0e", "1a", "1l", "1v", "1t", "1o", "1s", "1e",
)
private val HEX = Regex("^[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")

/**
 * Lê um código de mira. null se estiver malformado: vazio, com espaço ou quebra de linha (o jogo recusa),
 * sem a seção `P`, com uma chave sem valor, número ilegível ou cor que não seja hex de 6 ou 8 dígitos.
 */
fun lerMira(codigo: String): Mira? {
    val texto = codigo.trim()
    if (texto.isEmpty() || texto.any { it.isWhitespace() }) return null
    val atomos = texto.split(';')
    if (atomos.size < 3 || atomos[0] != "0") return null
    val secoes = HashMap<Char, MutableMap<String, String>>()
    var atual: MutableMap<String, String>? = null
    var i = 1
    while (i < atomos.size) {
        val a = atomos[i]
        if (a == "P" || a == "A" || a == "S") {
            atual = secoes.getOrPut(a[0]) { mutableMapOf() }
            i++
            continue
        }
        if (i + 1 >= atomos.size || a.isEmpty()) return null
        atual?.put(a, atomos[i + 1])
        i += 2
    }
    val principal = secaoDe(secoes['P'] ?: return null) ?: return null
    val ads = secoes['A']?.let { secaoDe(it) ?: return null }
    return Mira(principal, ads)
}

private fun secaoDe(m: Map<String, String>): SecaoMira? {
    for ((k, v) in m) {
        if (k in NUMERICAS && v.toFloatOrNull() == null) return null
        if (k == "u" && !HEX.matches(v)) return null
    }
    fun num(k: String, padrao: Float) = m[k]?.toFloatOrNull() ?: padrao
    fun bool(k: String, padrao: Boolean) = m[k]?.let { it == "1" } ?: padrao
    val indice = m["c"]?.toIntOrNull() ?: 0
    val cor = if (indice == 8) (m["u"] ?: "FFFFFF") else CORES_MIRA.getOrElse(indice) { CORES_MIRA[0] }
    val corRgba = if (cor.length == 6) cor.uppercase() + "FF" else cor.uppercase()
    fun linhas(p: String, opacidade: Float, comprimento: Float, distancia: Float): LinhasMira {
        val h = num("${p}l", comprimento)
        // `g` = 1: o comprimento vertical é separado do horizontal.
        val v = if (bool("${p}g", false)) num("${p}v", h) else h
        return LinhasMira(
            mostrar = bool("${p}b", true),
            opacidade = num("${p}a", opacidade),
            comprimento = h,
            comprimentoVertical = v,
            espessura = num("${p}t", 2f),
            distancia = num("${p}o", distancia),
        )
    }
    return SecaoMira(
        cor = corRgba,
        contorno = bool("h", true),
        espessuraContorno = num("t", 1f),
        opacidadeContorno = num("o", 0.5f),
        ponto = bool("d", false),
        tamanhoPonto = num("z", 2f),
        opacidadePonto = num("a", 1f),
        internas = linhas("0", 0.8f, 6f, 3f),
        externas = linhas("1", 0.35f, 2f, 10f),
    )
}

/** Um código "limpo" (sem espaços nas pontas) se ele for lido; senão null. */
fun codigoValido(texto: String): String? = texto.trim().takeIf { lerMira(it) != null }

/** Uma mira de jogador profissional. [time] vazio = não informado pela fonte. */
data class MiraPro(val jogador: String, val time: String, val regiao: String, val codigo: String, val fonte: String)

/** Uma mira popular (de formato, não de jogador). */
data class MiraPopular(val nome: String, val codigo: String)

/** Uma mira salva por quem usa o app. */
data class MiraSalva(val nome: String, val codigo: String)

/** Fontes das listas, por letra, para mostrar de onde veio cada mira. */
val FONTES_MIRA = mapOf(
    "d" to "Dexerto, set/2024",
    "p" to "PCGamesN, jul/2026",
)

/** Lê `miras_pros.txt`: linhas "jogador|time|regiao|codigo|fonte"; comentário (#), linha ruim ou código inválido saem. */
fun lerPros(texto: String): List<MiraPro> = texto.lineSequence().mapNotNull { linha ->
    if (linha.isBlank() || linha.startsWith("#")) return@mapNotNull null
    val c = linha.split('|')
    if (c.size < 5) return@mapNotNull null
    val codigo = codigoValido(c[3]) ?: return@mapNotNull null
    MiraPro(c[0].trim(), c[1].trim(), c[2].trim().ifEmpty { "Outros" }, codigo, c[4].trim())
}.toList()

/** Lê `miras_populares.txt`: linhas "nome|codigo". */
fun lerPopulares(texto: String): List<MiraPopular> = texto.lineSequence().mapNotNull { linha ->
    if (linha.isBlank() || linha.startsWith("#")) return@mapNotNull null
    val c = linha.split('|')
    if (c.size < 2) return@mapNotNull null
    val codigo = codigoValido(c[1]) ?: return@mapNotNull null
    MiraPopular(c[0].trim(), codigo)
}.toList()

/** Ordem das regiões na tela; as que não estão aqui vão para o fim. */
val ORDEM_REGIOES = listOf("Americas", "EMEA", "Pacific", "China", "Outros")

/** Pros agrupados por região (na [ORDEM_REGIOES]) e, dentro, por time (ordem alfabética; sem time por último). */
fun agruparPros(pros: List<MiraPro>): List<Pair<String, List<Pair<String, List<MiraPro>>>>> =
    pros.groupBy { it.regiao }
        .toList()
        .sortedBy { (r, _) -> ORDEM_REGIOES.indexOf(r).let { if (it < 0) ORDEM_REGIOES.size else it } }
        .map { (regiao, lista) ->
            regiao to lista.groupBy { it.time }.toList()
                .sortedWith(compareBy({ it.first.isEmpty() }, { it.first.lowercase() }))
                .map { (time, ps) -> time to ps.sortedBy { it.jogador.lowercase() } }
        }
