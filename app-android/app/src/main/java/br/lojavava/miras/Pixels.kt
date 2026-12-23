package br.lojavava.miras

import android.content.SharedPreferences
import br.lojavava.BuildConfig
import br.lojavava.perfil.MapaInfo
import java.net.URLEncoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** De que lado do mapa a pessoa está jogando o pixel (lineup). */
enum class Lado(val rotulo: String, val termoBusca: String) {
    Ataque("Ataque", "attack"),
    Defesa("Defesa", "defense"),
}

/**
 * Mapas do jogo competitivo, com ataque e defesa. Fora ficam os de modos especiais (Mata-mata, Escalada,
 * Duelo...), que o catálogo da Riot também traz.
 */
private val FORA_DA_ESCOLHA = setOf("piazza", "kasbah", "drift", "glitch", "district", "contenda", "treinamento básico", "the range")

fun mapasDeAtaqueEDefesa(mapas: Map<String, MapaInfo>): List<Pair<String, MapaInfo>> =
    mapas.entries
        .filter { (_, m) ->
            val n = m.nome.trim().lowercase()
            n.isNotEmpty() && !n.startsWith("duelo") && n !in FORA_DA_ESCOLHA && m.splash != null
        }
        .map { it.key to it.value }
        .sortedBy { it.second.nome.lowercase() }

/** A arte do mapa reduzida pelo nosso site: a original tem uns 2 MB, grande demais para uma lista. */
fun arteReduzida(url: String): String = "${BuildConfig.PAINEL_URL}/_next/image?w=640&q=75&url=" + URLEncoder.encode(url, "UTF-8")

/** Busca de vídeos no YouTube para o pixel; a Riot e os sites de lineups não têm base aberta, então a busca leva a ela. */
fun buscaDePixels(agente: String, mapa: String, lado: Lado): String =
    "https://www.youtube.com/results?search_query=" +
        URLEncoder.encode("valorant lineups $agente $mapa ${lado.termoBusca}", "UTF-8")

/** Um link http(s) limpo, "" se vazio, ou null se for texto que não é link. */
fun linkDePixel(texto: String): String? {
    val t = texto.trim()
    if (t.isEmpty()) return ""
    return t.takeIf { (it.startsWith("https://") || it.startsWith("http://")) && it.length > 10 && ' ' !in it }
}

/** Um pixel que a pessoa guardou: onde é (mapa e agente pelos ids do catálogo, lado), um título e o link (opcional). */
data class PixelSalvo(val mapa: String, val agente: String, val lado: Lado, val titulo: String, val link: String)

fun pixelsParaJson(lista: List<PixelSalvo>): String = JsonArray(
    lista.map {
        JsonObject(
            mapOf(
                "mapa" to JsonPrimitive(it.mapa),
                "agente" to JsonPrimitive(it.agente),
                "lado" to JsonPrimitive(it.lado.name),
                "titulo" to JsonPrimitive(it.titulo),
                "link" to JsonPrimitive(it.link),
            ),
        )
    },
).toString()

fun pixelsDeJson(texto: String?): List<PixelSalvo> = try {
    (Json.parseToJsonElement(texto ?: "[]") as JsonArray).mapNotNull { e ->
        val o = e.jsonObject
        fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull
        val lado = Lado.entries.firstOrNull { it.name == s("lado") } ?: return@mapNotNull null
        PixelSalvo(
            mapa = s("mapa") ?: return@mapNotNull null,
            agente = s("agente") ?: return@mapNotNull null,
            lado = lado,
            titulo = s("titulo")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
            link = s("link").orEmpty(),
        )
    }
} catch (_: Exception) {
    emptyList()
}

/** Os pixels guardados neste aparelho. */
class PixelsSalvos(private val prefs: SharedPreferences) {
    fun lista(): List<PixelSalvo> = pixelsDeJson(prefs.getString(CHAVE, null))

