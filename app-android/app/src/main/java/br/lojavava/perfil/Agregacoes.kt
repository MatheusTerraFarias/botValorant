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
    /** Pontos / rounds das partidas com os dois dados; null sem nenhuma. */
    val acs: Int? = null,
)

/** Uma arma: [vitorias] = % dos rounds com ela que o seu time ganhou (null sem rounds). */
data class StatArma(val arma: String, val abates: Int, val rounds: Int, val vitorias: Int?)

/** Uma função de agente ("Duelista"…). */
data class StatClasse(
    val classe: String,
    val partidas: Int,
    val vitorias: Int?,
    val kd: Double,
    val adr: Int?,
    val hs: Int?,
    val abates: Int = 0,
    val mortes: Int = 0,
    val assistencias: Int = 0,
    val vitoriasN: Int = 0,
    val derrotasN: Int = 0,
) {
    /** (abates + assistências) / mortes (sem mortes → abates + assistências). */
    val kda: Double get() = if (mortes == 0) (abates + assistencias).toDouble() else (abates + assistencias).toDouble() / mortes
}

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
data class StatCompanheiro(
    val membro: Membro,
    val partidas: Int,
    val vitorias: Int?,
    val kd: Double,
    val vitoriasN: Int = 0,
    val derrotasN: Int = 0,
)

/** Filtro "outros" de [filtrarPorModo]: filas fora de [FILAS_COM_FILTRO]. */
const val MODO_OUTROS = "outros"

/** Filtro "personalizadas" de [filtrarPorModo]: partidas customizadas (a Riot manda a fila vazia ou "custom"). */
const val MODO_PERSONALIZADAS = "personalizadas"

/** Filas com filtro próprio, na ordem dos chips. */
val FILAS_COM_FILTRO = listOf("competitive", "unrated", "swiftplay", "spikerush", "deathmatch", "hurm")

private fun ehPersonalizada(fila: String) = fila.isBlank() || fila.equals("custom", ignoreCase = true)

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

/** ACS = pontos / rounds, só das partidas com os dois dados; null sem nenhuma. */
fun acs(ps: List<PartidaStat>): Int? {
    val com = comRounds(ps).filter { it.score != null }
    if (com.isEmpty()) return null
    return Math.round(com.sumOf { it.score!! }.toDouble() / com.sumOf { it.rounds!! }).toInt()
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
            acs = acs(lista),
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
        StatClasse(
            classe!!, lista.size, pctVitorias(lista), kd(lista), adr(lista), hs(lista),
            abates = lista.sumOf { it.k }, mortes = lista.sumOf { it.d }, assistencias = lista.sumOf { it.a },
            vitoriasN = lista.count { it.venceu == true }, derrotasN = lista.count { it.venceu == false },
        )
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
        if (juntos.isEmpty()) null else StatCompanheiro(
            m, juntos.size, pctVitorias(juntos), kd(juntos),
            vitoriasN = juntos.count { it.venceu == true }, derrotasN = juntos.count { it.venceu == false },
        )
    }.sortedWith(compareByDescending<StatCompanheiro> { it.partidas }.thenByDescending { it.vitorias ?: -1 })

/**
 * A fila está no [modo]? null = todos; [MODO_PERSONALIZADAS] = customizadas; [MODO_OUTROS] = fora de
 * [FILAS_COM_FILTRO] e das customizadas; senão a fila exata.
 */
fun noModo(fila: String, modo: String?): Boolean = when (modo) {
    null -> true
    MODO_PERSONALIZADAS -> ehPersonalizada(fila)
    MODO_OUTROS -> fila.lowercase() !in FILAS_COM_FILTRO && !ehPersonalizada(fila)
    else -> fila.equals(modo, ignoreCase = true)
}

fun filtrarPorModo(ps: List<PartidaStat>, modo: String?): List<PartidaStat> = ps.filter { noModo(it.fila, modo) }

/** Resumo dos últimos 7 dias. [rr] = soma do RR das partidas com RR; null sem nenhuma. */
data class ResumoSemana(val rr: Int?, val partidas: Int, val vitorias: Int, val derrotas: Int, val kd: Double?)

