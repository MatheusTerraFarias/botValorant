package br.lojavava.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Fundo = Color(0xFF0B0F14)
val Cartao = Color(0xFF161C24)
val CartaoAlto = Color(0xFF1E2630)
val Borda = Color(0xFF2A333F)
val Destaque = Color(0xFF2EE6C5) // teal do HavenHub
val Texto = Color(0xFFECE8E1)
val TextoFraco = Color(0xFF8A95A3)
val Perigo = Color(0xFFFF4655) // só desconto e derrota

private val Esquema = darkColorScheme(
    primary = Destaque,
    onPrimary = Fundo,
    background = Fundo,
    onBackground = Texto,
    surface = Cartao,
    onSurface = Texto,
    surfaceVariant = Cartao,
    onSurfaceVariant = TextoFraco,
    surfaceContainer = Cartao,
    surfaceContainerHigh = CartaoAlto,
    error = Perigo,
)

/** Sempre escuro, na paleta do HavenHub. */
@Composable
fun TemaLoja(conteudo: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Esquema, content = conteudo)
}
