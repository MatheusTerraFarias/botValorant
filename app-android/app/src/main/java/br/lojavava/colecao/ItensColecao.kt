package br.lojavava.colecao

import br.lojavava.desejos.normalizar
import br.lojavava.loja.Item

/** Tipos de item (entitlement) da Coleção além das skins: o `ItemTypeID` da Riot e como aparecem no app. */
enum class TipoItem(val id: String, val rotulo: String, val plural: String) {
    Chaveiro("dd3bf334-87f3-40bd-b043-682a57a8dc3a", "Chaveiro", "chaveiros"),
    Card("3f296c07-64c3-494c-923b-fe692a4fa1bd", "Card", "cards"),
    Titulo("de7caa6b-adf7-4588-bbd1-143831e786c6", "Título", "títulos"),
}

/**
 * Os itens que a pessoa tem de um tipo: ids do entitlement cruzados com o catálogo (uuid → nome e imagem),
 * por nome (sem acento) e sem repetir. Item sem nome no catálogo fica de fora; [termo] filtra pelo nome (sem acento/maiúscula).
 */
fun itensDoTipo(ids: Set<String>, catalogo: Map<String, Item>, termo: String = ""): List<Pair<String, Item>> {
    val t = normalizar(termo)
    return ids.map { it.lowercase() }.toSortedSet()
        .mapNotNull { id -> catalogo[id]?.takeIf { it.nome.isNotBlank() }?.let { id to it } }
        .filter { t.isBlank() || normalizar(it.second.nome).contains(t) }
        .sortedBy { normalizar(it.second.nome) }
}
