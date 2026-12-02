package br.lojavava.riot

/**
 * Login aberto na Riot, reaproveitado por loja, carteira e as outras telas.
 * [ssid] é o cookie já renovado. Nunca logar: tudo aqui é sensível.
 */
data class SessaoRiot(
    val token: String,
    val entitlements: String,
    val puuid: String,
    val versao: String,
    val ssid: String,
    /** Nick do jogo (`acct.game_name`, sem #tag); null se a Riot não mandou. */
    val nick: String? = null,
) {
    override fun toString(): String = "SessaoRiot(puuid=$puuid, versao=$versao)"
}
