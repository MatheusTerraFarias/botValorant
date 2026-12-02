package br.lojavava.desejos

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import br.lojavava.MainActivity
import br.lojavava.dados.Cofre
import br.lojavava.dados.FonteLoja
import br.lojavava.dados.Guardado
import br.lojavava.loja.Catalogo
import br.lojavava.loja.parseLoja
import br.lojavava.riot.RiotCliente
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val NOME_TRABALHO = "aviso_desejos"
private const val CANAL = "desejos"
private const val NOME_GENERICO = "Uma skin da sua lista"

fun textoAviso(nome: String): String = "⭐ $nome está na sua loja hoje!"

/**
 * Lê a loja com o ssid guardado e chama [notificar] para cada desejo que apareceu.
 * Login vencido, falta de rede ou qualquer erro terminam quietos (sem aviso falso).
 * O ssid renovado pela Riot volta para o [cofre].
 */
suspend fun avisarDesejos(
    riot: FonteLoja,
    cofre: Cofre,
    desejos: Set<String>,
    nomes: suspend () -> Map<String, String>,
    notificar: (String) -> Unit,
) {
    if (desejos.isEmpty()) return
    val ssid = cofre.ssid ?: return
    val achados = try {
        val (json, renovado) = riot.buscarLoja(ssid)
        if (renovado != ssid) cofre.ssid = renovado
        desejosNaLoja(desejos, parseLoja(json))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // CookieExpirado, rede ou JSON estranho: tenta de novo amanhã. Não loga (dados sensíveis).
        return
    }
    if (achados.isEmpty()) return
    val mapa = try {
        nomes()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyMap()
    }
    achados.forEach { id -> notificar(textoAviso(mapa[id]?.takeIf { it.isNotBlank() } ?: NOME_GENERICO)) }
}

/** Roda uma vez por dia (00:10 UTC) e se reagenda para o próximo dia ao terminar. */
class AvisoDesejos(contexto: Context, params: WorkerParameters) : CoroutineWorker(contexto, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        try {
            val http = OkHttpClient()
            val catalogo = Catalogo(http, ctx.cacheDir)
            avisarDesejos(
                riot = RiotCliente(http),
                cofre = Guardado(ctx),
                desejos = Desejos(prefsDesejos(ctx)).lista(),
                nomes = {
                    val detalhes = catalogo.detalhes().mapValues { it.value.nome }
                    val skins = try {
                        catalogo.skins().mapValues { it.value.nome }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyMap()
                    }
                    skins + detalhes
                },
                notificar = { mostrarAviso(ctx, it) },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Ex.: falha ao abrir o Guardado. Nada a avisar; tenta amanhã.
        }
        // Só reagenda quando terminou de verdade: se o sistema interromper, o WorkManager
        // roda esta mesma tarefa de novo e ela reagenda no fim (sem duplicar).
        agendarAvisoDesejos(ctx, depoisDeRodar = true)
        return Result.success()
    }
}

fun prefsDesejos(ctx: Context) = ctx.getSharedPreferences("desejos", Context.MODE_PRIVATE)

/**
 * Agenda a próxima execução às 00:10 UTC com rede. Ao abrir o app mantém o que já
 * estiver agendado; ao fim de uma execução encadeia a do dia seguinte.
 */
fun agendarAvisoDesejos(ctx: Context, depoisDeRodar: Boolean = false) {
    val pedido = OneTimeWorkRequestBuilder<AvisoDesejos>()
        .setInitialDelay(proximaExecucao(Instant.now()).toMillis(), TimeUnit.MILLISECONDS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    val politica = if (depoisDeRodar) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
    WorkManager.getInstance(ctx).enqueueUniqueWork(NOME_TRABALHO, politica, pedido)
}

private fun mostrarAviso(ctx: Context, texto: String) {
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) return
    val gerente = NotificationManagerCompat.from(ctx)
    if (!gerente.areNotificationsEnabled()) return
    gerente.createNotificationChannel(
        NotificationChannel(CANAL, "Lista de desejos", NotificationManager.IMPORTANCE_DEFAULT),
    )
    val abrir = PendingIntent.getActivity(
        ctx,
        0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val aviso = NotificationCompat.Builder(ctx, CANAL)
        .setSmallIcon(android.R.drawable.star_on)
        .setContentTitle("HavenHub")
        .setContentText(texto)
        .setContentIntent(abrir)
        .setAutoCancel(true)
        .build()
    try {
        gerente.notify(texto.hashCode(), aviso)
    } catch (_: SecurityException) {
        // Permissão retirada no meio do caminho: sem aviso.
    }
}
