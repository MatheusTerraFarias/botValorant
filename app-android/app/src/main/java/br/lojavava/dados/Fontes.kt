package br.lojavava.dados

import br.lojavava.historico.DiaHistorico
import br.lojavava.loja.Item
import br.lojavava.loja.SkinDetalhe
import br.lojavava.painel.Estado
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.MapaInfo
import br.lojavava.perfil.Tier
import br.lojavava.riot.SessaoRiot
import kotlinx.serialization.json.JsonObject

/** Quem busca a loja na Riot ([br.lojavava.riot.RiotCliente]). */
interface FonteLoja {
    suspend fun buscarLoja(ssid: String): Pair<JsonObject, String>
}

/**
 * Riot com sessão: [abrirSessao] faz o login uma vez e as chamadas seguintes
 * reaproveitam o token. [buscarLoja] (uma tacada só) continua para o worker.
 */
interface FonteRiot : FonteLoja {
    /** Lança [br.lojavava.riot.CookieExpirado] se o ssid não vale mais. */
    suspend fun abrirSessao(ssid: String): SessaoRiot

    suspend fun loja(s: SessaoRiot): JsonObject

    suspend fun carteira(s: SessaoRiot): JsonObject

    /** GET em `pd.na.a.pvp.net/$caminho` com os cabeçalhos da sessão. */
    suspend fun get(s: SessaoRiot, caminho: String): JsonObject

    /** name-service: puuid (minúsculo) → (gameName, tagLine). Vazio se a fonte não souber. */
    suspend fun nomes(s: SessaoRiot, puuids: List<String>): Map<String, Pair<String, String>> = emptyMap()

    override suspend fun buscarLoja(ssid: String): Pair<JsonObject, String> {
        val s = abrirSessao(ssid)
        return loja(s) to s.ssid
    }
}

/** Nomes e imagens dos itens ([br.lojavava.loja.Catalogo]). */
interface FonteCatalogo {
    suspend fun skins(): Map<String, Item>
    suspend fun acessorios(): Map<String, Item>

    /** Níveis e cores das skins, pela chave do nível 1 ([br.lojavava.loja.SkinDetalhe]). */
    suspend fun detalhes(): Map<String, SkinDetalhe>

    /** Armas por uuid (minúsculo), com categoria pt-BR, imagem e skin padrão. */
    suspend fun armas(): Map<String, br.lojavava.loja.ArmaCatalogo>

    /** Detalhe de um acessório (chaveiro, spray, card ou título) pelo uuid; null se não achar. */
    suspend fun acessorioDetalhe(id: String): br.lojavava.loja.AcessorioDetalhe? = null

    /** uuid do tier de conteúdo (minúsculo) → `devName`, ícone e cor (raridade das skins). */
    suspend fun tiersConteudo(): Map<String, br.lojavava.loja.TierConteudo> = emptyMap()
}

/** Temas e pacotes (bundles) da valorant-api, para agrupar os desejos ([br.lojavava.loja.Catalogo]). */
interface FontePacotes {
    /** uuid do tema em minúsculas → nome pt-BR. */
    suspend fun temas(): Map<String, String>

    /** Nome do pacote → imagem (pode faltar). */
    suspend fun bundles(): Map<String, String?>

    /**
     * uuids (minúsculos) dos níveis de skin que são prêmio de contrato (passe de batalha,
     * de evento, de agente): não voltam à loja, então ficam fora dos pacotes.
     */
    suspend fun niveisDePasse(): Set<String>
}

/** Preço estimado das skins ([br.lojavava.loja.Catalogo]). */
interface FontePrecos {
    /** uuid (minúsculo) do nível 1 → VP estimado pelo tier de conteúdo; skin sem tier fica de fora. */
    suspend fun precos(): Map<String, Int>
}

/** Arte pequena dos cards de jogador ([br.lojavava.loja.Catalogo]). */
interface FonteCards {
    /** uuid do card em minúsculas → `smallArt`. */
    suspend fun cards(): Map<String, String>
}

/** O que a aba Perfil precisa do catálogo ([br.lojavava.loja.Catalogo]), em pt-BR. */
interface FonteCatalogoPerfil {
    /** Número do tier → nome e ícone (episódio mais novo). */
    suspend fun tiers(): Map<Int, Tier>

    /** `mapUrl` em minúsculas → nome e artes do mapa. */
    suspend fun mapas(): Map<String, MapaInfo>

    /** uuid do agente em minúsculas → nome e ícone. */
    suspend fun agentes(): Map<String, AgenteInfo>

    /** uuid (minúsculas) do ato em andamento; null se nenhum. */
    suspend fun temporadaAtual(): String?

    /** uuid do ato (minúsculo) → nome ("E9 · Ato 3") e datas. */
    suspend fun atos(): Map<String, br.lojavava.loja.Ato> = emptyMap()

    /** Contratos de agente (maestria) pelo uuid do contrato em minúsculas. */
    suspend fun contratosAgente(): Map<String, br.lojavava.perfil.ContratoAgente> = emptyMap()
}

/** Estado da conta no painel ([br.lojavava.painel.PainelCliente]). */
interface FonteEstado {
    suspend fun estado(chave: String): Estado?
}

/** Lojas guardadas pelo bot ([br.lojavava.painel.PainelCliente]). */
interface FonteHistorico {
    /** Dias mais novos primeiro; null em falha. Lança [br.lojavava.painel.ContaNaoEncontrada] no 404. */
    suspend fun historico(chave: String): List<DiaHistorico>?
}

/** Ranking e partidas da galera do bot ([br.lojavava.painel.PainelCliente]). */
interface FonteGrupo {
    /** Membros da [galera] (null = a principal) ordenados por elo; null em falha. Lança [br.lojavava.painel.ContaNaoEncontrada] no 404. */
    suspend fun grupo(chave: String, galera: String? = null): List<br.lojavava.galera.Membro>?

    /** Partidas de [conta] nos últimos [dias] (1–120); null em qualquer falha (404 incluso: pode ser só o membro inativo). */
    suspend fun partidasMembro(chave: String, conta: String, dias: Int = 30, galera: String? = null): List<br.lojavava.galera.PartidaMembro>?
}

/** O que fica guardado no aparelho ([br.lojavava.dados.Guardado]). */
interface Cofre {
    var ssid: String?
    val chave: String?
    fun limpar()
}
