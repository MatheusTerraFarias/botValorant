package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.colecao.ArmaColecao
import br.lojavava.colecao.NOME_PADRAO
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import br.lojavava.colecao.NOMES_TIER
import br.lojavava.colecao.agruparPorTier
import br.lojavava.loja.SkinDetalhe
import br.lojavava.loja.TierConteudo
import coil.compose.AsyncImage

/**
 * Uma arma da Coleção: a skin equipada em destaque ("Equipada") e a grade das skins
 * que a pessoa tem dela (a padrão inclusa). Tocar numa skin abre a tela dela.
 * Não dá para equipar pelo app.
 */
@Composable
fun ArmaTela(arma: ArmaColecao, loadoutPronto: Boolean, tiers: Map<String, TierConteudo>, aoAbrirSkin: (String) -> Unit, aoVoltar: () -> Unit) {
    val forma = RoundedCornerShape(8.dp)
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().background(Fundo),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topo", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                IconButton(onClick = aoVoltar) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar", tint = Texto)
                }
                Column {
                    Text(
                        arma.nome,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Texto,
                    )
                    Text(textoSkins(arma.skins.size), color = TextoFraco, fontSize = 13.sp)
                }
            }
        }
        if (loadoutPronto) item(key = "equipada", span = { GridItemSpan(maxLineSpan) }) {
            Surface(color = CartaoAlto, shape = forma) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, Destaque, forma)
                        .clickable(enabled = arma.nivelEquipada != null) { arma.nivelEquipada?.let(aoAbrirSkin) }
                        .padding(16.dp),
                ) {
                    Text("EQUIPADA", color = Destaque, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Box(Modifier.fillMaxWidth().aspectRatio(2.6f).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        ImagemArma(arma.imagemEquipada)
                    }
                    Text(
                        arma.nomeEquipada,
                        color = Texto,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        for ((dev, skins) in agruparPorTier(arma.skins, tiers)) {
            val tier = tiers.values.firstOrNull { it.devName == dev }
            item(key = "titulo-${dev ?: "outras"}", span = { GridItemSpan(maxLineSpan) }) {
                val cor = tier?.cor?.let(::corTier) ?: TextoFraco
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    if (tier?.icone != null) {
                        AsyncImage(model = tier.icone, contentDescription = null, modifier = Modifier.size(18.dp), colorFilter = ColorFilter.tint(cor))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        (NOMES_TIER[dev] ?: "Outras").uppercase(),
                        color = cor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    )
                }
            }
            items(skins, key = { "skin-${it.nivel1}" }) { s ->
                CartaoSkinArma(
                    skin = s,
                    imagem = if (s.nivel1 == arma.skinPadrao) arma.imagemPadrao ?: s.imagem else s.imagem ?: arma.imagemPadrao,
                    equipada = loadoutPronto && s.nivel1 == arma.nivelEquipada,
                    raridade = raridadeDe(s, tiers),
                ) { aoAbrirSkin(s.nivel1) }
            }
        }
    }
}

/** `highlightColor` da Riot (RRGGBBAA) → cor; formato inesperado → null. */
private fun corTier(hex: String): Color? =
    hex.takeIf { it.length == 8 }?.toLongOrNull(16)?.let { Color(((it shr 8) or ((it and 0xFF) shl 24)).toInt()) }

@Composable
private fun CartaoSkinArma(skin: SkinDetalhe, imagem: String?, equipada: Boolean, raridade: Raridade? = null, aoTocar: () -> Unit) {
    val forma = FormaCartaoPequeno
    val base = Modifier.fillMaxWidth()
    Surface(color = Cartao, shape = forma, modifier = Modifier.entrada().brilhoRaridade(raridade, forma)) {
        Column(
            (if (equipada) base.border(1.5.dp, Destaque, forma) else base)
                .clickable(onClick = aoTocar)
                .padding(10.dp),
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(2.4f), contentAlignment = Alignment.Center) {
                ImagemArma(imagem)
            }
            Text(
                skin.nome.takeIf { it.isNotBlank() } ?: NOME_PADRAO,
                color = Texto,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (equipada) {
                Text("Equipada", color = Destaque, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
