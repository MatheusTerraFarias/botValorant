package br.lojavava.galera

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.lojavava.dados.FonteGrupo
import br.lojavava.painel.ContaNaoEncontrada
import br.lojavava.perfil.ExtraPartida
import br.lojavava.perfil.PartidaStat
import br.lojavava.perfil.UsoArma
import br.lojavava.perfil.filtrarPorModo
import br.lojavava.perfil.resumoDesde
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale

const val MSG_ERRO_GALERA = "Não deu para carregar a galera"

/**
 * Uma conta do bot em `/api/app/grupo` (agregados dos últimos 30 dias). Uuids em minúsculas;
 * [mapaTop] é o `mapId` (caminho do mapa, minúsculo); [voce] marca a conta de quem pede.
 */
data class Membro(
    val id: String,
    val nome: String,
    val nick: String?,
    val card: String?,
    val tier: Int?,
    val rr: Int?,
    val rrSemana: Int,
    val partidasSemana: Int,
    val kd: Double?,
    val hs: Int?,
    val vitorias: Int?,
    val agenteTop: String?,
    val mapaTop: String?,
    val lojaHoje: List<String>,
    val loginExpirou: Boolean,
    val voce: Boolean,
    /** puuid da Riot (minúsculo); null = o painel não sabe. */
    val puuid: String? = null,
    /** Entrou agora e o servidor ainda não buscou os dados. */
    val buscando: Boolean = false,
)

/** Partida resumida de um membro (`/api/app/partidas-membro`). */
data class PartidaMembro(
    val matchId: String,
    val inicio: String?,
    val fila: String?,
    val mapa: String?,
    val agente: String?,
    val venceu: Boolean?,
    val k: Int?,
    val d: Int?,
    val a: Int?,
    val score: Int?,
    val rounds: Int?,
    val hsCabeca: Int?,
    val hsTotal: Int?,
    val rr: Int?,
    /** Campos da 1.8: null nas partidas gravadas antes. */
    val dano: Int? = null,
    val duracaoMs: Long? = null,
    val temporada: String? = null,
    val extra: ExtraPartida? = null,
)

private fun JsonObject.texto(chave: String): String = getValue(chave).jsonPrimitive.content
private fun JsonObject.opcional(chave: String): JsonPrimitive? = (this[chave] as? JsonPrimitive)?.takeUnless { it is JsonNull }
private fun JsonObject.textoOuNull(chave: String): String? = opcional(chave)?.content?.takeIf { it.isNotBlank() }
private fun JsonObject.inteiroOuNull(chave: String): Int? = opcional(chave)?.int
private fun JsonObject.idOuNull(chave: String): String? = textoOuNull(chave)?.lowercase()

/** Lê `/api/app/grupo` (já ordenado por elo pelo painel). Lança se vier fora do formato. */
fun parseGrupo(json: JsonObject): List<Membro> =
    json.getValue("membros").jsonArray.map { e ->
        val o = e.jsonObject
        Membro(
            id = o.texto("id"),
            nome = o.texto("nome"),
            nick = o.textoOuNull("nick"),
            card = o.idOuNull("card"),
            tier = o.inteiroOuNull("tier"),
            rr = o.inteiroOuNull("rr"),
            rrSemana = o.inteiroOuNull("rrSemana") ?: 0,
            partidasSemana = o.inteiroOuNull("partidasSemana") ?: 0,
            kd = o.opcional("kd")?.double,
            hs = o.inteiroOuNull("hs"),
            vitorias = o.inteiroOuNull("vitorias"),
            agenteTop = o.idOuNull("agenteTop"),
            mapaTop = o.idOuNull("mapaTop"),
            lojaHoje = o["lojaHoje"]?.takeUnless { it is JsonNull }?.jsonArray?.map { it.jsonPrimitive.content.lowercase() }.orEmpty(),
            loginExpirou = o.opcional("loginExpirou")?.boolean ?: false,
            voce = o.opcional("voce")?.boolean ?: false,
            puuid = o.idOuNull("puuid"),
            buscando = o.opcional("buscando")?.boolean ?: false,
        )
    }

