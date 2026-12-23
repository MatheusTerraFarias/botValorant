package br.lojavava.perfil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.dados.FonteGrupo
import br.lojavava.galera.Membro
import br.lojavava.galera.PartidaMembro
import br.lojavava.galera.eu
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** Janela das estatísticas (dias para trás a partir de agora). */
const val DIAS_ESTATISTICAS = 30

/** Quanto do servidor pedir (o máximo do painel), para o histórico por ato. */
const val DIAS_TEMPORADA = 120

/** Quantas competitivas entram no gráfico de RR. */
const val PONTOS_GRAFICO_RR = 20

/**
 * Uma partida sua, igual venha do servidor ou do app. [mapa] = `mapId` e [agente] = uuid,
 * ambos minúsculos (null = sem dado); [inicio] em ms. Os campos da 1.8 ([rounds], [dano],
 * [duracaoMs], [temporada], [extra]) ficam null nas partidas antigas: nunca valem zero.
 */
data class PartidaStat(
    val id: String,
    val inicio: Long?,
    val fila: String,
    val mapa: String?,
    val agente: String?,
    val venceu: Boolean?,
    val k: Int,
    val d: Int,
    val tirosCabeca: Int,
    val tirosTotal: Int,
    val rr: Int?,
    val rounds: Int? = null,
    val dano: Int? = null,
    val duracaoMs: Long? = null,
    val temporada: String? = null,
    val extra: ExtraPartida? = null,
    /** 1.9: assistências, pontos (ACS = pontos / rounds) e tiros no corpo/pernas (0 = sem dado). */
    val a: Int = 0,
    val score: Int? = null,
    val tirosCorpo: Int = 0,
    val tirosPerna: Int = 0,
)

/** [vitorias] e [hs] em %, null = sem dado; [kd] = kills / mortes (sem mortes → kills). */
data class StatAgente(val agente: String, val partidas: Int, val vitorias: Int?, val kd: Double, val hs: Int?)

data class StatMapa(val mapa: String, val partidas: Int, val vitorias: Int?)

/** ISO-8601 com offset (como o painel manda) → ms; null se faltar ou não der para ler. */
fun inicioMillis(iso: String?): Long? = try {
    iso?.let { OffsetDateTime.parse(it).toInstant().toEpochMilli() }
} catch (_: DateTimeParseException) {
    null
}

private fun String?.semVazio(): String? = this?.lowercase()?.takeIf { it.isNotBlank() }

internal fun doServidor(p: PartidaMembro) = PartidaStat(
    id = p.matchId.lowercase(),
    inicio = inicioMillis(p.inicio),
    fila = p.fila.orEmpty(),
    mapa = p.mapa.semVazio(),
    agente = p.agente.semVazio(),
    venceu = p.venceu,
    k = p.k ?: 0,
    d = p.d ?: 0,
    tirosCabeca = p.hsCabeca ?: 0,
    tirosTotal = p.hsTotal ?: 0,
    rr = p.rr,
    rounds = p.rounds?.takeIf { it > 0 },
    dano = p.dano,
    duracaoMs = p.duracaoMs,
    temporada = p.temporada.semVazio(),
    extra = p.extra,
    a = p.a ?: 0,
    score = p.score,
)

internal fun doApp(p: Partida) = PartidaStat(
    id = p.id.lowercase(),
    inicio = p.inicio,
    fila = p.fila,
    mapa = p.mapaId.semVazio(),
    agente = p.agenteId.semVazio(),
    venceu = p.venceu,
    k = p.k,
    d = p.d,
    tirosCabeca = p.tirosCabeca,
    tirosTotal = p.tirosTotal,
    rr = p.rr,
    rounds = p.rounds.takeIf { it > 0 },
    dano = p.dano,
    duracaoMs = p.duracaoMs,
    temporada = p.temporada.semVazio(),
    extra = p.extra,
    a = p.a,
    // O app só tem o ACS (pontos / rounds, arredondado): refaz os pontos para somar nas médias.
    score = p.jogadores.firstOrNull { it.voce }?.acs?.let { it * maxOf(p.rounds, 1) }?.takeIf { p.rounds > 0 },
    tirosCorpo = p.tirosCorpo,
    tirosPerna = p.tirosPerna,
)

/**
 * Junta as partidas do servidor (histórico mais fundo) com as que o app carregou, pelo id
 * da partida: a linha do servidor vence, e o app só completa o que faltar nela (RR, mapa,
 * agente e os campos da 1.8). Fica com as dos últimos [dias] (sem horário → fora), mais novas primeiro.
 */
