package br.lojavava.loja

/**
 * Acessório para a tela de inspeção. [tipo] em pt-BR ("Chaveiro", "Spray", "Card", "Título").
 * [imagens] são pares rótulo pt-BR → url, na ordem de exibição (card: "Em pé", "Deitado", "Pequeno").
 * [animacao] é o GIF do spray (`animationGif`); [texto] é o `titleText` do título.
 */
data class AcessorioDetalhe(
    val id: String,
    val tipo: String,
    val nome: String,
    val imagens: List<Pair<String, String>>,
    val animacao: String?,
    val texto: String?,
)