/** Lê `/api/app/partidas-membro` (mais novas primeiro). Lança se vier fora do formato. */
fun parsePartidasMembro(json: JsonObject): List<PartidaMembro> =
    json.getValue("partidas").jsonArray.map { e ->
        val o = e.jsonObject
        PartidaMembro(
            matchId = o.texto("match_id"),
            inicio = o.textoOuNull("inicio"),
            fila = o.textoOuNull("fila"),
            mapa = o.idOuNull("mapa"),
            agente = o.idOuNull("agente"),
            venceu = o.opcional("venceu")?.booleanOrNull,
            k = o.inteiroOuNull("k"),
            d = o.inteiroOuNull("d"),
            a = o.inteiroOuNull("a"),
            score = o.inteiroOuNull("score"),
            rounds = o.inteiroOuNull("rounds"),
            hsCabeca = o.inteiroOuNull("hs_cabeca"),
            hsTotal = o.inteiroOuNull("hs_total"),
            rr = o.inteiroOuNull("rr"),
            dano = o.inteiroOuNull("dano"),
            duracaoMs = o.opcional("duracao_ms")?.longOrNull,
            temporada = o.idOuNull("temporada"),
            extra = parseExtra(o["extra"] as? JsonObject),
        )
    }

/** `extra` do painel; null se faltar. Item fora do formato é ignorado, sem derrubar a lista. */
private fun parseExtra(o: JsonObject?): ExtraPartida? {
    o ?: return null
    fun puuids(chave: String) =
        (o[chave] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeUnless { p -> p is JsonNull }?.content?.lowercase() }
    val armas = (o["armas"] as? JsonObject).orEmpty().mapNotNull { (uuid, v) ->
        val a = v as? JsonObject ?: return@mapNotNull null
        fun n(c: String) = (a[c] as? JsonPrimitive)?.intOrNull ?: 0
        uuid.lowercase() to UsoArma(n("abates"), n("rounds"), n("roundsGanhos"))
    }.toMap()
    return ExtraPartida(armas, puuids("aliados"), puuids("adversarios"))
}

/** Nick do jogo; sem nick, o nome da conta no bot. */
/** puuid (minúsculo) → nick, dos membros que o painel conhece. */
fun nicksDe(membros: List<Membro>): Map<String, String> =
    membros.mapNotNull { m -> m.puuid?.takeIf { it.isNotBlank() }?.let { it.lowercase() to nomeMembro(m) } }.toMap()

fun nomeMembro(m: Membro): String = m.nick?.takeIf { it.isNotBlank() } ?: m.nome

/** Como a lista da galera é ordenada. [Elo] é a ordem que o painel já manda. */
enum class OrdemGalera(val rotulo: String) {
    Elo("Elo"),
    RrSemana("RR da semana"),
    Kd("K/D"),
    Partidas("Partidas"),
}

/** [membros] na [ordem]; quem empata fica na ordem do elo (a ordenação é estável). Sem dado vai para o fim. */
fun ordenarMembros(membros: List<Membro>, ordem: OrdemGalera): List<Membro> = when (ordem) {
    OrdemGalera.Elo -> membros
    OrdemGalera.RrSemana -> membros.sortedByDescending { it.rrSemana }
    OrdemGalera.Kd -> membros.sortedByDescending { it.kd ?: -1.0 }
    OrdemGalera.Partidas -> membros.sortedByDescending { it.partidasSemana }
}

/**
 * [m] só com as partidas do [modo] (null = todos): RR e partidas desde [desde]; K/D, HS, vitórias e favoritos
 * desde [desdeMedias] (tempos em ms).
 */
fun noPeriodo(m: Membro, ps: List<PartidaStat>, modo: String?, desde: Long, desdeMedias: Long = desde): Membro {
    val doModo = filtrarPorModo(ps, modo)
    val r = resumoDesde(doModo, desde).base
    val medias = resumoDesde(doModo, desdeMedias)
    val base = doModo.filter { (it.inicio ?: 0L) >= desdeMedias }
    fun maisJogado(de: (PartidaStat) -> String?) = base.mapNotNull(de).groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    return m.copy(
        rrSemana = r.rr ?: 0, partidasSemana = r.partidas, kd = medias.base.kd, hs = medias.hs, vitorias = medias.vitoriasPct,
        agenteTop = maisJogado { it.agente }, mapaTop = maisJogado { it.mapa },
    )
}

