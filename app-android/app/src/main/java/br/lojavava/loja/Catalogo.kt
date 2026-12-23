package br.lojavava.loja

import br.lojavava.dados.FonteCards
import br.lojavava.dados.FonteCatalogo
import br.lojavava.dados.FonteCatalogoPerfil
import br.lojavava.dados.FontePacotes
import br.lojavava.dados.FontePrecos
import br.lojavava.perfil.AgenteInfo
import br.lojavava.perfil.ContratoAgente
import br.lojavava.perfil.parseContratosAgente
import br.lojavava.perfil.MapaInfo
import br.lojavava.perfil.Tier
import br.lojavava.perfil.nomeTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.format.DateTimeParseException

data class Item(val nome: String, val imagem: String?, val imagemVertical: String? = null)

/** Um ato de `seasons`: [nome] já com o episódio ("E9 · Ato 3"); datas em ms (null = sem dado). */
data class Ato(val nome: String, val inicio: Long?, val fim: Long?)

/** Tier de conteúdo (raridade) de `contenttiers`; [cor] = `highlightColor` como vem (RRGGBBAA). */
data class TierConteudo(val devName: String, val icone: String?, val cor: String?)

private val EPISODIO = Regex("""(?i)^\s*epis[oóÓ]dio\s*(\d+)\s*$""")
private val ATO = Regex("""(?i)^\s*ato\s+([ivx]+|\d+)\s*$""")
private val ROMANOS = mapOf("i" to 1, "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6)

/** "EPISÓDIO 9" + "ATO III" → "E9 · Ato 3"; nomes fora desse padrão ficam como vêm. */
fun nomeAto(episodio: String?, ato: String): String {
    val a = ATO.find(ato)?.groupValues?.get(1)?.let { n -> "Ato " + (n.toIntOrNull() ?: ROMANOS[n.lowercase()] ?: n) } ?: ato.trim()
    val e = episodio?.let { EPISODIO.find(it)?.groupValues?.get(1)?.let { n -> "E$n" } ?: it.trim() }
    return if (e.isNullOrEmpty()) a else "$e · $a"
}

/**
 * Nomes e imagens (pt-BR) de skins e acessórios, vindos de valorant-api.com
 * (mesmos endpoints/campos de `valorant_bot/skins.py`). Cada resposta fica
 * em arquivo por 24h; se a rede falhar, usa o arquivo vencido se houver.
 */
class Catalogo(
    private val http: OkHttpClient,
    private val cacheDir: File,
    private val api: String = "https://valorant-api.com/v1/",
    private val agora: () -> Long = System::currentTimeMillis,
) : FonteCatalogo, FonteCatalogoPerfil, FonteCards, FontePacotes, FontePrecos {
    override suspend fun skins(): Map<String, Item> = withContext(Dispatchers.IO) {
        dados("weapons/skinlevels").associate {
            it.uuid() to Item(it.nome(), it.texto("displayIcon"))
        }
    }

    override suspend fun acessorios(): Map<String, Item> = withContext(Dispatchers.IO) {
        val cat = mutableMapOf<String, Item>()
        for (i in dados("buddies/levels")) {
            cat[i.uuid()] = Item(i.nome(), i.texto("displayIcon"))
        }
        for (i in dados("sprays")) {
            cat[i.uuid()] = Item(
                i.nome(),
                i.texto("fullTransparentIcon") ?: i.texto("displayIcon"),
            )
        }
        for (i in dados("playercards")) {
            cat[i.uuid()] = Item(
                i.nome(),
                i.texto("wideArt") ?: i.texto("displayIcon"),
                i.texto("largeArt"),
            )
        }
        for (i in dados("playertitles")) {
            cat[i.uuid()] = Item(i.texto("titleText") ?: i.nome(), null)
        }
        cat
    }

    /**
     * Procura o [id] em chaveiros, sprays, cards e títulos (nessa ordem) e monta o detalhe.
     * Imagens ausentes ficam de fora; sem nada, a tela mostra só o nome.
     */
    override suspend fun acessorioDetalhe(id: String): AcessorioDetalhe? = withContext(Dispatchers.IO) {
        val chave = id.lowercase()
        fun achar(endpoint: String) = dados(endpoint).firstOrNull { it.texto("uuid")?.lowercase() == chave }
        fun imagens(vararg pares: Pair<String, String?>) =
            pares.mapNotNull { (rotulo, url) -> url?.let { rotulo to it } }

        achar("buddies/levels")?.let { b ->
            return@withContext AcessorioDetalhe(
                chave, "Chaveiro", b.nome(), imagens("Chaveiro" to b.texto("displayIcon")), null, null,
            )
        }
        achar("sprays")?.let { s ->
            val imagem = s.texto("fullTransparentIcon") ?: s.texto("displayIcon") ?: s.texto("fullIcon")
            return@withContext AcessorioDetalhe(
                chave, "Spray", s.nome(), imagens("Spray" to imagem), s.texto("animationGif"), null,
            )
        }
        achar("playercards")?.let { c ->
            return@withContext AcessorioDetalhe(
                chave, "Card", c.nome(),
                imagens("Em pé" to c.texto("largeArt"), "Deitado" to c.texto("wideArt"), "Pequeno" to c.texto("smallArt")),
                null, null,
            )
        }
        achar("playertitles")?.let { t ->
            val texto = t.texto("titleText")
            return@withContext AcessorioDetalhe(chave, "Título", t.nome().ifEmpty { texto ?: "" }, emptyList(), null, texto)
        }
        null
    }

    /** Card sem `smallArt` fica de fora (o topo mostra só o nick). */
    override suspend fun cards(): Map<String, String> = withContext(Dispatchers.IO) {
        dados("playercards").mapNotNull { c -> c.texto("smallArt")?.let { c.uuid() to it } }.toMap()
    }

    /**
     * Níveis e cores de cada skin, de `weapons` (que já traz o nome da arma).
     * Chave = uuid do nível 1 em minúsculas; skin sem níveis é ignorada.
     */
    override suspend fun detalhes(): Map<String, SkinDetalhe> = armasEDetalhes().detalhes

    /** Armas de `weapons` (o mesmo download e o mesmo memo de [detalhes]). */
    override suspend fun armas(): Map<String, ArmaCatalogo> = armasEDetalhes().armas

    private class DadosArmas(val detalhes: Map<String, SkinDetalhe>, val armas: Map<String, ArmaCatalogo>)

    private suspend fun armasEDetalhes(): DadosArmas = withContext(Dispatchers.IO) {
        travaDetalhes.withLock {
            // O JSON de `weapons` tem vários MB: interpreta uma vez e guarda em memória
            // até o arquivo de cache ser renovado (lastModified muda ao regravar).
            val arquivo = arquivoDe("weapons")
            val memo = memoDetalhes
            if (memo != null && arquivo.exists() && arquivo.lastModified() == memo.first &&
                agora() - memo.first < UM_DIA
            ) {
                return@withLock memo.second
            }
            val lista = dados("weapons")
            val d = DadosArmas(montarDetalhes(lista), montarArmas(lista))
            memoDetalhes = if (arquivo.exists()) arquivo.lastModified() to d else null
            d
        }
    }

    private val travaDetalhes = Mutex()

    /** (lastModified do arquivo de `weapons`, dados interpretados). */
    private var memoDetalhes: Pair<Long, DadosArmas>? = null

    private fun montarArmas(armas: List<JsonObject>): Map<String, ArmaCatalogo> = armas.mapNotNull { arma ->
        val id = arma.texto("uuid")?.lowercase() ?: return@mapNotNull null
        val padrao = arma.texto("defaultSkinUuid")?.lowercase()
            ?: arma.lista("skins").firstOrNull { s ->
                val n = limpo(s.nome())
                n.endsWith("Padrão", ignoreCase = true) || n.endsWith("Standard", ignoreCase = true)
            }?.texto("uuid")?.lowercase()
        id to ArmaCatalogo(id, arma.nome(), categoriaArma(arma.texto("category")), arma.texto("displayIcon"), padrao)
    }.toMap()

    private fun montarDetalhes(armas: List<JsonObject>): Map<String, SkinDetalhe> {
        val mapa = mutableMapOf<String, SkinDetalhe>()
        for (arma in armas) {
            val nomeArma = arma.nome()
            val armaId = arma.texto("uuid")?.lowercase() ?: ""
            for (skin in arma.lista("skins")) {
                val niveis = skin.lista("levels")
                val chave = niveis.firstOrNull()?.texto("uuid")?.lowercase() ?: continue
                val cores = skin.lista("chromas")
                val nome = limpo(skin.nome())
                val imagem = skin.texto("displayIcon")
                    ?: niveis.first().texto("displayIcon")
                    ?: cores.firstOrNull()?.let { it.texto("fullRender") ?: it.texto("displayIcon") }
                mapa[chave] = SkinDetalhe(
                    nivel1 = chave,
                    nome = nome,
                    imagem = imagem,
                    niveis = niveis.map {
                        Variacao(
                            limpo(it.nome()).ifEmpty { nome },
                            it.texto("displayIcon") ?: imagem,
                            it.texto("streamedVideo"),
                        )
                    },
                    cores = cores.map {
                        Variacao(
                            limpo(it.nome()).ifEmpty { nome },
                            it.texto("fullRender") ?: it.texto("displayIcon") ?: imagem,
                            it.texto("streamedVideo"),
                        )
                    },
                    arma = nomeArma,
                    outrosNiveis = niveis.drop(1).mapNotNull { it.texto("uuid")?.lowercase() },
                    skinId = skin.texto("uuid")?.lowercase() ?: "",
                    armaId = armaId,
                    coresIds = cores.map { it.texto("uuid")?.lowercase() ?: "" },
                    tema = skin.texto("themeUuid")?.lowercase() ?: "",
                    tierConteudo = skin.texto("contentTierUuid")?.lowercase() ?: "",
                )
            }
        }
        return mapa
    }

    /**
     * Preço estimado (VP) de cada skin pela chave do nível 1: tier de `contenttiers` → preço
     * padrão; corpo a corpo ×2 ([montarPrecos]). É estimativa: a Riot não publica o preço.
     */
    override suspend fun precos(): Map<String, Int> {
        val tiers = withContext(Dispatchers.IO) {
            dados("contenttiers").associate { it.uuid() to (it.texto("devName") ?: "") }
        }
        val d = armasEDetalhes()
        return montarPrecos(d.detalhes.values, d.armas, tiers)
    }

    /** uuid do tema (minúsculo) → nome, de `themes`. */
    override suspend fun temas(): Map<String, String> = withContext(Dispatchers.IO) {
        dados("themes").associate { it.uuid() to limpo(it.nome()) }
    }

    /** Nome do pacote → imagem (`displayIcon2`, senão `displayIcon`); nome repetido fica com o primeiro. */
    override suspend fun bundles(): Map<String, String?> = withContext(Dispatchers.IO) {
        val mapa = linkedMapOf<String, String?>()
        for (b in dados("bundles")) {
            val nome = limpo(b.nome())
            if (nome.isEmpty() || nome in mapa) continue
            mapa[nome] = b.texto("displayIcon2") ?: b.texto("displayIcon")
        }
        mapa
    }

    /**
     * Níveis de skin (`EquippableSkinLevel`) dados por algum contrato de `contracts`,
     * nos prêmios pagos (`chapters[].levels[].reward`) e grátis (`chapters[].freeRewards[]`).
     */
    override suspend fun niveisDePasse(): Set<String> = withContext(Dispatchers.IO) {
        val niveis = mutableSetOf<String>()
        fun juntar(premio: JsonObject?) {
            if (premio?.texto("type") == "EquippableSkinLevel") premio.texto("uuid")?.let { niveis += it.lowercase() }
        }
        for (contrato in dados("contracts")) {
            val conteudo = contrato["content"] as? JsonObject ?: continue
            for (capitulo in conteudo.lista("chapters")) {
                for (nivel in capitulo.lista("levels")) juntar(nivel["reward"] as? JsonObject)
                for (premio in capitulo.lista("freeRewards")) juntar(premio)
            }
        }
        niveis
    }

    /** Tiers do episódio mais novo (o último da lista de `competitivetiers`). */
    override suspend fun tiers(): Map<Int, Tier> = withContext(Dispatchers.IO) {
        val episodio = dados("competitivetiers").lastOrNull() ?: return@withContext emptyMap()
        episodio.lista("tiers").mapNotNull { t ->
            val n = t.texto("tier")?.toIntOrNull() ?: return@mapNotNull null
            n to Tier(nomeTier(t.texto("tierName") ?: ""), t.texto("largeIcon") ?: t.texto("smallIcon"))
        }.toMap()
    }

    /** Chave = `mapUrl` em minúsculas (é o `matchInfo.mapId` das partidas). */
    override suspend fun mapas(): Map<String, MapaInfo> = withContext(Dispatchers.IO) {
        dados("maps").mapNotNull { m ->
            m.texto("mapUrl")?.let { it.lowercase() to MapaInfo(m.nome(), m.texto("splash"), m.texto("listViewIcon"), br.lojavava.perfil.miniMapaDe(m)) }
        }.toMap()
    }

    override suspend fun agentes(): Map<String, AgenteInfo> = withContext(Dispatchers.IO) {
        dados("agents").associate {
            it.uuid() to AgenteInfo(
                it.nome(), it.texto("displayIcon"), (it["role"] as? JsonObject)?.texto("displayName"), it.texto("fullPortrait"),
                (it["backgroundGradientColors"] as? JsonArray).orEmpty().mapNotNull { c -> (c as? JsonPrimitive)?.contentOrNull },
            )
        }
    }

    /** O ato (tem `parentUuid`) com início ≤ agora < fim. */
    override suspend fun temporadaAtual(): String? = withContext(Dispatchers.IO) {
        val agoraMs = agora()
        dados("seasons").firstOrNull { s ->
            if (s.texto("parentUuid") == null) return@firstOrNull false
            val inicio = s.instante("startTime") ?: return@firstOrNull false
            val fim = s.instante("endTime") ?: return@firstOrNull false
            agoraMs in inicio until fim
        }?.uuid()
    }

    /** Só os atos (têm `parentUuid`); o episódio dá o prefixo do nome. */
    override suspend fun atos(): Map<String, Ato> = withContext(Dispatchers.IO) {
        val temporadas = dados("seasons")
        val episodios = temporadas.filter { it.texto("parentUuid") == null }.associate { it.uuid() to it.nome() }
        temporadas.mapNotNull { s ->
            val pai = s.texto("parentUuid")?.lowercase() ?: return@mapNotNull null
            s.uuid() to Ato(nomeAto(episodios[pai], s.nome()), s.instante("startTime"), s.instante("endTime"))
        }.toMap()
    }

    override suspend fun contratosAgente(): Map<String, ContratoAgente> = withContext(Dispatchers.IO) {
        parseContratosAgente(dados("contracts"))
    }

    override suspend fun tiersConteudo(): Map<String, TierConteudo> = withContext(Dispatchers.IO) {
        dados("contenttiers").associate {
            it.uuid() to TierConteudo(it.texto("devName") ?: "", it.texto("displayIcon"), it.texto("highlightColor"))
        }
    }

    private fun JsonObject.instante(chave: String): Long? = try {
        texto(chave)?.let { Instant.parse(it).toEpochMilli() }
    } catch (_: DateTimeParseException) {
        null
    }

    private fun dados(endpoint: String): List<JsonObject> {
        val arquivo = arquivoDe(endpoint)
        val emCache = if (arquivo.exists() && agora() - arquivo.lastModified() < UM_DIA) {
            lerCache(arquivo)
        } else {
            null
        }
        if (emCache != null) return emCache
        return try {
            val texto = baixar(endpoint)
            val lista = interpretar(texto)
            gravar(arquivo, texto)
            lista
        } catch (e: IOException) {
            // rede falhou: usa o arquivo vencido, se estiver íntegro
            lerCache(arquivo) ?: throw e
        }
    }

    private fun arquivoDe(endpoint: String) = File(cacheDir, "catalogo-" + endpoint.replace('/', '-') + ".json")

    /** Lê o cache; se estiver corrompido, apaga e trata como sem cache. */
    private fun lerCache(arquivo: File): List<JsonObject>? {
        if (!arquivo.exists()) return null
        return try {
            interpretar(arquivo.readText())
        } catch (_: SerializationException) {
            arquivo.delete()
            null
        } catch (_: IllegalArgumentException) {
            arquivo.delete()
            null
        }
    }

    private fun interpretar(texto: String): List<JsonObject> =
        Json.parseToJsonElement(texto).jsonObject.getValue("data").jsonArray.map { it.jsonObject }

    /** Grava num temporário e renomeia, para nunca deixar um arquivo pela metade. */
    private fun gravar(arquivo: File, texto: String) {
        cacheDir.mkdirs()
        val tmp = File(cacheDir, arquivo.name + ".tmp")
        tmp.writeText(texto)
        try {
            Files.move(tmp.toPath(), arquivo.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), arquivo.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun baixar(endpoint: String): String {
        val pedido = Request.Builder().url("$api$endpoint?language=pt-BR").build()
        return http.newCall(pedido).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("valorant-api respondeu HTTP ${resp.code} em $endpoint")
            resp.body!!.string()
        }
    }

    /** displayName pode vir null/vazio; não deixa isso derrubar o catálogo todo. */
    private fun JsonObject.nome(): String = texto("displayName") ?: ""

    /** Nome de chroma vem com quebra de linha ("Skin
(Variante 1)"); vira uma linha só. */
    private fun limpo(nome: String): String = nome.replace(ESPACOS, " ").trim()

    private fun JsonObject.lista(chave: String): List<JsonObject> =
        (this[chave] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    private fun JsonObject.uuid(): String = texto("uuid")!!.lowercase()

    /** Valor de texto, tratando ausente, null e "" como ausente (igual ao `or` do Python). */
    private fun JsonObject.texto(chave: String): String? =
        this[chave]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() }

    private companion object {
        const val UM_DIA = 24L * 60 * 60 * 1000
        val ESPACOS = Regex("""\s+""")
    }
}