private const val DIA_MS = 24L * 60 * 60 * 1000

fun resumoSemana(ps: List<PartidaStat>, agora: Long): ResumoSemana = resumoDesde(ps, agora - 7 * DIA_MS).base

/** Resumo de um período (a semana, o ato): os números da semana mais vitórias %, HS % e ADR. */
data class ResumoPeriodo(val base: ResumoSemana, val vitoriasPct: Int?, val hs: Int?, val adr: Int?)

/** Partidas que começaram em [desde] (ms) ou depois; sem horário ficam de fora. */
fun resumoDesde(ps: List<PartidaStat>, desde: Long): ResumoPeriodo {
    val periodo = ps.filter { (it.inicio ?: 0L) >= desde }
    val rrs = periodo.mapNotNull { it.rr }
    return ResumoPeriodo(
        base = ResumoSemana(
            rr = if (rrs.isEmpty()) null else rrs.sum(),
            partidas = periodo.size,
            vitorias = periodo.count { it.venceu == true },
            derrotas = periodo.count { it.venceu == false },
            kd = if (periodo.isEmpty()) null else kd(periodo),
        ),
        vitoriasPct = pctVitorias(periodo),
        hs = hs(periodo),
        adr = adr(periodo),
    )
}

/** Resultado das [n] partidas mais novas (mais nova primeiro); null = sem resultado. */
fun formaRecente(ps: List<PartidaStat>, n: Int = 15): List<Boolean?> =
    ps.sortedByDescending { it.inicio ?: 0L }.take(n).map { it.venceu }

/** Um dia do calendário de atividade. [kd] e [minutos] null = sem dado; [vitoriasPct] null sem resultado. */
data class DiaAtividade(val dia: java.time.LocalDate, val partidas: Int, val kd: Double?, val vitoriasPct: Int?, val minutos: Int?)

/** Partidas agrupadas pelo dia (no fuso [zona]) em que começaram; partida sem horário fica de fora. */
fun atividadePorDia(ps: List<PartidaStat>, zona: java.time.ZoneId = java.time.ZoneId.systemDefault()): Map<java.time.LocalDate, DiaAtividade> =
    ps.filter { it.inicio != null }
        .groupBy { java.time.Instant.ofEpochMilli(it.inicio!!).atZone(zona).toLocalDate() }
        .mapValues { (dia, lista) ->
            val duracoes = lista.mapNotNull { it.duracaoMs }
            DiaAtividade(
                dia = dia,
                partidas = lista.size,
                kd = kd(lista),
                vitoriasPct = pctVitorias(lista),
                minutos = if (duracoes.isEmpty()) null else Math.round(duracoes.sum() / 60000.0).toInt(),
            )
        }

/** Tiros em cada zona do corpo; [total] 0 = sem dado. */
data class Precisao(val cabeca: Int, val corpo: Int, val perna: Int) {
    val total: Int get() = cabeca + corpo + perna
    fun pct(parte: Int): Double? = if (total == 0) null else 100.0 * parte / total
}

/** Soma só das partidas com o corte corpo/pernas (as que o app leu; as do servidor só têm cabeça/total). */
fun precisao(ps: List<PartidaStat>): Precisao {
    val com = ps.filter { it.tirosTotal > 0 && it.tirosCabeca + it.tirosCorpo + it.tirosPerna == it.tirosTotal }
    return Precisao(com.sumOf { it.tirosCabeca }, com.sumOf { it.tirosCorpo }, com.sumOf { it.tirosPerna })
}

/** HS % de cada uma das [max] partidas mais novas com tiros, da mais velha para a mais nova. */
fun hsPorPartida(ps: List<PartidaStat>, max: Int = 20): List<Int> =
    ps.filter { it.tirosTotal > 0 }.sortedByDescending { it.inicio ?: 0L }.take(max).reversed()
        .mapNotNull { hsPercentual(it.tirosCabeca, it.tirosTotal) }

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