fun juntarPartidas(
    servidor: List<PartidaMembro>,
    app: List<Partida>,
    agora: Long,
    dias: Int? = DIAS_ESTATISTICAS,
): List<PartidaStat> {
    val doApp = app.filter { it.id.isNotBlank() }.associate { it.id.lowercase() to doApp(it) }
    val porId = LinkedHashMap<String, PartidaStat>()
    for (s in servidor.map(::doServidor)) {
        val a = doApp[s.id]
        porId[s.id] = if (a == null) {
            s
        } else {
            s.copy(
                rr = s.rr ?: a.rr, mapa = s.mapa ?: a.mapa, agente = s.agente ?: a.agente, rounds = s.rounds ?: a.rounds,
                dano = s.dano ?: a.dano, duracaoMs = s.duracaoMs ?: a.duracaoMs, temporada = s.temporada ?: a.temporada,
                extra = s.extra ?: a.extra, score = s.score ?: a.score,
                tirosCorpo = a.tirosCorpo, tirosPerna = a.tirosPerna, a = if (s.a == 0) a.a else s.a,
            )
        }
    }
    for ((id, a) in doApp) porId.putIfAbsent(id, a)
    val corte = dias?.let { agora - it * 24L * 60 * 60 * 1000 } // null = sem corte (tela da Temporada)
    return porId.values.filter { it.inicio != null && (corte == null || it.inicio >= corte) }.sortedByDescending { it.inicio }
}

internal fun pctVitorias(ps: List<PartidaStat>): Int? {
    val comResultado = ps.mapNotNull { it.venceu }
    if (comResultado.isEmpty()) return null
    return Math.round(100.0 * comResultado.count { it } / comResultado.size).toInt()
}

/** Por agente (partidas, vitórias %, K/D, HS% ponderado), mais jogados primeiro. */
fun porAgente(ps: List<PartidaStat>): List<StatAgente> =
    ps.filter { it.agente != null }.groupBy { it.agente!! }.map { (agente, lista) ->
        val k = lista.sumOf { it.k }
        val d = lista.sumOf { it.d }
        StatAgente(
            agente = agente,
            partidas = lista.size,
            vitorias = pctVitorias(lista),
            kd = if (d == 0) k.toDouble() else k.toDouble() / d,
            hs = hsPercentual(lista.sumOf { it.tirosCabeca }, lista.sumOf { it.tirosTotal }),
        )
    }.sortedWith(compareByDescending<StatAgente> { it.partidas }.thenByDescending { it.vitorias ?: -1 })

/** Por mapa (partidas, vitórias %), mais jogados primeiro. */
fun porMapa(ps: List<PartidaStat>): List<StatMapa> =
    ps.filter { it.mapa != null }.groupBy { it.mapa!! }.map { (mapa, lista) ->
        StatMapa(mapa, lista.size, pctVitorias(lista))
    }.sortedWith(compareByDescending<StatMapa> { it.partidas }.thenByDescending { it.vitorias ?: -1 })

/**
 * Pontos do gráfico de RR: soma acumulada do RR das últimas [max] competitivas (com RR),
 * da mais velha para a mais nova. Vazia sem competitivas.
 */
fun serieRr(ps: List<PartidaStat>, max: Int = PONTOS_GRAFICO_RR): List<Int> {
    val rrs = ps.filter { it.fila.equals("competitive", ignoreCase = true) && it.rr != null && it.inicio != null }
        .sortedBy { it.inicio }
        .takeLast(max)
        .map { it.rr!! }
    return rrs.runningReduce { soma, rr -> soma + rr }
}

sealed interface EstadoEstatisticas {
    data object Carregando : EstadoEstatisticas

    /**
     * [servidor] vazio também quando a busca falhou: aí ficam só as partidas do app.
     * [membros] = a galera (para "Com a galera"); vazio se não deu para ler.
     */
    data class Pronto(val servidor: List<PartidaMembro>, val membros: List<Membro> = emptyList()) : EstadoEstatisticas
}

/**
 * Busca no painel as suas partidas guardadas pelo bot (uma vez por login, quando as
 * estatísticas abrem). A sua conta vem da galera ([membrosConhecidos] se a aba já leu,
 * senão pede o grupo). Qualquer falha só some com a parte do servidor.
 */
class EstatisticasViewModel(
    private val fonte: FonteGrupo,
    private val lerChave: () -> String?,
    private val membrosConhecidos: () -> List<Membro>?,
    private val lerGalera: () -> String? = { null },
) : ViewModel() {
    private val _estado = MutableStateFlow<EstadoEstatisticas>(EstadoEstatisticas.Carregando)
    val estado: StateFlow<EstadoEstatisticas> = _estado.asStateFlow()

    private var sessaoCarregada: Int? = null
    private var trabalho: Job? = null

    fun carregar(sessao: Int) {
        if (sessao == sessaoCarregada) return
        sessaoCarregada = sessao
        recarregar()
    }

    fun parar() {
        trabalho?.cancel()
        trabalho = null
        sessaoCarregada = null
        _estado.value = EstadoEstatisticas.Carregando
    }

    fun recarregar() {
        trabalho?.cancel()
        _estado.value = EstadoEstatisticas.Carregando
        trabalho = viewModelScope.launch {
            var membros = emptyList<Membro>()
            val partidas = try {
                val chave = lerChave()
                if (chave != null) membros = membrosConhecidos() ?: fonte.grupo(chave, lerGalera()).orEmpty()
                val conta = eu(membros)?.id
                if (chave == null || conta == null) emptyList() else fonte.partidasMembro(chave, conta, DIAS_TEMPORADA).orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Não loga: a mensagem pode carregar dados sensíveis.
                emptyList()
            }
            _estado.value = EstadoEstatisticas.Pronto(partidas, membros)
        }
    }
}
