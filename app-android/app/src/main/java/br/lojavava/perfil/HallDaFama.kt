package br.lojavava.perfil

import br.lojavava.galera.Membro
import br.lojavava.galera.textoKd
import br.lojavava.galera.textoPct
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Fuso do grupo: o mês é o de Brasília (o bot e o resto do app usam o mesmo). */
val FUSO_GRUPO: ZoneId = ZoneId.of("America/Sao_Paulo")

/** Mínimo de partidas no mês para entrar nos prêmios de taxa (K/D e vitórias %), para um jogo de sorte não ganhar. */
const val MINIMO_PARTIDAS_HALL = 10

/** Quantos colocados cada prêmio mostra. */
const val COLOCADOS_HALL = 3

/** Um colocado de um prêmio: quem e o valor já formatado ("+120 RR"). */
data class Colocado(val membro: Membro, val valor: String)

/** Um prêmio do mês ("Mais subiu") com os primeiros colocados; [regra] explica a conta em uma frase. */
data class PremioMes(val titulo: String, val regra: String, val ranking: List<Colocado>)

/** Meses em que alguém tem partida, do mais novo ao mais velho. */
fun mesesComPartidas(dados: Map<Membro, List<PartidaStat>>, zona: ZoneId = FUSO_GRUPO): List<YearMonth> =
    dados.values.flatten().mapNotNull { mesDe(it, zona) }.distinct().sortedDescending()

private fun mesDe(p: PartidaStat, zona: ZoneId): YearMonth? =
    p.inicio?.let { YearMonth.from(Instant.ofEpochMilli(it).atZone(zona)) }

private class Mes(val membro: Membro, val partidas: List<PartidaStat>) {
    val rr: Int? = partidas.mapNotNull { it.rr }.takeIf { it.isNotEmpty() }?.sum()
    val kd: Double? = partidas.sumOf { it.d }.let { d ->
        val k = partidas.sumOf { it.k }
        if (partidas.isEmpty()) null else if (d == 0) k.toDouble() else k.toDouble() / d
    }
    val vitorias: Int? = pctVitorias(partidas)
    val horas: Double? = partidas.mapNotNull { it.duracaoMs }.takeIf { it.isNotEmpty() }?.sum()?.let { it / 3.6e6 }
}

/**
 * Prêmios do [mes] a partir das partidas de cada membro ([dados]): mais RR ganho, mais partidas, melhor
 * K/D e mais vitórias % (esses dois só com [minimo] partidas no mês) e mais horas jogadas (quando as
 * partidas têm duração). Cada prêmio mostra os [COLOCADOS_HALL] primeiros; prêmio sem ninguém não aparece.
 * Empate fica na ordem de [dados].
 */
fun premiosDoMes(
    dados: Map<Membro, List<PartidaStat>>,
    mes: YearMonth,
    zona: ZoneId = FUSO_GRUPO,
    minimo: Int = MINIMO_PARTIDAS_HALL,
): List<PremioMes> {
    val doMes = dados.map { (m, ps) -> Mes(m, ps.filter { mesDe(it, zona) == mes }) }.filter { it.partidas.isNotEmpty() }
    fun premio(titulo: String, regra: String, quem: List<Mes>, ordem: (Mes) -> Double, valor: (Mes) -> String) =
        PremioMes(titulo, regra, quem.sortedByDescending(ordem).take(COLOCADOS_HALL).map { Colocado(it.membro, valor(it)) })
    val premios = listOf(
        premio(
            "Mais subiu", "Soma do RR das competitivas do mês",
            doMes.filter { (it.rr ?: 0) > 0 }, { it.rr!!.toDouble() },
        ) { "+${it.rr} RR" },
        premio(
            "Mais jogou", "Partidas no mês, de qualquer modo",
            doMes, { it.partidas.size.toDouble() },
        ) { partidasTexto(it.partidas.size) },
        premio(
            "Melhor K/D", "Abates por morte, com $minimo partidas ou mais",
            doMes.filter { it.partidas.size >= minimo && it.kd != null }, { it.kd!! },
        ) { textoKd(it.kd) },
        premio(
            "Mais vitórias", "Vitórias %, com $minimo partidas ou mais",
            doMes.filter { it.partidas.size >= minimo && it.vitorias != null }, { it.vitorias!!.toDouble() },
        ) { textoPct(it.vitorias) },
        premio(
            "Mais tempo de jogo", "Soma da duração das partidas",
            doMes.filter { (it.horas ?: 0.0) > 0.0 }, { it.horas!! },
        ) { textoHoras(it.horas) },
    )
    return premios.filter { it.ranking.isNotEmpty() }
}

private fun partidasTexto(n: Int) = if (n == 1) "1 partida" else "$n partidas"
