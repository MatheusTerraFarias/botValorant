package br.lojavava.perfil

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** Desenho do mapa visto de cima e a escala que leva a posição do jogo para ele. */
data class MiniMapa(val imagem: String, val xm: Double, val ym: Double, val xs: Double, val ys: Double)

/** Posição no desenho do mapa, de 0 a 1. */
data class Ponto(val x: Float, val y: Float)

enum class TipoMomento { Abate, Plantou, Desarmou }

/** Um acontecimento do round; [com] = o que matou quando não há [arma], ou o local do plantio. [vivos] = puuid → posição. */
data class Momento(
    val ms: Int,
    val tipo: TipoMomento,
    val quem: String?,
    val vitima: String?,
    val arma: String?,
    val com: String,
    val onde: Ponto,
    val vivos: Map<String, Ponto>,
)

data class ReplayPartida(val imagem: String, val rounds: List<List<Momento>>)

/** O que aparece no mapa num momento. */
data class Cena(val vivos: Map<String, Ponto>, val mortos: Map<String, Ponto>, val spike: Ponto?)

private val COM = mapOf("Ability" to "Habilidade", "Bomb" to "Spike", "Fall" to "Queda", "Melee" to "Faca")

private fun JsonObject.objetos(chave: String): List<JsonObject> = (this[chave] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

private fun JsonObject.numero(chave: String): Double? = (this[chave] as? JsonPrimitive)?.doubleOrNull

/** Escala de um item de `maps`; null = mapa sem desenho ou sem escala (treino, duelos, Mata-mata em equipe). */
fun miniMapaDe(m: JsonObject): MiniMapa? {
    val imagem = m.texto("displayIcon") ?: return null
    val xm = m.numero("xMultiplier")?.takeIf { it != 0.0 } ?: return null
    val ym = m.numero("yMultiplier")?.takeIf { it != 0.0 } ?: return null
    return MiniMapa(imagem, xm, ym, m.numero("xScalarToAdd") ?: 0.0, m.numero("yScalarToAdd") ?: 0.0)
}

/** Os momentos de cada round, em ordem; só entra o que a Riot mandou com posição. */
fun parseReplay(json: JsonObject, m: MiniMapa): List<List<Momento>> {
    fun ponto(o: JsonObject?): Ponto? {
        val x = o?.numero("x") ?: return null
        val y = o.numero("y") ?: return null
        return Ponto((y * m.xm + m.xs).toFloat(), (x * m.ym + m.ys).toFloat()) // eixos trocados no jogo
    }
    fun vivos(o: JsonObject, chave: String) = o.objetos(chave).mapNotNull { p ->
        val onde = ponto(p.obj("location")) ?: return@mapNotNull null
        p.texto("subject")?.lowercase()?.let { it to onde }
    }.toMap()
    val raiz = json.objetos("kills")
    return json.objetos("roundResults").mapIndexed { i, r ->
        val n = r.inteiro("roundNum") ?: i
        val abates = if (raiz.isNotEmpty()) raiz.filter { it.inteiro("round") == n } else r.objetos("playerStats").flatMap { it.objetos("kills") }
        val saida = abates.mapNotNull { k ->
            val onde = ponto(k.obj("victimLocation")) ?: return@mapNotNull null
            val vitima = k.texto("victim")?.lowercase() ?: return@mapNotNull null
            val fim = k.obj("finishingDamage")
            val tipo = fim?.texto("damageType")
            val arma = if (tipo == "Weapon") fim.texto("damageItem")?.lowercase() else null
            Momento(
                ms = k.inteiro("roundTime") ?: 0,
                tipo = TipoMomento.Abate,
                quem = k.texto("killer")?.lowercase()?.takeIf { it != vitima },
                vitima = vitima,
                arma = arma,
                com = if (arma != null) "" else COM[tipo].orEmpty(),
                onde = onde,
                vivos = vivos(k, "playerLocations"),
            )
        }.toMutableList()
        fun acao(tipo: TipoMomento, autor: String, chave: String, com: String) {
            val quem = r.texto(autor)?.lowercase() ?: return
            val onde = ponto(r.obj("${chave}Location")) ?: return
            saida += Momento(r.inteiro("${chave}RoundTime") ?: 0, tipo, quem, null, null, com, onde, vivos(r, "${chave}PlayerLocations"))
        }
        acao(TipoMomento.Plantou, "bombPlanter", "plant", r.texto("plantSite").orEmpty())
        acao(TipoMomento.Desarmou, "bombDefuser", "defuse", "")
        saida.sortedBy { it.ms }
    }
}

/** A cena do momento [i]: quem morreu fica marcado até reaparecer vivo (Sage). */
fun cena(momentos: List<Momento>, i: Int): Cena {
    val ate = momentos.take(i + 1)
    val vivos = ate.lastOrNull { it.tipo == TipoMomento.Abate || it.vivos.isNotEmpty() }?.vivos.orEmpty()
    val mortos = ate.mapNotNull { m -> m.vitima?.let { it to m.onde } }.toMap() - vivos.keys
    return Cena(vivos, mortos, ate.firstOrNull { it.tipo == TipoMomento.Plantou }?.onde)
}

/** Tempo do round em ms → "1:30". */
fun relogio(ms: Int): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)
