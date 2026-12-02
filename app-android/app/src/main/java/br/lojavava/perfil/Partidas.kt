package br.lojavava.perfil

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Mapa do catálogo: nome, arte grande (`splash`, topo do placar) e faixa (`listViewIcon`, lista). */
data class MapaInfo(val nome: String, val splash: String?, val faixa: String?)

/** Agente do catálogo: nome e ícone (`displayIcon`). */
data class AgenteInfo(val nome: String, val icone: String?)

/** Um jogador no placar. [nick] = `gameName` ou, sem ele, o nome do agente. [acs] = score / rounds. */
data class JogadorPartida(
    val nick: String,
    val agente: String,
    val agenteIcone: String?,
    val k: Int,
    val d: Int,
    val a: Int,
    val acs: Int,
    val time: String,
    val voce: Boolean,
)

/**
 * Uma partida do histórico, do ponto de vista do jogador. [venceu] null = sem resultado.
 * [inicio] em ms (null = sem horário); [meuTime] null = jogador fora da partida.
 */
data class Partida(
    val mapa: String,
    val agente: String,
    val modo: String,
    val venceu: Boolean?,
    val k: Int,
    val d: Int,
    val a: Int,
    val placar: String,
    val id: String = "",
    val mapaSplash: String? = null,
    val mapaFaixa: String? = null,
    val jogadores: List<JogadorPartida> = emptyList(),
    val meuTime: String? = null,
    val rounds: Int = 0,
    val inicio: Long? = null,
)

/** Um bloco do placar: título ("Seu time", "Time inimigo", "Jogadores"…) e jogadores por ACS. */
data class GrupoPartida(val titulo: String, val jogadores: List<JogadorPartida>)

/**
 * Times do placar, cada um ordenado por ACS (maior primeiro). Com exatamente dois times, o seu
 * vem primeiro ("Seu time" / "Time inimigo"); sem você na partida, "Time azul"/"Time vermelho".
 * Qualquer outra coisa (Mata-mata: um time por jogador; sem times; todos no mesmo) → "Jogadores".
 */
fun gruposPartida(p: Partida): List<GrupoPartida> {
    val porAcs = p.jogadores.sortedByDescending { it.acs }
    val times = porAcs.groupBy { it.time }
    if (times.size != 2) return listOf(GrupoPartida("Jogadores", porAcs))
    val ordem = times.keys.sortedBy { if (it == p.meuTime) 0 else 1 }
    val meuNaPartida = p.meuTime in times
    return ordem.map { t ->
        val titulo = when {
            meuNaPartida && t == p.meuTime -> "Seu time"
            meuNaPartida -> "Time inimigo"
            t.equals("Blue", ignoreCase = true) -> "Time azul"
            t.equals("Red", ignoreCase = true) -> "Time vermelho"
            else -> "Time $t"
        }
        GrupoPartida(titulo, times.getValue(t))
    }
}

private val HORARIO = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.of("America/Sao_Paulo"))

/** Início da partida em ms → "dd/MM HH:mm" no horário de Brasília. */
fun horarioPartida(millis: Long): String = HORARIO.format(Instant.ofEpochMilli(millis))

/** Fila da Riot → nome do modo em pt-BR. */
private val MODOS = mapOf(
    "competitive" to "Competitivo",
    "unrated" to "Sem classificação",
    "swiftplay" to "Frenético",
    "spikerush" to "Disputa da Spike",
    "deathmatch" to "Mata-mata",
    "ggteam" to "Escalada",
    "hurm" to "Mata-mata em equipe",
    "" to "Personalizado",
)

fun nomeModo(fila: String): String = MODOS[fila.lowercase()] ?: fila

