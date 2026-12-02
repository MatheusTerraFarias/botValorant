package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Abas da parte de baixo, na ordem em que aparecem. */
enum class Aba(val rotulo: String, val icone: String) {
    Loja("Loja", "🛒"),
    Desejos("Desejos", "⭐"),
    Colecao("Coleção", "🎒"),
    Historico("Histórico", "📅"),
    Perfil("Perfil", "👤"),
}

/** Conteúdo da [atual] em cima e a barra de abas embaixo. */
@Composable
fun Abas(atual: Aba, aoEscolher: (Aba) -> Unit, conteudo: @Composable (Aba) -> Unit) {
    Column(Modifier.fillMaxSize().background(Fundo)) {
        Box(Modifier.weight(1f).fillMaxWidth()) { conteudo(atual) }
        NavigationBar(containerColor = Cartao, tonalElevation = 0.dp) {
            Aba.entries.forEach { aba ->
                NavigationBarItem(
                    selected = aba == atual,
                    onClick = { aoEscolher(aba) },
                    icon = { Text(aba.icone, fontSize = 18.sp) },
                    label = { Text(aba.rotulo, fontSize = 11.sp, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = Vermelho,
                        unselectedTextColor = TextoFraco,
                        indicatorColor = Vermelho.copy(alpha = 0.2f),
                    ),
                )
            }
        }
    }
}

/** Aba que ainda não ficou pronta. */
@Composable
fun EmBreve(titulo: String) {
    Column(
        Modifier.fillMaxSize().background(Fundo).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            titulo,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Texto,
            textAlign = TextAlign.Center,
        )
        Text("Em breve", color = TextoFraco, textAlign = TextAlign.Center)
    }
}
