package br.lojavava.dados

import br.lojavava.loja.Item
import br.lojavava.painel.Estado
import kotlinx.serialization.json.JsonObject

/** Quem busca a loja na Riot ([br.lojavava.riot.RiotCliente]). */
interface FonteLoja {
    suspend fun buscarLoja(ssid: String): Pair<JsonObject, String>
}

/** Nomes e imagens dos itens ([br.lojavava.loja.Catalogo]). */
interface FonteCatalogo {
    suspend fun skins(): Map<String, Item>
    suspend fun acessorios(): Map<String, Item>
}

/** Estado da conta no painel ([br.lojavava.painel.PainelCliente]). */
interface FonteEstado {
    suspend fun estado(chave: String): Estado?
}

/** O que fica guardado no aparelho ([br.lojavava.dados.Guardado]). */
interface Cofre {
    var ssid: String?
    val chave: String?
    fun limpar()
}
