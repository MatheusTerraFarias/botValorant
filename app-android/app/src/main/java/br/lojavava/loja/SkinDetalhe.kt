package br.lojavava.loja

/** Um nível ou uma cor (chroma) da skin. [video] é o `streamedVideo` da valorant-api. */
data class Variacao(val nome: String, val imagem: String?, val video: String?)

/**
 * Skin com níveis e cores. [nivel1] é o uuid (minúsculo) do nível 1 — o mesmo id
 * que a loja usa. [arma] é o nome da arma em pt-BR (ex.: "Vandal").
 * [outrosNiveis] são os uuids (minúsculos) dos níveis 2 em diante, que também
 * aparecem na coleção quando a skin foi melhorada.
 * [skinId] é o uuid da skin (o `SkinID` do loadout), [armaId] o uuid da arma e
 * [coresIds] os uuids das cores na mesma ordem de [cores] (o `ChromaID` do loadout).
 * [tema] é o `themeUuid` (minúsculo) da skin; "" se não vier.
 * [tierConteudo] é o `contentTierUuid` (minúsculo) da skin; "" se não vier (skins padrão).
 */
data class SkinDetalhe(
    val nivel1: String,
    val nome: String,
    val imagem: String?,
    val niveis: List<Variacao>,
    val cores: List<Variacao>,
    val arma: String,
    val outrosNiveis: List<String> = emptyList(),
    val skinId: String = "",
    val armaId: String = "",
    val coresIds: List<String> = emptyList(),
    val tema: String = "",
    val tierConteudo: String = "",
)

/**
 * Uma arma do catálogo: [categoria] já em pt-BR ("Rifles"...), [imagem] é o
 * `displayIcon` da arma e [skinPadrao] o uuid (minúsculo) da skin padrão.
 */
data class ArmaCatalogo(
    val armaId: String,
    val nome: String,
    val categoria: String,
    val imagem: String?,
    val skinPadrao: String?,
)

/** Ordem das categorias como no jogo. */
val ORDEM_CATEGORIAS = listOf("Rifles", "SMGs", "Escopetas", "Pesadas", "Snipers", "Pistolas", "Corpo a corpo")

const val CATEGORIA_OUTRAS = "Outras"

/** `EEquippableCategory::Rifle` → "Rifles"; desconhecida → [CATEGORIA_OUTRAS]. */
fun categoriaArma(categoria: String?): String = when (categoria?.substringAfterLast("::")?.lowercase()) {
    "rifle" -> "Rifles"
    "smg" -> "SMGs"
    "shotgun" -> "Escopetas"
    "heavy" -> "Pesadas"
    "sniper" -> "Snipers"
    "sidearm" -> "Pistolas"
    "melee" -> "Corpo a corpo"
    else -> CATEGORIA_OUTRAS
}
