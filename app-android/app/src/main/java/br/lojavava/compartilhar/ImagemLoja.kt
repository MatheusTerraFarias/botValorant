package br.lojavava.compartilhar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.graphics.drawable.toBitmap
import br.lojavava.loja.Item
import br.lojavava.loja.Loja
import br.lojavava.ui.precoVp
import br.lojavava.ui.nomeSkin
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun textoCompartilhar(nome: String, data: String): String = "Loja de $nome · $data — via HavenHub"

/** dd/MM no horário de Brasília. */
fun dataBrasilia(agora: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("dd/MM", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("America/Sao_Paulo") }
        .format(Date(agora))

private const val FUNDO = 0xFF0B0F14.toInt()
private const val CARTAO = 0xFF161C24.toInt()
private const val TEXTO = 0xFFECE8E1.toInt()
private const val FRACO = 0x99ECE8E1.toInt()
private const val DESTAQUE = 0xFF2EE6C5.toInt()

/** Desenha a loja num PNG em `cache/compartilhar/loja.png`. Sem dados de sessão. */
suspend fun gerarImagemLoja(ctx: Context, nome: String, loja: Loja, skins: Map<String, Item>): File =
    withContext(Dispatchers.IO) {
        val loader = ImageLoader(ctx)
        suspend fun miniatura(url: String?): Bitmap? {
            if (url == null) return null
            return try {
                val r = loader.execute(ImageRequest.Builder(ctx).data(url).allowHardware(false).build())
                (r as? SuccessResult)?.drawable?.toBitmap()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }

        val largura = 1080
        val margem = 48f
        val linha = 168f
        val diaria = loja.diaria.take(4)
        val mercado = loja.mercado.orEmpty().take(6)
        val cabecalho = 200f
        val secao = 70f
        var altura = cabecalho + diaria.size * (linha + 16f) + 80f
        if (mercado.isNotEmpty()) altura += secao + mercado.size * (linha + 16f)
        val bmp = Bitmap.createBitmap(largura, altura.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(FUNDO)

        val titulo = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXTO; textSize = 64f; typeface = Typeface.DEFAULT_BOLD
        }
        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = FRACO; textSize = 36f }
        val nomeP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXTO; textSize = 40f }
        val preco = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = DESTAQUE; textSize = 40f; typeface = Typeface.DEFAULT_BOLD
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CARTAO }

        fun cortar(t: String, p: TextPaint, max: Float): String =
            android.text.TextUtils.ellipsize(t, p, max, android.text.TextUtils.TruncateAt.END).toString()

        val tit = if (nome.isBlank()) "Loja" else "Loja de $nome"
        c.drawText(cortar(tit, titulo, largura - 2 * margem), margem, 100f, titulo)
        c.drawText("${dataBrasilia()} — via HavenHub", margem, 156f, sub)

        var y = cabecalho
        suspend fun desenhar(id: String, texto: String) {
            val box = RectF(margem, y, largura - margem, y + linha)
            c.drawRoundRect(box, 16f, 16f, fill)
            val item = skins[id]
            miniatura(item?.imagem)?.let { b ->
                val lado = linha - 24f
                val esc = minOf(lado * 1.6f / b.width, lado / b.height)
                val w = b.width * esc
                val h = b.height * esc
                val x = margem + 12f
                val top = y + (linha - h) / 2
                c.drawBitmap(b, null, RectF(x, top, x + w, top + h), null)
            }
            val tx = margem + 12f + (linha - 24f) * 1.6f + 24f
            val max = largura - margem - 16f - tx
            c.drawText(cortar(nomeSkin(item), nomeP, max), tx, y + 74f, nomeP)
            c.drawText(texto, tx, y + 130f, preco)
            y += linha + 16f
        }
        diaria.forEach { desenhar(it.id, precoVp(it.preco)) }
        if (mercado.isNotEmpty()) {
            y += 8f
            c.drawText("Mercado noturno", margem, y + 44f, sub)
            y += secao - 8f
            mercado.forEach { desenhar(it.id, precoVp(it.preco) + "  (-${it.desconto}%)") }
        }

        val dir = File(ctx.cacheDir, "compartilhar").apply { mkdirs() }
        val arq = File(dir, "loja.png")
        arq.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        arq
    }
