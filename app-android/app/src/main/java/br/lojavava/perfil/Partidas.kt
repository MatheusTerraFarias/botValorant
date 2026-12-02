package br.lojavava.perfil

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** Uma partida do histórico, do ponto de vista do jogador. [venceu] null = sem resultado. */
data class Partida(
    val mapa: String,
    val agente: String,
    val modo: String,
    val venceu: Boolean?,
    val k: Int,
    val d: Int,
    val a: Int,
    val placar: String,
)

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
 * vazio quando nenhum time ganhou rodada (Mata-mata, Escalada).
 */
fun parsePartida(json: JsonObject, puuid: String, mapas: Map<String, String>, agentes: Map<String, String>): Partida {
    val info = json.obj("matchInfo")
    val caminhoMapa = info?.texto("mapId") ?: ""
    val mapa = mapas[caminhoMapa.lowercase()]
        ?: caminhoMapa.substringAfterLast('/').ifEmpty { "Mapa" }
    val modo = nomeModo(info?.let { (it["queueID"] as? JsonPrimitive)?.content } ?: "")

    val jogador = (json["players"] as? JsonArray).orEmpty()
        .mapNotNull { it as? JsonObject }
        .firstOrNull { it.texto("subject")?.equals(puuid, ignoreCase = true) == true }
    val agente = when {
        jogador == null -> "—"
        else -> jogador.texto("characterId")?.lowercase()?.let { agentes[it] } ?: "Agente"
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
    return Partida(
        mapa = mapa,
        agente = agente,
        modo = modo,
        venceu = venceu,
        k = stats?.inteiro("kills") ?: 0,
        d = stats?.inteiro("deaths") ?: 0,
        a = stats?.inteiro("assists") ?: 0,
        placar = placar,
    )
}