/** Só o Competitivo (e "todos") tem RR. */
fun temRr(modo: String?): Boolean = modo == null || modo == "competitive"

/** Segunda-feira, 0h de Brasília (ms): o mesmo começo de semana que o painel usa. */
fun inicioSemana(agora: Instant = Instant.now()): Long {
    val zona = ZoneId.of("America/Sao_Paulo")
    return agora.atZone(zona).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zona).toInstant().toEpochMilli()
}

/** Quem mais subiu, mais jogou e tem o melhor K/D; null quando ninguém passa de zero. */
data class DestaquesSemana(val subiu: Membro?, val jogou: Membro?, val kd: Membro?)

fun destaquesDaSemana(membros: List<Membro>): DestaquesSemana = DestaquesSemana(
    subiu = membros.filter { it.rrSemana > 0 }.maxByOrNull { it.rrSemana },
    jogou = membros.filter { it.partidasSemana > 0 }.maxByOrNull { it.partidasSemana },
    kd = membros.filter { (it.kd ?: 0.0) > 0.0 }.maxByOrNull { it.kd!! },
)

/** A sua entrada na lista (marcada pelo painel); null se não estiver. */
fun eu(membros: List<Membro>): Membro? = membros.firstOrNull { it.voce }

/** "+38 RR na semana" / "−12 RR na semana" / "0 RR na semana". */
fun textoRrSemana(rr: Int): String = when {
    rr > 0 -> "+$rr RR na semana"
    rr < 0 -> "−${-rr} RR na semana"
    else -> "0 RR na semana"
}

/** K/D com duas casas e vírgula ("1,25"); sem dado → "—". */
fun textoKd(kd: Double?): String = kd?.let { String.format(Locale.US, "%.2f", it).replace('.', ',') } ?: "—"

/** "27%"; sem dado → "—". */
fun textoPct(n: Int?): String = n?.let { "$it%" } ?: "—"

/** Tiers 0–2 são "sem classificação". */
private const val PRIMEIRO_TIER = 3

private fun temElo(tier: Int?): Boolean = tier != null && tier >= PRIMEIRO_TIER

/** "Ouro 2 · 55 RR"; sem tier (ou sem classificação) → "Sem elo". */
fun textoElo(tier: Int?, rr: Int?, nomeTier: (Int) -> String): String =
    if (!temElo(tier)) "Sem elo" else "${nomeTier(tier!!)} · ${rr ?: 0} RR"

/** Quem leva a linha da comparação; [Nenhum] = não dá para comparar (sem dado ou não é número). */
enum class Vencedor { Eu, Ele, Empate, Nenhum }

data class LinhaComparacao(val rotulo: String, val eu: String, val ele: String, val vencedor: Vencedor)

/** Nomes do catálogo para a comparação ([agente]/[mapa] → null se não achar). */
class NomesComparacao(
    val tier: (Int) -> String,
    val agente: (String) -> String?,
    val mapa: (String) -> String?,
)

private fun <T : Comparable<T>> quemGanha(eu: T?, ele: T?): Vencedor = when {
    eu == null || ele == null -> Vencedor.Nenhum
    eu > ele -> Vencedor.Eu
    eu < ele -> Vencedor.Ele
    else -> Vencedor.Empate
}

/** Valor do elo para comparar: tier e depois RR; sem elo → null. */
private fun valorElo(m: Membro): Int? = if (temElo(m.tier)) m.tier!! * 1000 + (m.rr ?: 0) else null

/**
 * "Comparar comigo": elo, K/D, HS%, vitórias %, partidas na semana (maior ganha) e
 * agente/mapa favorito (só informativo). No elo, quem tem elo ganha de quem não tem;
 * nos números, linha sem dado de um dos lados não tem vencedor.
 */
