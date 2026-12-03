package br.lojavava.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Cores do HavenHub num modo (claro ou escuro). */
data class Paleta(
    val fundo: Color,
    val cartao: Color,
    val cartaoAlto: Color,
    val borda: Color,
    val destaque: Color,
    /** Texto/ícone sobre preenchimento de [destaque]. */
    val sobreDestaque: Color,
    val texto: Color,
    val textoFraco: Color,
    val perigo: Color,
)

val PaletaEscura = Paleta(
    fundo = Color(0xFF0B0F14),
    cartao = Color(0xFF161C24),
    cartaoAlto = Color(0xFF1E2630),
    borda = Color(0xFF2A333F),
    destaque = Color(0xFF2EE6C5), // teal do HavenHub
    sobreDestaque = Color(0xFF0B0F14),
    texto = Color(0xFFECE8E1),
    textoFraco = Color(0xFF8A95A3),
    perigo = Color(0xFFFF4655), // só desconto e derrota
)

val PaletaClara = Paleta(
    fundo = Color(0xFFF4F6F8),
    cartao = Color(0xFFFFFFFF),
    cartaoAlto = Color(0xFFEAEEF2),
    borda = Color(0xFFD5DCE3),
    destaque = Color(0xFF0A7C6A), // teal mais fechado, para contrastar no branco
    sobreDestaque = Color(0xFFFFFFFF),
    texto = Color(0xFF12181F),
    textoFraco = Color(0xFF5B6672),
    perigo = Color(0xFFD93A48),
)

val LocalPaleta = staticCompositionLocalOf { PaletaEscura }

// Mesmos nomes de antes, agora seguindo o tema atual (só dentro de @Composable).
// Código fora da composição (widgets, imagem de compartilhar, notificações) não usa estes:
// tem as próprias cores fixas no escuro.
val Fundo: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.fundo
val Cartao: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.cartao
val CartaoAlto: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.cartaoAlto
val Borda: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.borda
val Destaque: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.destaque
val SobreDestaque: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.sobreDestaque
val Texto: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.texto
val TextoFraco: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.textoFraco
val Perigo: Color @Composable @ReadOnlyComposable get() = LocalPaleta.current.perigo

private fun esquema(p: Paleta, escuro: Boolean) =
    if (escuro) {
        darkColorScheme(
            primary = p.destaque, onPrimary = p.sobreDestaque,
            background = p.fundo, onBackground = p.texto,
            surface = p.cartao, onSurface = p.texto,
            surfaceVariant = p.cartao, onSurfaceVariant = p.textoFraco,
            surfaceContainer = p.cartao, surfaceContainerHigh = p.cartaoAlto,
            error = p.perigo,
        )
    } else {
        lightColorScheme(
            primary = p.destaque, onPrimary = p.sobreDestaque,
            background = p.fundo, onBackground = p.texto,
            surface = p.cartao, onSurface = p.texto,
            surfaceVariant = p.cartao, onSurfaceVariant = p.textoFraco,
            surfaceContainer = p.cartao, surfaceContainerHigh = p.cartaoAlto,
            error = p.perigo,
        )
    }

/** Paleta do HavenHub: escura ou clara conforme [modo] (Sistema acompanha o aparelho). */
@Composable
fun TemaLoja(modo: ModoTema = ModoTema.Sistema, conteudo: @Composable () -> Unit) {
    val escuro = temaEscuro(modo, isSystemInDarkTheme())
    val paleta = if (escuro) PaletaEscura else PaletaClara
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val janela = (view.context as? Activity)?.window ?: return@SideEffect
            val ctl = WindowCompat.getInsetsController(janela, view)
            ctl.isAppearanceLightStatusBars = !escuro
            ctl.isAppearanceLightNavigationBars = !escuro
        }
    }
    CompositionLocalProvider(LocalPaleta provides paleta) {
        MaterialTheme(colorScheme = esquema(paleta, escuro), content = conteudo)
    }
}