    fun salvar(p: PixelSalvo): List<PixelSalvo> {
        val nova = listOf(p) + lista().filter { it != p }
        prefs.edit().putString(CHAVE, pixelsParaJson(nova)).apply()
        return nova
    }

    fun remover(p: PixelSalvo): List<PixelSalvo> {
        val nova = lista().filter { it != p }
        prefs.edit().putString(CHAVE, pixelsParaJson(nova)).apply()
        return nova
    }

    private companion object {
        const val CHAVE = "pixels"
    }
}

/** Os pixels guardados de um mapa, agente e lado. */
fun pixelsDe(todos: List<PixelSalvo>, mapa: String, agente: String, lado: Lado): List<PixelSalvo> =
    todos.filter { it.mapa == mapa && it.agente == agente && it.lado == lado }

/**
 * Um vídeo de pixel já escolhido a dedo (YouTube). [mapa] "*" vale para todos os mapas; [lado] nulo vale para os dois;
 * [curto] é um Short (vídeo em pé).
 */
data class VideoPixel(val mapa: String, val agente: String, val lado: Lado?, val id: String, val curto: Boolean, val titulo: String, val canal: String)

private val ID_YOUTUBE = Regex("[A-Za-z0-9_-]{11}")

/** Lê `pixels_videos.txt`: "mapa|agente|lado|id|tipo|titulo|canal"; comentário (#) e linha ruim saem. */
fun lerVideosPixels(texto: String): List<VideoPixel> = texto.lines().mapNotNull { l ->
    if (l.isBlank() || l.startsWith("#")) return@mapNotNull null
    val p = l.split("|").map { it.trim() }
    if (p.size < 7 || !ID_YOUTUBE.matches(p[3]) || p[5].isEmpty()) return@mapNotNull null
    val lado = when (p[2].lowercase()) {
        "ataque" -> Lado.Ataque
        "defesa" -> Lado.Defesa
        "ambos" -> null
        else -> return@mapNotNull null
    }
    VideoPixel(p[0], p[1], lado, p[3], p[4] == "s", p[5], p[6])
}

private fun mesmoNome(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)

/** Os vídeos de um agente num mapa e lado (os do mapa primeiro, depois os de todos os mapas). */
fun videosDe(todos: List<VideoPixel>, nomeMapa: String, nomeAgente: String, lado: Lado): List<VideoPixel> {
    val doAgente = todos.filter { mesmoNome(it.agente, nomeAgente) && (it.lado == null || it.lado == lado) }
    return doAgente.filter { mesmoNome(it.mapa, nomeMapa) } + doAgente.filter { it.mapa == "*" }
}

/** Os agentes que têm ao menos um vídeo naquele mapa (para destacá-los na escolha). */
fun agentesComVideo(todos: List<VideoPixel>, nomeMapa: String): Set<String> =
    todos.filter { mesmoNome(it.mapa, nomeMapa) || it.mapa == "*" }.map { it.agente.lowercase() }.toSet()

/** O endereço do vídeo para abrir fora do app. */
fun linkDoVideo(v: VideoPixel): String = "https://www.youtube.com/watch?v=" + v.id

/** O site de origem que o app informa ao YouTube (o id do app, como ele pede para players embutidos). */
const val ORIGEM_PLAYER = "https://br.lojavava"

/** A página que o player de dentro do app carrega (o YouTube só toca se o site de origem for ele mesmo). */
fun paginaDoPlayer(id: String): String =
    "<html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"></head>" +
        "<body style=\"margin:0;background:#000\"><iframe style=\"position:fixed;top:0;left:0;width:100%;height:100%;border:0\" " +
        "src=\"https://www.youtube.com/embed/$id?playsinline=1&rel=0&modestbranding=1&origin=$ORIGEM_PLAYER\" frameborder=\"0\" " +
        "allow=\"autoplay; encrypted-media; picture-in-picture; fullscreen\" allowfullscreen " +
        "referrerpolicy=\"strict-origin-when-cross-origin\"></iframe></body></html>"