fun comparar(eu: Membro, ele: Membro, nomes: NomesComparacao): List<LinhaComparacao> {
    val elo = valorElo(eu) to valorElo(ele)
    val vencedorElo = when {
        elo.first == null && elo.second == null -> Vencedor.Nenhum
        elo.first == null -> Vencedor.Ele
        elo.second == null -> Vencedor.Eu
        else -> quemGanha(elo.first, elo.second)
    }
    val agente = { m: Membro -> m.agenteTop?.let(nomes.agente) ?: "—" }
    val mapa = { m: Membro -> m.mapaTop?.let(nomes.mapa) ?: "—" }
    return listOf(
        LinhaComparacao("Elo", textoElo(eu.tier, eu.rr, nomes.tier), textoElo(ele.tier, ele.rr, nomes.tier), vencedorElo),
        LinhaComparacao("K/D", textoKd(eu.kd), textoKd(ele.kd), quemGanha(eu.kd, ele.kd)),
        LinhaComparacao("HS%", textoPct(eu.hs), textoPct(ele.hs), quemGanha(eu.hs, ele.hs)),
        LinhaComparacao("Vitórias", textoPct(eu.vitorias), textoPct(ele.vitorias), quemGanha(eu.vitorias, ele.vitorias)),
        LinhaComparacao(
            "Partidas na semana",
            eu.partidasSemana.toString(),
            ele.partidasSemana.toString(),
            quemGanha(eu.partidasSemana, ele.partidasSemana),
        ),
        LinhaComparacao("Agente favorito", agente(eu), agente(ele), Vencedor.Nenhum),
        LinhaComparacao("Mapa favorito", mapa(eu), mapa(ele), Vencedor.Nenhum),
    )
}

sealed interface EstadoGalera {
    data object Carregando : EstadoGalera
    data class Pronto(val membros: List<Membro>) : EstadoGalera
    data object Erro : EstadoGalera
}

/**
 * Lê o ranking da galera escolhida ([lerGalera]; null = a principal) uma vez por login, quando a aba Galera abre. Falha fica só
 * nesta aba (com "Tentar de novo"); 404 da chave chama [aoContaRemovida].
 */
class GaleraViewModel(
    private val fonte: FonteGrupo,
    private val lerChave: () -> String?,
    private val aoContaRemovida: () -> Unit,
    private val lerGalera: () -> String? = { null },
) : ViewModel() {
    private val _estado = MutableStateFlow<EstadoGalera>(EstadoGalera.Carregando)
    val estado: StateFlow<EstadoGalera> = _estado.asStateFlow()

    private var carregada: Pair<Int, String?>? = null
    private var lidaEm = 0L
    private var trabalho: Job? = null

    fun carregar(sessao: Int) {
        val pedida = sessao to lerGalera()
        if (pedida == carregada) return
        carregada = pedida
        recarregar()
    }

    /** Cancela e esquece o que foi lido (ex.: ao desconectar ou conta removida). */
    fun parar() {
        trabalho?.cancel()
        trabalho = null
        carregada = null
        _estado.value = EstadoGalera.Carregando
    }

    /** Partidas de um membro (120 dias, o máximo do painel: cabe o ato inteiro); null em qualquer falha. */
    suspend fun partidasDe(conta: String): List<PartidaMembro>? {
        val chave = lerChave() ?: return null
        return try {
            fonte.partidasMembro(chave, conta, 120, lerGalera())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** Ao voltar para a aba: vê quem entrou ou saiu sem apagar a tela, no máximo uma vez por minuto. */
    fun atualizar() {
        if (_estado.value is EstadoGalera.Pronto && System.currentTimeMillis() - lidaEm > 60_000) recarregar(silencioso = true)
    }

    fun recarregar(silencioso: Boolean = false) {
        trabalho?.cancel()
        if (!silencioso) _estado.value = EstadoGalera.Carregando
        trabalho = viewModelScope.launch {
            val chave = lerChave()
            lidaEm = System.currentTimeMillis()
            val novo = if (chave == null) EstadoGalera.Erro else try {
                fonte.grupo(chave, lerGalera())?.let { EstadoGalera.Pronto(it) } ?: EstadoGalera.Erro
            } catch (e: CancellationException) {
                throw e
            } catch (_: ContaNaoEncontrada) {
                aoContaRemovida()
                EstadoGalera.Erro
            } catch (_: Exception) {
                EstadoGalera.Erro
            }
            if (!silencioso || novo is EstadoGalera.Pronto) _estado.value = novo
        }
    }
}
