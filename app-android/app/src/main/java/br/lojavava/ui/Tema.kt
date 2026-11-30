package br.lojavava.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Vermelho = Color(0xFFFF4655) // vermelho do Valorant

private val Escuro = darkColorScheme(
    primary = Vermelho,
    onPrimary = Color.White,
    background = Color(0xFF0F1923),
    surface = Color(0xFF1B2733),
)

private val Claro = lightColorScheme(
    primary = Vermelho,
    onPrimary = Color.White,
)

@Composable
fun TemaLoja(conteudo: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Escuro else Claro,
        content = conteudo,
    )
}
