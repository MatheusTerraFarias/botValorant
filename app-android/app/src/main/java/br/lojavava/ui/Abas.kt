package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Abas da parte de baixo, na ordem em que aparecem. */
enum class Aba(val rotulo: String, val icone: ImageVector) {
    Loja("Loja", Icons.Outlined.Storefront),
    Desejos("Desejos", Icons.Outlined.StarBorder),
    Colecao("Coleção", Icons.Outlined.GridView),
    Historico("Histórico", Icons.Outlined.History),
    Perfil("Perfil", Icons.Outlined.Person),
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
                    icon = { Icon(aba.icone, contentDescription = aba.rotulo) },
                    label = { Text(aba.rotulo, fontSize = 11.sp, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Destaque,
                        selectedTextColor = Destaque,
                        unselectedIconColor = TextoFraco,
                        unselectedTextColor = TextoFraco,
                        indicatorColor = Destaque.copy(alpha = 0.14f),
                    ),
                )
            }
        }
    }
}
