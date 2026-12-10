package br.lojavava.riot

import br.lojavava.dados.FonteRiot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLDecoder

/** Mesmos valores de `valorant_bot/riot.py`. */
const val CLIENT_PLATFORM =
    "ew0KCSJwbGF0Zm9ybVR5cGUiOiAiUEMiLA0KCSJwbGF0Zm9ybU9TIjogIldpbmRvd3MiLA0KCSJwbGF0" +
        "Zm9ybU9TVmVyc2lvbiI6ICIxMC4wLjE5MDQyLjEuMjU2LjY0Yml0IiwNCgkicGxhdGZvcm1DaGlwc2V0" +
        "IjogIlVua25vd24iDQp9"

const val USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

/** O cookie ssid não é mais válido; é preciso entrar de novo. */
class CookieExpirado : Exception("Cookie ssid expirado")

/** A Riot respondeu um status de erro numa chamada com sessão (401 = token vencido). */
class RiotHttp(val codigo: Int, etapa: String) : IOException("Riot respondeu HTTP $codigo em $etapa")

/** URLs da Riot (configuráveis para os testes apontarem a um servidor falso). */
data class RiotUrls(
    val authorize: String = "https://auth.riotgames.com/authorize" +
        "?redirect_uri=https%3A%2F%2Fplayvalorant.com%2Fopt_in" +
        "&client_id=play-valorant-web-prod" +
        "&response_type=token%20id_token&nonce=1&scope=account%20openid",
    val entitlements: String = "https://entitlements.auth.riotgames.com/api/token/v1",
    val userinfo: String = "https://auth.riotgames.com/userinfo",
    val versao: String = "https://valorant-api.com/v1/version",
    /** `{puuid}` é substituído pelo puuid do jogador (shard `na`). */
    val loja: String = "https://pd.na.a.pvp.net/store/v3/storefront/{puuid}",
    /** Base das chamadas [RiotCliente.get] (shard `na`). */
    val pd: String = "https://pd.na.a.pvp.net",
)

/** Troca o cookie ssid por uma sessão e faz as chamadas da Riot, como `riot.py`. */
class RiotCliente(
    private val http: OkHttpClient,
    private val base: RiotUrls = RiotUrls(),
) : FonteRiot {
    private val semRedirecionar = http.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val jsonVazio = "{}".toRequestBody("application/json".toMediaType())

    /** Login: authorize + entitlements + userinfo + versão. Lança [CookieExpirado]. */
    override suspend fun abrirSessao(ssid: String): SessaoRiot = withContext(Dispatchers.IO) {
        val (token, ssidAtual) = reauth(ssid)
        val auth = "Bearer $token"

        val entitlements = pedir(
            Request.Builder().url(base.entitlements)
                .header("Authorization", auth)
                .post(jsonVazio).build(),
            "entitlements",
        ).getValue("entitlements_token").jsonPrimitive.content

        val userinfo = pedir(
            Request.Builder().url(base.userinfo)
                .header("Authorization", auth).build(),
            "userinfo",
        )
        val puuid = userinfo.getValue("sub").jsonPrimitive.content
        val nick = ((userinfo["acct"] as? JsonObject)?.get("game_name") as? JsonPrimitive)
            ?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

        val versao = pedir(Request.Builder().url(base.versao).build(), "versão")
            .getValue("data").jsonObject.getValue("riotClientVersion").jsonPrimitive.content

        SessaoRiot(token, entitlements, puuid, versao, ssidAtual, nick)
    }

    override suspend fun loja(s: SessaoRiot): JsonObject = withContext(Dispatchers.IO) {
        pedir(
            Request.Builder().url(base.loja.replace("{puuid}", s.puuid))
                .cabecalhos(s)
                .post(jsonVazio).build(),
            "loja",
        )
    }

    override suspend fun carteira(s: SessaoRiot): JsonObject = get(s, "store/v1/wallet/${s.puuid}")

    override suspend fun get(s: SessaoRiot, caminho: String): JsonObject = withContext(Dispatchers.IO) {
        pedir(
            Request.Builder().url("${base.pd.trimEnd('/')}/${caminho.trimStart('/')}")
                .cabecalhos(s)
                .build(),
            caminho.substringBefore('/'),
        )
    }

    override suspend fun nomes(s: SessaoRiot, puuids: List<String>): Map<String, Pair<String, String>> =
        if (puuids.isEmpty()) emptyMap() else withContext(Dispatchers.IO) {
            val corpo = Json.encodeToString(JsonArray.serializer(), JsonArray(puuids.map { JsonPrimitive(it) }))
            val pedido = Request.Builder().url("${base.pd.trimEnd('/')}/name-service/v2/players")
                .cabecalhos(s)
                .put(corpo.toRequestBody("application/json".toMediaType())).build()
            http.newCall(pedido).execute().use { resp ->
                if (!resp.isSuccessful) throw RiotHttp(resp.code, "name-service")
                Json.parseToJsonElement(resp.body!!.string()).jsonArray.mapNotNull { e ->
                    val o = e as? JsonObject ?: return@mapNotNull null
                    val id = o["Subject"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: return@mapNotNull null
                    id to ((o["GameName"]?.jsonPrimitive?.contentOrNull ?: "") to (o["TagLine"]?.jsonPrimitive?.contentOrNull ?: ""))
                }.toMap()
            }
        }

    private fun Request.Builder.cabecalhos(s: SessaoRiot): Request.Builder =
        header("Authorization", "Bearer ${s.token}")
            .header("X-Riot-Entitlements-JWT", s.entitlements)
            .header("X-Riot-ClientVersion", s.versao)
            .header("X-Riot-ClientPlatform", CLIENT_PLATFORM)

    private fun reauth(ssid: String): Pair<String, String> {
        val pedido = Request.Builder().url(base.authorize)
            .header("User-Agent", USER_AGENT)
            .header("Cookie", "ssid=$ssid")
            .build()
        semRedirecionar.newCall(pedido).execute().use { resp ->
            if (resp.code !in 200..399) throw IOException("Riot respondeu HTTP ${resp.code} no login")
            val location = resp.header("Location") ?: throw CookieExpirado()
            val token = fragmento(location)["access_token"] ?: throw CookieExpirado()
            val novo = resp.headers("Set-Cookie")
                .map { it.substringBefore(';').trim() }
                .firstOrNull { it.startsWith("ssid=") }
                ?.removePrefix("ssid=")
                ?.takeIf { it.isNotEmpty() }
            return token to (novo ?: ssid)
        }
    }

    private fun fragmento(url: String): Map<String, String> {
        val frag = url.substringAfter('#', "")
        if (frag.isEmpty()) return emptyMap()
        return frag.split('&').mapNotNull { par ->
            val chave = par.substringBefore('=')
            val valor = par.substringAfter('=', "")
            if (chave.isEmpty() || valor.isEmpty()) null
            else URLDecoder.decode(chave, "UTF-8") to URLDecoder.decode(valor, "UTF-8")
        }.toMap()
    }

    private fun pedir(pedido: Request, etapa: String): JsonObject =
        http.newCall(pedido).execute().use { resp ->
            if (!resp.isSuccessful) throw RiotHttp(resp.code, etapa)
            Json.parseToJsonElement(resp.body!!.string()).jsonObject
        }
}
