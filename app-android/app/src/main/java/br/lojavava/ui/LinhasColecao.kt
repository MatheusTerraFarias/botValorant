package br.lojavava.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.lojavava.colecao.ProgressoLinha
import br.lojavava.colecao.textoProgresso
import br.lojavava.loja.SkinDetalhe
import coil.compose.AsyncImage

private enum class FiltroLinha(val rotulo: String) {
    Todas("Todas"),
    Quase("Faltam 1 ou 2"),
    Completas("Completas"),
}

/**
 * Coleção > Linhas: cada linha de skins (Reaver, Oni…) em que você tem alguma, com "4 de 6 skins" e
 * uma barra; tocar abre a lista da linha (as que você tem e as que faltam) e de lá a skin.
 * [linhas] null = ainda carregando o catálogo.
 */
@Composable
internal fun LinhasColecao(linhas: List<ProgressoLinha>?, aoAbrirSkin: (String) -> Unit) {
    if (linhas == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    var filtro by rememberSaveable { mutableStateOf(FiltroLinha.Todas) }
    var aberta by rememberSaveable { mutableStateOf<String?>(null) }
    val visiveis = remember(linhas, filtro) {
        when (filtro) {
            FiltroLinha.Todas -> linhas
            FiltroLinha.Quase -> linhas.filter { !it.completa && it.faltam.size <= 2 }
            FiltroLinha.Completas -> linhas.filter { it.completa }
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "resumo") {
            val completas = linhas.count { it.completa }
            Text(
                "${linhas.size} ${if (linhas.size == 1) "linha começada" else "linhas começadas"} · $completas ${if (completas == 1) "completa" else "completas"}",
                color = TextoFraco,
                fontSize = 13.sp,
            )
        }
        item(key = "filtros") {
            ChipsLinha(FiltroLinha.entries.map { it to it.rotulo }, filtro) { filtro = it }
        }
        if (visiveis.isEmpty()) {
            item(key = "vazio") {
                Text(
                    "Nenhuma linha nesse filtro",
                    color = TextoFraco,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                )
            }
        }
        items(visiveis, key = { "linha-${it.pacote.chave}" }) { p ->
            CartaoLinha(p, aberta == p.pacote.chave, aoAbrirSkin) {
                aberta = if (aberta == p.pacote.chave) null else p.pacote.chave
            }
        }
    }
}

@Composable
private fun CartaoLinha(p: ProgressoLinha, aberta: Boolean, aoAbrirSkin: (String) -> Unit, aoTocar: () -> Unit) {
    val forma = FormaCartao
    val cor = if (p.completa) Destaque else Texto
    Surface(color = Cartao, shape = forma, modifier = Modifier.entrada().fillMaxWidth().clip(forma).faixaDestaque(if (p.completa) Destaque else AcentoVal)) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.clickable(onClick = aoTocar).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.pacote.nome.uppercase(), color = cor, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(textoProgresso(p) + if (p.completa) " · completa" else "", color = TextoFraco, fontSize = 12.sp)
                    }
                    TextoContado(
                        (p.fracao * 100).toInt().toDouble(),
                        { "${Math.round(it)}%" },
                        if (p.completa) Destaque else Texto,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )
                }
                BarraInclinada(p.fracao, if (p.completa) Destaque else AcentoVal, Modifier.padding(top = 8.dp))
            }
            if (aberta) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    p.tenho.forEach { s -> LinhaSkinDaLinha(s, tem = true) { aoAbrirSkin(s.nivel1) } }
                    p.faltam.forEach { s -> LinhaSkinDaLinha(s, tem = false) { aoAbrirSkin(s.nivel1) } }
                }
            }
        }
    }
}

@Composable
private fun LinhaSkinDaLinha(s: SkinDetalhe, tem: Boolean, aoTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = aoTocar)
            .background(CartaoAlto.copy(alpha = 0.5f)).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(64.dp).height(30.dp).alpha(if (tem) 1f else 0.45f), contentAlignment = Alignment.Center) {
            s.imagem?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f)) {
            Text(s.nome, color = if (tem) Texto else TextoFraco, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.arma, color = TextoFraco, fontSize = 11.sp)
        }
        Text(
            if (tem) "você tem" else "falta",
            color = if (tem) Destaque else Perigo,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
