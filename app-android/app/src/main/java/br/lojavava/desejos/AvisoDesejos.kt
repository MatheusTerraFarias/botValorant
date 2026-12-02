package br.lojavava.desejos

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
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
import br.lojavava.loja.Loja
import br.lojavava.loja.parseLoja
import br.lojavava.riot.RiotCliente
import br.lojavava.widget.LojaWidget
import br.lojavava.widget.guardarParaWidget
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val NOME_TRABALHO = "aviso_desejos"
private const val CANAL = "desejos"
private const val NOME_GENERICO = "Uma skin da sua lista"

fun textoAviso(nome: String): String = "⭐ $nome está na sua loja hoje!"

/** Lembra qual loja já foi avisada, para nunca avisar a mesma loja duas vezes. */
interface MemoriaAviso {
    /** [chaveDaLoja] da última loja avisada (0 = nenhuma). */
    var ultimaLojaAvisada: Long
}

private class MemoriaSoNestaExecucao : MemoriaAviso {
    override var ultimaLojaAvisada: Long = 0L
}

/**
 * Identifica a loja pela hora em que ela vira (epoch s), arredondada para a hora
 * cheia: ler a mesma loja alguns minutos antes ou depois dá a mesma chave.
 */
fun chaveDaLoja(agoraSegundos: Long, restaSegundos: Long): Long =
    Math.round((agoraSegundos + restaSegundos) / 3600.0) * 3600L

/**
 * Lê a loja com o ssid guardado e chama [notificar] para cada desejo que apareceu.
 * Login vencido, falta de rede ou qualquer erro terminam quietos (sem aviso falso).
 * O ssid renovado pela Riot volta para o [cofre]. A mesma loja (ver [chaveDaLoja])
 * nunca é avisada duas vezes. [aoLerLoja] (widget) recebe a loja lida; se for null
 * e não houver desejos, nem chama a Riot. Falha nele não atrapalha o aviso.
 */
suspend fun avisarDesejos(
    riot: FonteLoja,
    cofre: Cofre,
    desejos: Set<String>,
    nomes: suspend () -> Map<String, String>,
    memoria: MemoriaAviso = MemoriaSoNestaExecucao(),
    agoraSegundos: () -> Long = { System.currentTimeMillis() / 1000 },
    aoLerLoja: (suspend (Loja) -> Unit)? = null,
    notificar: (String) -> Unit,
) {
    if (desejos.isEmpty() && aoLerLoja == null) return
    val ssid = cofre.ssid ?: return
    val loja = try {
        val (json, renovado) = riot.buscarLoja(ssid)
        if (renovado != ssid) cofre.ssid = renovado
        parseLoja(json)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // CookieExpirado, rede ou JSON estranho: tenta de novo amanhã. Não loga (dados sensíveis).
        return
    }
    if (aoLerLoja != null) {
        try {
            aoLerLoja(loja)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Widget é extra: o aviso segue.
        }
    }
    val chave = chaveDaLoja(agoraSegundos(), loja.diariaSegundos)
    if (chave == memoria.ultimaLojaAvisada) return
    val achados = desejosNaLoja(desejos, loja)
    if (achados.isEmpty()) return
    val mapa = try {
        nomes()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyMap()
    }
    achados.forEach { id -> notificar(textoAviso(mapa[id]?.takeIf { it.isNotBlank() } ?: NOME_GENERICO)) }
    memoria.ultimaLojaAvisada = chave
}

/** Roda uma vez por dia (00:10 UTC) e se reagenda para o próximo dia ao terminar. */
class AvisoDesejos(contexto: Context, params: WorkerParameters) : CoroutineWorker(contexto, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        try {
            val http = OkHttpClient()
            val catalogo = Catalogo(http, ctx.cacheDir)
            val guardado = Guardado(ctx)
            val temWidget = try {
                GlanceAppWidgetManager(ctx).getGlanceIds(LojaWidget::class.java).isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            avisarDesejos(
                riot = RiotCliente(http),
                cofre = guardado,
                desejos = Desejos(prefsDesejos(ctx)).lista(),
                memoria = MemoriaPrefs(prefsDesejos(ctx)),
                aoLerLoja = if (!temWidget) null else { loja ->
                    // Sem catálogo o widget ainda mostra preços e a virada ("Skin nova").
                    val skins = try {
                        catalogo.skins()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyMap()
                    }
                    guardarParaWidget(ctx, guardado.nome ?: "", loja, skins)
                },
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

private class MemoriaPrefs(private val prefs: SharedPreferences) : MemoriaAviso {
    override var ultimaLojaAvisada: Long
        get() = prefs.getLong("loja_avisada", 0L)
        set(v) = prefs.edit().putLong("loja_avisada", v).apply()
}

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
        .setColor(0xFF2EE6C5.toInt())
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
