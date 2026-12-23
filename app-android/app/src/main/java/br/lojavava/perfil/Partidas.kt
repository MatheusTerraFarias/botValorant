package br.lojavava.perfil

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Mapa do catálogo: nome, arte grande (`splash`, topo do placar) e faixa (`listViewIcon`, lista). */
data class MapaInfo(val nome: String, val splash: String?, val faixa: String?, val mini: MiniMapa? = null)

/** Agente do catálogo: nome, ícone (`displayIcon`), função pt-BR (`role.displayName`; null = sem função), corpo inteiro e as cores do cartaz (RRGGBBAA). */
data class AgenteInfo(val nome: String, val icone: String?, val classe: String? = null, val retrato: String? = null, val cores: List<String> = emptyList())

/** Uso de uma arma numa partida: abates com ela, rounds em que ela era a arma e quantos desses o seu time ganhou. */
data class UsoArma(val abates: Int, val rounds: Int, val roundsGanhos: Int)

/** Detalhe por partida (1.8): armas por uuid e puuids de aliados/adversários, tudo em minúsculas. */
data class ExtraPartida(val armas: Map<String, UsoArma>, val aliados: List<String>, val adversarios: List<String>)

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
    /** % de tiros na cabeça na partida; null = sem tiros registrados. */
    val hs: Int? = null,
    /** Nome da Riot (`gameName`/`tagLine`; "" = escondido) e puuid minúsculo, para [nomeJogador]. */
    val gameName: String = "",
    val tag: String = "",
    val puuid: String = "",
)

/** Nome a mostrar no placar: [nome] em destaque e [tag] ("#1234") fraca; tag vazia = sem ela. */
data class NomeJogador(val nome: String, val tag: String = "")

/**
 * Riot mandou `gameName` → ele + `#tag`; senão a sua linha → [meuNick]; senão puuid de membro
 * do bot → nick dele ([nicksBot], puuid minúsculo → nick); senão o agente. Nada de consultar nomes escondidos.
 */
fun nomeJogador(j: JogadorPartida?, meuNick: String?, nicksBot: Map<String, String>): NomeJogador = when {
    j == null -> NomeJogador("?")
    j.gameName.isNotBlank() -> NomeJogador(j.gameName, if (j.tag.isBlank()) "" else "#${j.tag}")
    j.voce && !meuNick.isNullOrBlank() -> NomeJogador(meuNick)
    nicksBot[j.puuid.lowercase()]?.isNotBlank() == true -> NomeJogador(nicksBot.getValue(j.puuid.lowercase()))
    else -> NomeJogador(j.agente)
}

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
    /** Fila da Riot (`queueID`, ex. "competitive"). */
    val fila: String = "",
    /** Seus tiros na cabeça e o total (cabeça+corpo+perna), para o HS médio ponderado. */
    val tirosCabeca: Int = 0,
    val tirosTotal: Int = 0,
    /** Seus tiros no corpo e nas pernas (só a partida lida no app; o servidor não guarda esse corte). */
    val tirosCorpo: Int = 0,
    val tirosPerna: Int = 0,
    /** Pontos de rank ganhos/perdidos (só competitivo); null = sem dado. */
    val rr: Int? = null,
    /** `mapId` em minúsculas e uuid do seu agente (minúsculo), para as estatísticas; "" = sem dado. */
    val mapaId: String = "",
    val agenteId: String = "",
    /** Rounds com vencedor, fim e abates; vazio = a Riot não mandou `roundResults`. */
    val detalhesRounds: List<RoundInfo> = emptyList(),
    /** Seu dano total; null = sem `roundResults` ou fora da partida. */
    val dano: Int? = null,
    /** `gameLengthMillis`; null = sem dado. */
    val duracaoMs: Long? = null,
    /** `seasonId` (ato) em minúsculas; null = sem dado. */
    val temporada: String? = null,
    /** Armas e aliados; null = fora da partida. */
    val extra: ExtraPartida? = null,
    /** Replay no mapa; null = modo sem rounds, mapa sem escala ou jogador fora da partida. */
    val replay: ReplayPartida? = null,
) {
    /** % de tiros na cabeça; null se não houve tiro. */
    val hs: Int? get() = hsPercentual(tirosCabeca, tirosTotal)
}

