package br.lojavava.loja

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaisTest {
    private fun skin(nivel1: String, armaId: String = "w-vandal", skinId: String = "s-$nivel1", tier: String = "", outros: List<String> = emptyList()) =
        SkinDetalhe(nivel1, nivel1, null, emptyList(), emptyList(), "Arma", outrosNiveis = outros, skinId = skinId, armaId = armaId, tierConteudo = tier)

    private val armas = mapOf(
        "w-vandal" to ArmaCatalogo("w-vandal", "Vandal", "Rifles", null, "s-padrao-vandal"),
        "w-faca" to ArmaCatalogo("w-faca", "Faca", "Corpo a corpo", null, "s-padrao-faca"),
    )

    @Test
    fun taxaPadraoEhOPacoteDe5350() {
        assertEquals(199.90 / 5350, TAXA_PADRAO, 1e-12)
        assertEquals("≈ R$ 66,32", textoReais(1775, TAXA_PADRAO))
    }

    @Test
    fun converteVpEmReaisComDuasCasasEmPtBr() {
        assertEquals(66.385, reais(1775, 0.0374)!!, 1e-9)
        assertEquals("≈ R$ 37,40", textoReais(1000, 0.0374))
        assertEquals("≈ R$ 9,72", textoReais(260, 0.0374))
        assertEquals("≈ R$ 1.234,57", textoReais(1, 1234.567))
        assertEquals("≈ R$ 0,00", textoReais(0, 0.0374))
    }

    @Test
    fun taxaZeroOuAusenteEscondeOsReais() {
        assertNull(reais(1775, 0.0))
        assertNull(reais(1775, null))
        assertNull(reais(1775, -1.0))
        assertNull(reais(1775, Double.NaN))
        assertNull(textoReais(1775, 0.0))
        assertNull(textoReais(1775, null))
    }

    @Test
    fun taxaGuardadaAusenteUsaPadraoEZeroOuVazioEsconde() {
        assertEquals(TAXA_PADRAO, lerTaxa(null)!!, 1e-12)
        assertNull(lerTaxa("0"))
        assertNull(lerTaxa(""))
        assertNull(lerTaxa("lixo"))
        assertEquals(0.0374, lerTaxa("0.0374")!!, 1e-12)
    }

    @Test
    fun campoDeMilVpViraTaxaPorVp() {
        assertEquals(0.03736, taxaDoCampoMil("37,36")!!, 1e-12)
        assertEquals(0.03736, taxaDoCampoMil(" R$ 37.36 ")!!, 1e-12)
        assertEquals(1.2345, taxaDoCampoMil("1.234,50")!!, 1e-12)
        assertNull(taxaDoCampoMil(""))
        assertNull(taxaDoCampoMil("0"))
        assertNull(taxaDoCampoMil("0,00"))
        assertNull(taxaDoCampoMil("abc"))
        assertEquals("37,36", campoMil(TAXA_PADRAO))
        assertEquals("", campoMil(null))
    }

    @Test
    fun precoPeloTierDeConteudo() {
        assertEquals(875, precoDoTier("Select"))
        assertEquals(1275, precoDoTier("Deluxe"))
        assertEquals(1775, precoDoTier("Premium"))
        assertEquals(2175, precoDoTier("Exclusive"))
        assertEquals(2475, precoDoTier("Ultra"))
        assertNull(precoDoTier("Outro"))
    }

    @Test
    fun precosEstimadosComFacaEmDobroESemPadrao() {
        val tiers = mapOf("ct-p" to "Premium", "ct-u" to "Ultra")
        val detalhes = listOf(
            skin("v1", tier = "ct-p"),
            skin("f1", armaId = "w-faca", tier = "ct-u"),
            skin("padrao", skinId = "s-padrao-vandal", tier = "ct-p"),
            skin("sem-tier"),
            skin("tier-desconhecido", tier = "ct-x"),
        )
        assertEquals(mapOf("v1" to 1775, "f1" to 4950), montarPrecos(detalhes, armas, tiers))
    }

    @Test
    fun somaDaColecaoSemPasseSemRepetirNiveis() {
        val detalhes = mapOf(
            "v1" to skin("v1", outros = listOf("v1-2", "v1-3")),
            "v2" to skin("v2"),
            "passe" to skin("passe"),
            "f1" to skin("f1", armaId = "w-faca"),
        )
        val precos = mapOf("v1" to 1775, "v2" to 875, "passe" to 1275, "f1" to 4350)
        val colecao = setOf("v1", "V1-2", "v1-3", "v2", "passe", "f1", "desconhecida")
        assertEquals(1775 + 875 + 4350, estimarGasto(colecao, detalhes, precos, setOf("passe")))
        assertEquals(0, estimarGasto(emptySet(), detalhes, precos, emptySet()))
    }

    @Test
    fun totalDoPacoteSomaSoAsComPreco() {
        val skins = listOf(skin("v1"), skin("v2"), skin("x"))
        assertEquals(2650, totalPacote(skins, mapOf("v1" to 1775, "v2" to 875)))
        assertNull(totalPacote(skins, emptyMap()))
    }

    @Test
    fun textoDoGasto() {
        assertEquals("≈ 23.450 VP · ≈ R$ 876,10 (estimativa)", textoGasto(23450, 876.10 / 23450))
        assertEquals("≈ 23.450 VP (estimativa)", textoGasto(23450, null))
    }

    @Test
    fun linhaDaCarteiraComReais() {
        assertEquals("VP 260 ≈ R$ 9,72", textoVpReais(260, 0.0374))
        assertEquals("VP 260", textoVpReais(260, null))
    }
}
