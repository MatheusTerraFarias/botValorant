package br.lojavava.atualizacao

import br.lojavava.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/** Versão publicada no bucket `app` (`versao.json`). */
data class Versao(val versionCode: Int, val versionName: String)

/**
 * Lê `versao.json` e baixa `vitrine.apk` do bucket público do Supabase.
 * [base] termina em "/" (ex.: `.../storage/v1/object/public/app/`); vazia = não checa.
 */
class AtualizacaoCliente(
    private val http: OkHttpClient,
    private val base: String = BuildConfig.ATUALIZACAO_URL,
) {
    /** A versão publicada se for mais nova que [atual]; null se não for, se não houver URL ou em qualquer falha. */
    suspend fun verificar(atual: Int): Versao? {
        if (base.isBlank()) return null
        return try {
            withContext(Dispatchers.IO) {
                val pedido = Request.Builder().url("${base}versao.json").build()
                http.newCall(pedido).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val json = Json.parseToJsonElement(resp.body!!.string()).jsonObject
                    val versao = Versao(
                        json.getValue("versionCode").jsonPrimitive.int,
                        json.getValue("versionName").jsonPrimitive.content,
                    )
                    versao.takeIf { it.versionCode > atual }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** Baixa o APK para [destino] (primeiro num arquivo temporário, depois renomeia). */
    suspend fun baixar(destino: File): File = withContext(Dispatchers.IO) {
        val parcial = File(destino.parentFile, "${destino.name}.parcial")
        try {
            val pedido = Request.Builder().url("${base}vitrine.apk").build()
            http.newCall(pedido).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Download da atualização respondeu HTTP ${resp.code}")
                parcial.outputStream().use { saida -> resp.body!!.byteStream().copyTo(saida) }
            }
            if (destino.exists()) destino.delete()
            if (!parcial.renameTo(destino)) throw IOException("Não deu para salvar a atualização")
            destino
        } finally {
            parcial.delete()
        }
    }
}