/** `match-history/v1/history/{puuid}` → ids das partidas, mais novas primeiro. */
fun parseHistorico(json: JsonObject): List<String> =
    (json["History"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.texto("MatchID") }

/**
 * `match-details/v1/matches/{id}` → [Partida]. Mapa por `mapUrl` ([mapas], chaves em minúsculas;
 * sem catálogo usa o fim do caminho), agente por uuid ([agentes]). Jogador fora da partida
 * → sem resultado e K/D/A zerados. Placar = rodadas do time do jogador primeiro;
 * vazio quando nenhum time ganhou rodada (Mata-mata, Escalada). Rounds jogados = maior
 * `roundsPlayed` dos times ou, sem isso, o tamanho de `roundResults`.
 */
fun parsePartida(
    json: JsonObject,
    puuid: String,
    mapas: Map<String, MapaInfo>,
    agentes: Map<String, AgenteInfo>,
): Partida {
    val info = json.obj("matchInfo")
    val caminhoMapa = info?.texto("mapId") ?: ""
    val infoMapa = mapas[caminhoMapa.lowercase()]
    val mapa = infoMapa?.nome?.takeIf { it.isNotEmpty() }
        ?: caminhoMapa.substringAfterLast('/').ifEmpty { "Mapa" }
    val modo = nomeModo(info?.let { (it["queueID"] as? JsonPrimitive)?.content } ?: "")

    val todos = (json["players"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    val jogador = todos.firstOrNull { it.texto("subject")?.equals(puuid, ignoreCase = true) == true }
    val agente = when {
        jogador == null -> "—"
        else -> jogador.texto("characterId")?.lowercase()?.let { agentes[it]?.nome } ?: "Agente"
    }
    val stats = jogador?.obj("stats")

    val times = (json["teams"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    val meuTimeId = jogador?.texto("teamId")
    val meuTime = times.firstOrNull { meuTimeId != null && it.texto("teamId") == meuTimeId }
    val venceu = meuTime?.let { (it["won"] as? JsonPrimitive)?.booleanOrNull }
    // Mata-mata/Escalada não têm rodadas (todo time com roundsWon 0): sem placar, nada de "0–0".
    val temRodadas = times.any { (it.inteiro("roundsWon") ?: 0) > 0 }
    val placar = if (meuTime == null || !temRodadas) {
        ""
    } else {
        val meus = meuTime.inteiro("roundsWon") ?: 0
        val deles = times.filter { it !== meuTime }.mapNotNull { it.inteiro("roundsWon") }.maxOrNull()
        if (deles == null) "$meus" else "$meus–$deles"
    }
    val rounds = times.mapNotNull { it.inteiro("roundsPlayed") }.maxOrNull()?.takeIf { it > 0 }
        ?: (json["roundResults"] as? JsonArray)?.size
        ?: 0
    val jogadores = todos.map { j ->
        val ag = j.texto("characterId")?.lowercase()?.let { agentes[it] }
        val nomeAgente = ag?.nome?.takeIf { it.isNotEmpty() } ?: "Agente"
        val st = j.obj("stats")
        JogadorPartida(
            nick = j.texto("gameName")?.takeIf { it.isNotBlank() } ?: nomeAgente,
            agente = nomeAgente,
            agenteIcone = ag?.icone,
            k = st?.inteiro("kills") ?: 0,
            d = st?.inteiro("deaths") ?: 0,
            a = st?.inteiro("assists") ?: 0,
            acs = (st?.inteiro("score") ?: 0) / maxOf(rounds, 1),
            time = j.texto("teamId") ?: "",
            voce = j === jogador,
        )
    }
    return Partida(
        mapa = mapa,
        agente = agente,
        modo = modo,
        venceu = venceu,
        k = stats?.inteiro("kills") ?: 0,
        d = stats?.inteiro("deaths") ?: 0,
        a = stats?.inteiro("assists") ?: 0,
        placar = placar,
        id = info?.texto("matchId") ?: "",
        mapaSplash = infoMapa?.splash,
        mapaFaixa = infoMapa?.faixa,
        jogadores = jogadores,
        meuTime = meuTimeId,
        rounds = rounds,
        inicio = info?.let { (it["gameStartMillis"] as? JsonPrimitive)?.content?.toLongOrNull() },
    )
}
