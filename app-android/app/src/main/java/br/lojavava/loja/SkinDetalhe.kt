package br.lojavava.loja

/** Um nível ou uma cor (chroma) da skin. [video] é o `streamedVideo` da valorant-api. */
data class Variacao(val nome: String, val imagem: String?, val video: String?)

/**
 * Skin com níveis e cores. [nivel1] é o uuid (minúsculo) do nível 1 — o mesmo id
 * que a loja usa. [arma] é o nome da arma em pt-BR (ex.: "Vandal").
 * [outrosNiveis] são os uuids (minúsculos) dos níveis 2 em diante, que também
 * aparecem na coleção quando a skin foi melhorada.
 */
data class SkinDetalhe(
    val nivel1: String,
    val nome: String,
    val imagem: String?,
    val niveis: List<Variacao>,
    val cores: List<Variacao>,
    val arma: String,
    val outrosNiveis: List<String> = emptyList(),
)