/** Um abate num round; [matador]/[vitima] null = jogador desconhecido no placar. */
data class AbateInfo(val matador: JogadorPartida?, val vitima: JogadorPartida?)

/**
 * Um round: [numero] (1..n), time vencedor ([vencedor] = `teamId`), [fim] já em pt-BR,
 * se a spike foi plantada/desarmada e os [abates] em ordem.
 */
data class RoundInfo(
    val numero: Int,
    val vencedor: String,
    val fim: String,
    val plantou: Boolean,
    val desarmou: Boolean,
    val abates: List<AbateInfo>,
    /** Se o seu time atacava; null = sem dado. */
    val atacando: Boolean? = null,
)

/** `roundResultCode` da Riot → texto pt-BR; vazio/desconhecido = "Tempo esgotado". */
fun fimDoRound(codigo: String?): String = when (codigo?.trim()?.lowercase()) {
    "elimination" -> "Eliminação"
    "bomb detonated", "detonate" -> "Spike explodiu"
    "bomb defused", "defuse" -> "Spike desarmada"
    "surrendered" -> "Rendição"
    else -> "Tempo esgotado"
}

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
/** puuids (minúsculos) dos jogadores sem `gameName` no detalhe da partida. */
fun semNome(json: JsonObject): List<String> =
    (json["players"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        .filter { it.texto("gameName").isNullOrBlank() }
        .mapNotNull { it.texto("subject")?.lowercase() }

/** Põe `gameName`/`tagLine` do name-service nos jogadores que vieram sem nome. */
fun comNomes(json: JsonObject, nomes: Map<String, Pair<String, String>>): JsonObject {
    if (nomes.isEmpty()) return json
    val players = (json["players"] as? JsonArray) ?: return json
    return JsonObject(json + ("players" to JsonArray(players.map { e ->
        val o = e as? JsonObject ?: return@map e
        val (nome, tag) = nomes[o.texto("subject")?.lowercase()] ?: return@map e
        if (!o.texto("gameName").isNullOrBlank() || nome.isBlank()) e
        else JsonObject(o + mapOf("gameName" to JsonPrimitive(nome), "tagLine" to JsonPrimitive(tag)))
    })))
}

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
    val fila = info?.let { (it["queueID"] as? JsonPrimitive)?.content } ?: ""
    val modo = nomeModo(fila)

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
    val tiros = tirosPorJogador(json)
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
            gameName = j.texto("gameName")?.trim().orEmpty(),
            tag = j.texto("tagLine")?.trim().orEmpty(),
            puuid = j.texto("subject")?.lowercase().orEmpty(),
            hs = tiros[j.texto("subject")?.lowercase()]?.let { (c, t) -> hsPercentual(c, t) },
        )
    }
    val porSubject = todos.mapIndexedNotNull { i, o -> o.texto("subject")?.lowercase()?.let { it to jogadores[i] } }.toMap()
    val meusTiros = jogador?.texto("subject")?.lowercase()?.let { tiros[it] }
    val corpoEPernas = jogador?.let { corpoEPernasDe(json, puuid) }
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
        fila = fila,
        tirosCabeca = meusTiros?.first ?: 0,
        tirosTotal = meusTiros?.second ?: 0,
        tirosCorpo = corpoEPernas?.first ?: 0,
        tirosPerna = corpoEPernas?.second ?: 0,
        mapaId = caminhoMapa.lowercase(),
        agenteId = jogador?.texto("characterId")?.lowercase() ?: "",
        detalhesRounds = parseRounds(json, porSubject, meuTimeId),
        dano = jogador?.let { danoDe(json, puuid) },
        duracaoMs = info?.let { (it["gameLengthMillis"] as? JsonPrimitive)?.content?.toLongOrNull() },
        temporada = info?.texto("seasonId")?.lowercase(),
        extra = jogador?.let { extraDe(json, puuid, meuTimeId, todos) },
        replay = infoMapa?.mini?.takeIf { meuTimeId != null && json.lista("roundResults").size > 1 }?.let { ReplayPartida(it.imagem, parseReplay(json, it)) },
    )
}

