package br.lojavava.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * Topo da Loja e do Perfil: card equipado (quadrado com borda [Destaque]), nick e
 * [subtitulo]. Sem [cardUrl] ou se a imagem falhar, não desenha o quadrado.
 * [acoes] fica à direita (menu ⋮, "Atualizar"...).
 */
@Composable
fun TopoJogador(
    nick: String,
    cardUrl: String?,
    subtitulo: String,
    modifier: Modifier = Modifier,
    tamanhoCard: Dp = 44.dp,
    acoes: @Composable RowScope.() -> Unit = {},
) {
    var falhou by remember(cardUrl) { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (cardUrl != null && !falhou) {
            val forma = RoundedCornerShape(8.dp)
            AsyncImage(
                model = cardUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { falhou = true },
                modifier = Modifier
                    .size(tamanhoCard)
                    .clip(forma)
                    .border(2.dp, Destaque, forma),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                nick,
                style = if (tamanhoCard > 48.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Texto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitulo,
                color = TextoFraco,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        acoes()
    }
}
