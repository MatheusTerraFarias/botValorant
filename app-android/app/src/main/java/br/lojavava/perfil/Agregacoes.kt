package br.lojavava.perfil

import br.lojavava.galera.Membro

/*
 * Agregações das estatísticas (1.8). Partida antiga sem dano/rounds/duração/extra fica fora
 * da conta daquele número (ADR, horas, armas, companheiros) em vez de somar zero.
 */

/**
 * Tudo de um agente. [horas] = soma das durações; [adr] = dano / rounds e [maisMenosPorRound]
 * = (K−D) / rounds, só nas partidas com o dado (null sem nenhuma). [melhorMapa] = maior vitória %
 * entre os mapas com 2+ partidas, senão o mais jogado. [mapas] = [porMapa] com esse agente.
 */
data class StatAgenteCompleto(
    val agente: String,
    val partidas: Int,
    val vitorias: Int?,
    val kd: Double,
    val hs: Int?,
    val horas: Double?,
    val adr: Int?,
    val maisMenosPorRound: Double?,
    val melhorMapa: String?,
    val mapas: List<StatMapa>,
)

/** Uma arma: [vitorias] = % dos rounds com ela que o seu time ganhou (null sem rounds). */
data class StatArma(val arma: String, val abates: Int, val rounds: Int, val vitorias: Int?)

/** Uma função de agente ("Duelista"…). */
data class StatClasse(val classe: String, val partidas: Int, val vitorias: Int?, val kd: Double, val adr: Int?, val hs: Int?)

/** Um ato ([temporada] = uuid minúsculo). [rr] = soma do RR das partidas com RR; null sem nenhuma. */
data class StatAto(
    val temporada: String,
    val partidas: Int,
    val vitorias: Int?,
    val kd: Double,
    val hs: Int?,
    val adr: Int?,
    val rr: Int?,
)

/** Partidas com [membro] no seu time; [kd] = o seu K/D nelas. */
data class StatCompanheiro(val membro: Membro, val partidas: Int, val vitorias: Int?, val kd: Double)

/** Filtro "outros" de [filtrarPorModo]: filas fora de [FILAS_COM_FILTRO]. */
const val MODO_OUTROS = "outros"

/** Filas com filtro próprio, na ordem dos chips. */
val FILAS_COM_FILTRO = listOf("competitive", "unrated", "swiftplay", "spikerush", "deathmatch")

private fun kd(ps: List<PartidaStat>): Double {
    val k = ps.sumOf { it.k }
    val d = ps.sumOf { it.d }
    return if (d == 0) k.toDouble() else k.toDouble() / d
}

private fun hs(ps: List<PartidaStat>): Int? = hsPercentual(ps.sumOf { it.tirosCabeca }, ps.sumOf { it.tirosTotal })

private fun comRounds(ps: List<PartidaStat>) = ps.filter { (it.rounds ?: 0) > 0 }

private fun adr(ps: List<PartidaStat>): Int? {
    val com = comRounds(ps).filter { it.dano != null }
    if (com.isEmpty()) return null
    return Math.round(com.sumOf { it.dano!! }.toDouble() / com.sumOf { it.rounds!! }).toInt()
}

/** Por agente, com tudo da tela do agente; mais jogados primeiro. */
fun porAgenteCompleto(ps: List<PartidaStat>): List<StatAgenteCompleto> =
    ps.filter { it.agente != null }.groupBy { it.agente!! }.map { (agente, lista) ->
        val mapas = porMapa(lista)
        val duracoes = lista.mapNotNull { it.duracaoMs }
        val rodadas = comRounds(lista)
        StatAgenteCompleto(
            agente = agente,
            partidas = lista.size,
            vitorias = pctVitorias(lista),
            kd = kd(lista),
            hs = hs(lista),
            horas = if (duracoes.isEmpty()) null else duracoes.sum() / 3.6e6,
            adr = adr(lista),
            maisMenosPorRound = if (rodadas.isEmpty()) null else (rodadas.sumOf { it.k - it.d }).toDouble() / rodadas.sumOf { it.rounds!! },
            melhorMapa = mapas.filter { it.partidas >= 2 && it.vitorias != null }
                .maxWithOrNull(compareBy<StatMapa> { it.vitorias }.thenBy { it.partidas })?.mapa
                ?: mapas.firstOrNull()?.mapa,
            mapas = mapas,
        )
    }.sortedWith(compareByDescending<StatAgenteCompleto> { it.partidas }.thenByDescending { it.vitorias ?: -1 })