private fun JsonObject.lista(chave: String): List<JsonObject> = (this[chave] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

private fun JsonObject.eh(chave: String, puuid: String) = texto(chave)?.equals(puuid, ignoreCase = true) == true

/** Seus tiros (corpo, pernas) somando `roundResults[].playerStats[seu].damage[]`; null sem `roundResults`. */
private fun corpoEPernasDe(json: JsonObject, puuid: String): Pair<Int, Int>? {
    val rounds = json.lista("roundResults").ifEmpty { return null }
    var corpo = 0
    var perna = 0
    for (r in rounds) {
        for (st in r.lista("playerStats").filter { it.eh("subject", puuid) }) {
            for (d in st.lista("damage")) {
                corpo += d.inteiro("bodyshots") ?: 0
                perna += d.inteiro("legshots") ?: 0
            }
        }
    }
    return corpo to perna
}

/** Soma de `roundResults[].playerStats[seu].damage[].damage` (igual ao bot); null sem `roundResults`. */
private fun danoDe(json: JsonObject, puuid: String): Int? {
    val rounds = json.lista("roundResults").ifEmpty { return null }
    return rounds.sumOf { r ->
        r.lista("playerStats").filter { it.eh("subject", puuid) }.sumOf { st -> st.lista("damage").sumOf { it.inteiro("damage") ?: 0 } }
    }
}

/**
 * Igual ao `parse_extra` do bot: abates por `finishingDamage.damageItem` (só `damageType` "Weapon"),
 * rounds pela `economy.weapon` e roundsGanhos quando o seu time venceu o round.
 */
private fun extraDe(json: JsonObject, puuid: String, meuTime: String?, todos: List<JsonObject>): ExtraPartida {
    val armas = mutableMapOf<String, UsoArma>()
    fun somar(uuid: String, abates: Int = 0, rounds: Int = 0, ganhos: Int = 0) {
        val u = armas[uuid.lowercase()] ?: UsoArma(0, 0, 0)
        armas[uuid.lowercase()] = UsoArma(u.abates + abates, u.rounds + rounds, u.roundsGanhos + ganhos)
    }
    val rounds = json.lista("roundResults")
    for (r in rounds) {
        for (st in r.lista("playerStats")) {
            val arma = st.obj("economy")?.texto("weapon")
            if (st.eh("subject", puuid) && !arma.isNullOrBlank()) {
                somar(arma, rounds = 1, ganhos = if (meuTime != null && r.texto("winningTeam") == meuTime) 1 else 0)
            }
        }
    }
    val abates = (json["kills"] as? JsonArray)?.mapNotNull { it as? JsonObject }
        ?: rounds.flatMap { r -> r.lista("playerStats").flatMap { it.lista("kills") } }
    for (k in abates) {
        val fim = k.obj("finishingDamage") ?: continue
        val item = fim.texto("damageItem")
        if (k.eh("killer", puuid) && fim.texto("damageType") == "Weapon" && !item.isNullOrBlank()) somar(item, abates = 1)
    }
    val outros = todos.filter { !it.eh("subject", puuid) }.mapNotNull { o -> o.texto("subject")?.lowercase()?.let { it to o.texto("teamId") } }
    return ExtraPartida(
        armas = armas,
        aliados = outros.filter { meuTime != null && it.second == meuTime }.map { it.first },
        adversarios = outros.filter { meuTime == null || it.second != meuTime }.map { it.first },
    )
}

/** Abates de [json]: `kills[]` da raiz ou, sem ele, os de `roundResults[].playerStats[].kills[]`. */
private fun parseRounds(json: JsonObject, jogadores: Map<String, JogadorPartida>, meuTime: String?): List<RoundInfo> {
    val resultados = (json["roundResults"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    if (resultados.isEmpty()) return emptyList()
    fun abate(o: JsonObject) = AbateInfo(
        matador = o.texto("killer")?.lowercase()?.let { jogadores[it] },
        vitima = o.texto("victim")?.lowercase()?.let { jogadores[it] },
    )
    fun tempo(o: JsonObject) = o.inteiro("timeSinceRoundStartMillis") ?: 0
    val raiz = (json["kills"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    return resultados.mapIndexed { i, r ->
        val num = r.inteiro("roundNum") ?: i
        val kills = if (raiz.isNotEmpty()) {
            raiz.filter { it.inteiro("round") == num }
        } else {
            (r["playerStats"] as? JsonArray).orEmpty().flatMap { st ->
                ((st as? JsonObject)?.get("kills") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            }
        }
        RoundInfo(
            numero = i + 1,
            vencedor = r.texto("winningTeam") ?: "",
            fim = fimDoRound(r.texto("roundResultCode")),
            plantou = !r.texto("bombPlanter").isNullOrBlank(),
            desarmou = !r.texto("bombDefuser").isNullOrBlank(),
            abates = kills.sortedBy(::tempo).map(::abate),
            atacando = r.texto("winningTeamRole")?.let { (it == "Attacker") == (r.texto("winningTeam") == meuTime) },
        )
    }
}

/** round(100 · cabeça / total); null se não houve tiro. */
fun hsPercentual(cabeca: Int, total: Int): Int? =
    if (total <= 0) null else Math.round(100.0 * cabeca / total).toInt()

/** HS médio das partidas carregadas, ponderado pelos tiros; null se nenhuma tem dado. */
fun hsMedio(partidas: List<Partida?>): Int? {
    val ps = partidas.filterNotNull()
    return hsPercentual(ps.sumOf { it.tirosCabeca }, ps.sumOf { it.tirosTotal })
}

/**
 * `mmr/v1/players/{puuid}/competitiveupdates` → `MatchID` (minúsculo) → `RankedRatingEarned`.
 * Partida sem id ou sem RR fica de fora.
 */
fun parseRr(json: JsonObject): Map<String, Int> =
    (json["Matches"] as? JsonArray).orEmpty().mapNotNull { m ->
        val o = m as? JsonObject ?: return@mapNotNull null
        val id = o.texto("MatchID")?.lowercase() ?: return@mapNotNull null
        val rr = o.inteiro("RankedRatingEarned") ?: return@mapNotNull null
        id to rr
    }.toMap()

/** Põe o RR da partida [id] em [p], só se ela for competitiva. */
fun comRr(p: Partida, id: String, rr: Map<String, Int>): Partida =
    if (!p.fila.equals("competitive", ignoreCase = true)) p else p.copy(rr = rr[id.lowercase()])

/** "+18 RR", "−15 RR" (sinal de menos de verdade), "0 RR". */
fun textoRr(rr: Int): String = when {
    rr > 0 -> "+$rr RR"
    rr < 0 -> "−${-rr} RR"
    else -> "0 RR"
}

/** Tiros (cabeça, total) por `subject` em minúsculas, somando `damage[]` de todas as rodadas. */
private fun tirosPorJogador(json: JsonObject): Map<String, Pair<Int, Int>> {
    val soma = mutableMapOf<String, Pair<Int, Int>>()
    for (rodada in (json["roundResults"] as? JsonArray).orEmpty()) {
        val stats = ((rodada as? JsonObject)?.get("playerStats") as? JsonArray).orEmpty()
        for (st in stats) {
            val o = st as? JsonObject ?: continue
            val quem = o.texto("subject")?.lowercase() ?: continue
            var cabeca = 0
            var total = 0
            for (d in (o["damage"] as? JsonArray).orEmpty()) {
                val dano = d as? JsonObject ?: continue
                val h = dano.inteiro("headshots") ?: 0
                cabeca += h
                total += h + (dano.inteiro("bodyshots") ?: 0) + (dano.inteiro("legshots") ?: 0)
            }
            val (c0, t0) = soma[quem] ?: (0 to 0)
            soma[quem] = (c0 + cabeca) to (t0 + total)
        }
    }
    return soma
}
