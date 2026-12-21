package br.lojavava.colecao

import br.lojavava.desejos.PACOTE_OUTRAS
import br.lojavava.desejos.Pacote
import br.lojavava.loja.SkinDetalhe

/**
 * Quanto de uma linha de skins (tema, ex.: "Reaver") o jogador já tem: [tenho] e [faltam] são as
 * skins do [pacote], na ordem dele. Skin de nível 2 em diante da coleção conta como a skin dele.
 */
data class ProgressoLinha(val pacote: Pacote, val tenho: List<SkinDetalhe>, val faltam: List<SkinDetalhe>) {
    val total: Int get() = tenho.size + faltam.size
    val completa: Boolean get() = faltam.isEmpty() && tenho.isNotEmpty()

    /** 0..1; linha sem skins vale 0. */
    val fracao: Float get() = if (total == 0) 0f else tenho.size.toFloat() / total
}

/** Se alguma das [ids] da coleção é um nível da [skin] (o 1 ou [SkinDetalhe.outrosNiveis]). */
fun temSkin(ids: Set<String>, skin: SkinDetalhe): Boolean =
    skin.nivel1.lowercase() in ids || skin.outrosNiveis.any { it.lowercase() in ids }

/**
 * Progresso de cada linha de [pacotes] com pelo menos uma skin sua ([ids] = coleção, minúsculos).
 * O grupo sintético "Outras" fica de fora (não é uma linha). Ordem: as mais completas primeiro
 * (fração maior), depois as com mais skins, depois por nome; as completas vão para o fim.
 */
fun progressoPorLinha(pacotes: List<Pacote>, ids: Set<String>): List<ProgressoLinha> {
    val minusculas = ids.map { it.lowercase() }.toSet()
    return pacotes
        .filter { !it.sintetico && it.nome != PACOTE_OUTRAS }
        .map { p ->
            val (tenho, faltam) = p.skins.partition { temSkin(minusculas, it) }
            ProgressoLinha(p, tenho, faltam)
        }
        .filter { it.tenho.isNotEmpty() }
        .sortedWith(
            compareBy<ProgressoLinha> { it.completa }
                .thenByDescending { it.fracao }
                .thenByDescending { it.total }
                .thenBy { it.pacote.nome.lowercase() },
        )
}

/** "4 de 6 skins". */
fun textoProgresso(p: ProgressoLinha): String =
    "${p.tenho.size} de ${p.total} ${if (p.total == 1) "skin" else "skins"}"