/** Partidas no mapa [mapaId] (e com o agente [agenteId], se dado), na ordem recebida. */
fun partidasNoMapa(ps: List<PartidaStat>, mapaId: String, agenteId: String? = null): List<PartidaStat> =
    ps.filter { it.mapa == mapaId && (agenteId == null || it.agente == agenteId) }

/** Por arma (uuid minúsculo), só das partidas com [PartidaStat.extra]; mais abates primeiro. */
fun porArma(ps: List<PartidaStat>): List<StatArma> {
    val soma = mutableMapOf<String, UsoArma>()
    for ((uuid, u) in ps.flatMap { it.extra?.armas.orEmpty().entries }) {
        val s = soma[uuid] ?: UsoArma(0, 0, 0)
        soma[uuid] = UsoArma(s.abates + u.abates, s.rounds + u.rounds, s.roundsGanhos + u.roundsGanhos)
    }
    return soma.map { (uuid, u) -> StatArma(uuid, u.abates, u.rounds, hsPercentual(u.roundsGanhos, u.rounds)) }
        .sortedWith(compareByDescending<StatArma> { it.abates }.thenByDescending { it.rounds })
}

/**
 * Por função do agente ([AgenteInfo.classe]); agente fora do catálogo ou sem função fica de fora.
 * Mais jogadas primeiro.
 */
fun porClasse(ps: List<PartidaStat>, agentes: Map<String, AgenteInfo>): List<StatClasse> =
    ps.groupBy { p -> p.agente?.let { agentes[it]?.classe } }.filterKeys { it != null }.map { (classe, lista) ->
        StatClasse(classe!!, lista.size, pctVitorias(lista), kd(lista), adr(lista), hs(lista))
    }.sortedWith(compareByDescending<StatClasse> { it.partidas }.thenByDescending { it.vitorias ?: -1 })

/** Por ato, do mais recente (pela partida mais nova) ao mais antigo. Ato sem partida não aparece. */
fun porAto(ps: List<PartidaStat>): List<StatAto> =
    ps.filter { it.temporada != null }.groupBy { it.temporada!! }.map { (temporada, lista) ->
        val rrs = lista.mapNotNull { it.rr }
        lista.maxOf { it.inicio ?: 0 } to
            StatAto(temporada, lista.size, pctVitorias(lista), kd(lista), hs(lista), adr(lista), if (rrs.isEmpty()) null else rrs.sum())
    }.sortedByDescending { it.first }.map { it.second }

/**
 * Por membro do bot com puuid conhecido (menos você) que esteve no seu time em alguma partida
 * com [PartidaStat.extra]; mais partidas juntos primeiro.
 */
fun comCompanheiros(ps: List<PartidaStat>, membros: List<Membro>): List<StatCompanheiro> =
    membros.filter { !it.voce && !it.puuid.isNullOrBlank() }.mapNotNull { m ->
        val puuid = m.puuid!!.lowercase()
        val juntos = ps.filter { p -> p.extra?.aliados?.any { it.equals(puuid, ignoreCase = true) } == true }
        if (juntos.isEmpty()) null else StatCompanheiro(m, juntos.size, pctVitorias(juntos), kd(juntos))
    }.sortedWith(compareByDescending<StatCompanheiro> { it.partidas }.thenByDescending { it.vitorias ?: -1 })

/** A fila está no [modo]? null = todos; [MODO_OUTROS] = fora de [FILAS_COM_FILTRO]; senão a fila exata. */
fun noModo(fila: String, modo: String?): Boolean = when (modo) {
    null -> true
    MODO_OUTROS -> fila.lowercase() !in FILAS_COM_FILTRO
    else -> fila.equals(modo, ignoreCase = true)
}

fun filtrarPorModo(ps: List<PartidaStat>, modo: String?): List<PartidaStat> = ps.filter { noModo(it.fila, modo) }

/** "12,5 h"; sem dado → "—". */
fun textoHoras(h: Double?): String = h?.let { String.format(java.util.Locale.US, "%.1f h", it).replace('.', ',') } ?: "—"

/** "+0,35", "−0,20" (sinal de menos de verdade), "0,00"; sem dado → "—". */
fun textoMaisMenos(v: Double?): String {
    if (v == null) return "—"
    val n = String.format(java.util.Locale.US, "%.2f", Math.abs(v)).replace('.', ',')
    return when {
        n == "0,00" -> n
        v > 0 -> "+$n"
        else -> "−$n"
    }
}

/** Número inteiro; sem dado → "—". */
fun textoNumero(n: Int?): String = n?.toString() ?: "—"
