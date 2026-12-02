package br.lojavava.loja

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Moeda Radianita. */
const val RADIANITA = "e59aa87c-4cbf-517a-5983-6e81511be9b7"

data class Carteira(val vp: Int, val radianita: Int, val kc: Int)

/** Lê `store/v1/wallet` (`Balances`); moeda ausente vale 0. */
fun parseCarteira(json: JsonObject): Carteira {
    val saldos = json["Balances"]?.takeUnless { it is JsonNull }?.jsonObject ?: JsonObject(emptyMap())
    fun moeda(id: String): Int =
        saldos[id]?.takeUnless { it is JsonNull }?.jsonPrimitive?.intOrNull ?: 0
    return Carteira(vp = moeda(VP), radianita = moeda(RADIANITA), kc = moeda(KC))
}

/** Quantas skins cabem no saldo, comprando das mais baratas para as mais caras. */
fun quantasCabem(vp: Int, precos: List<Int>): Int {
    var resta = vp
    var n = 0
    for (p in precos.sorted()) {
        if (p > resta) break
        resta -= p
        n++
    }
    return n
}
