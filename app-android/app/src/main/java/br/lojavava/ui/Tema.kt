package br.lojavava.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Fundo = Color(0xFF0F1923)
val Cartao = Color(0xFF1F2731)
val Vermelho = Color(0xFFFF4655) // vermelho do Valorant
val Verde = Color(0xFF1B8A5A) // faixa de atualização
val Texto = Color(0xFFECE8E1)
val TextoFraco = Texto.copy(alpha = 0.6f)

private val Esquema = darkColorScheme(
    primary = Vermelho,
    onPrimary = Color.White,
    background = Fundo,
    onBackground = Texto,
    surface = Cartao,
    onSurface = Texto,
    surfaceVariant = Cartao,
    onSurfaceVariant = TextoFraco,
    surfaceContainer = Cartao,
    surfaceContainerHigh = Cartao,
    error = Vermelho,
)

/** Sempre escuro, nas cores do Valorant. */
@Composable
fun TemaLoja(conteudo: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Esquema, content = conteudo)
}
