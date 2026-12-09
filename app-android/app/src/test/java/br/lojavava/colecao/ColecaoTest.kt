package br.lojavava.colecao

import br.lojavava.dados.FonteRiot
import br.lojavava.loja.ArmaCatalogo
import br.lojavava.loja.ORDEM_CATEGORIAS
import br.lojavava.loja.SkinDetalhe
import br.lojavava.loja.Variacao
import br.lojavava.perfil.ArmaEquipada
import br.lojavava.perfil.Loadout
import br.lojavava.riot.CookieExpirado
import br.lojavava.riot.RiotHttp
import br.lojavava.riot.SessaoRiot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

private fun json(texto: String): JsonObject = Json.parseToJsonElement(texto).jsonObject

private fun skin(id: String, nome: String, arma: String, outros: List<String> = emptyList()) =
    SkinDetalhe(id, nome, null, emptyList(), emptyList(), arma, outros)

private val ENTITLEMENTS = """
    {"ItemTypeID":"e7c63390-eda7-46e0-bb7a-a6abdacd2433",
     "Entitlements":[
       {"TypeID":"x","ItemID":"AAAA-1"},
       {"TypeID":"x","ItemID":"bbbb-2"}
     ]}
""".trimIndent()

private class RiotFalso(
    val respostas: MutableList<() -> JsonObject>,
    val erroSessao: Exception? = null,
) : FonteRiot {
    val sessoesAbertas = mutableListOf<String>()
    val caminhos = mutableListOf<String>()
    override suspend fun abrirSessao(ssid: String): SessaoRiot {
        sessoesAbertas += ssid
        erroSessao?.let { throw it }
        return SessaoRiot("TOK2", "ENT", "PUUID", "v", "SSID-NOVO")
    }
    override suspend fun loja(s: SessaoRiot) = JsonObject(emptyMap())
    override suspend fun carteira(s: SessaoRiot) = JsonObject(emptyMap())
    override suspend fun get(s: SessaoRiot, caminho: String): JsonObject {
        caminhos += caminho
        return respostas.removeAt(0)()
    }
}

private val SESSAO = SessaoRiot("TOK", "ENT", "PUUID", "v", "SSID")

private fun skinArma(
    nivel1: String,
    nome: String,
    armaId: String,
    skinId: String,
    imagem: String? = "http://i/$skinId.png",
    cores: List<Pair<String, String?>> = emptyList(),
    outros: List<String> = emptyList(),
) = SkinDetalhe(
    nivel1, nome, imagem, emptyList(), cores.map { Variacao(nome, it.second, null) }, "arma-$armaId", outros,
    skinId = skinId, armaId = armaId, coresIds = cores.map { it.first },
)

private val ARMAS = mapOf(
    "faca" to ArmaCatalogo("faca", "Faca", "Corpo a corpo", "http://i/faca.png", "sk-faca"),
    "classic" to ArmaCatalogo("classic", "Classic", "Pistolas", "http://i/classic.png", "sk-classic"),
    "vandal" to ArmaCatalogo("vandal", "Vandal", "Rifles", "http://i/vandal.png", "sk-vandal"),
    "phantom" to ArmaCatalogo("phantom", "Phantom", "Rifles", "http://i/phantom.png", null),
    "spectre" to ArmaCatalogo("spectre", "Spectre", "SMGs", null, null),
)

private val DETALHES = listOf(
    skinArma("lv-vandal", "Vandal Padrão", "vandal", "sk-vandal", imagem = null),
    skinArma(
        "lv-reaver", "Reaver Vandal", "vandal", "sk-reaver",
        cores = listOf("ch-r1" to "http://i/r1.png", "ch-r2" to "http://i/r2.png"),
        outros = listOf("lv-reaver-2"),
    ),
    skinArma("lv-prime", "Prime Vandal", "vandal", "sk-prime"),
    skinArma("lv-oni", "Oni Phantom", "phantom", "sk-oni"),
    skinArma("lv-faca", "Faca Padrão", "faca", "sk-faca", imagem = null),
    skinArma("lv-classic", "Classic Padrão", "classic", "sk-classic", imagem = null),
).associateBy { it.nivel1 }

private fun equipada(arma: String, skin: String, chroma: String? = null) =
    arma to ArmaEquipada(arma, skin, null, chroma)

class ColecaoTest {
    @Test
    fun `equipada achada pelo SkinID usa a imagem da cor equipada`() {
        val loadout = Loadout(null, mapOf(equipada("vandal", "sk-reaver", "ch-r2")))
        val vandal = montarColecao(setOf("lv-reaver"), DETALHES, ARMAS, loadout)
            .flatMap { it.second }.first { it.armaId == "vandal" }
        assertEquals("Reaver Vandal", vandal.nomeEquipada)
        assertEquals("http://i/r2.png", vandal.imagemEquipada)
        assertEquals("lv-reaver", vandal.nivelEquipada)
    }

    @Test
    fun `cor base ou desconhecida usa a imagem da skin`() {
        for (cor in listOf("ch-r1", "ch-outra", null)) {
            val loadout = Loadout(null, mapOf(equipada("vandal", "sk-reaver", cor)))
            val vandal = montarColecao(emptySet(), DETALHES, ARMAS, loadout)
                .flatMap { it.second }.first { it.armaId == "vandal" }
            assertEquals("http://i/sk-reaver.png", vandal.imagemEquipada)
        }
    }

    @Test
    fun `sem skin conhecida ou sem loadout mostra a padrao com a imagem da arma`() {
        val desconhecida = Loadout(null, mapOf(equipada("vandal", "sk-sumiu")))
        for (loadout in listOf(desconhecida, null)) {
            val vandal = montarColecao(emptySet(), DETALHES, ARMAS, loadout)
                .flatMap { it.second }.first { it.armaId == "vandal" }
            assertEquals("http://i/vandal.png", vandal.imagemEquipada)
            assertEquals("Vandal Padrão", vandal.nomeEquipada)
            assertEquals("lv-vandal", vandal.nivelEquipada)
        }
        // arma sem skin padrão no catálogo: nome "Padrão", imagem da arma (ou null)
        val phantom = montarColecao(emptySet(), DETALHES, ARMAS, null)
            .flatMap { it.second }.first { it.armaId == "phantom" }
        assertEquals("Padrão", phantom.nomeEquipada)
        assertEquals("http://i/phantom.png", phantom.imagemEquipada)
        assertEquals(null, phantom.nivelEquipada)
    }

    @Test
    fun `equipada padrao usa a imagem da arma`() {
        val loadout = Loadout(null, mapOf(equipada("faca", "sk-faca", "ch-faca")))
        val faca = montarColecao(emptySet(), DETALHES, ARMAS, loadout)
            .flatMap { it.second }.first { it.armaId == "faca" }
        assertEquals("http://i/faca.png", faca.imagemEquipada)
        assertEquals("Faca Padrão", faca.nomeEquipada)
    }

    @Test
    fun `contagem inclui a padrao e conta niveis como a mesma skin`() {
        val c = montarColecao(setOf("lv-reaver", "lv-reaver-2", "lv-prime", "lv-oni", "zz"), DETALHES, ARMAS, null)
        val porArma = c.flatMap { it.second }.associateBy { it.armaId }
        assertEquals(
            listOf("Vandal Padrão", "Prime Vandal", "Reaver Vandal"),
            porArma.getValue("vandal").skins.map { it.nome },
        )
        assertEquals(listOf("Oni Phantom"), porArma.getValue("phantom").skins.map { it.nome })
        assertEquals(listOf("Faca Padrão"), porArma.getValue("faca").skins.map { it.nome })
        assertEquals(emptyList<String>(), porArma.getValue("spectre").skins.map { it.nome })
        assertEquals(3, contarSkinsColecao(c))
    }

    @Test
    fun `categorias na ordem do jogo e armas por nome`() {
        val c = montarColecao(emptySet(), DETALHES, ARMAS, null)
        assertEquals(listOf("Rifles", "SMGs", "Pistolas", "Corpo a corpo"), c.map { it.first })
        assertEquals(listOf("Phantom", "Vandal"), c.first().second.map { it.nome })
        assertEquals(listOf("Rifles", "SMGs", "Escopetas", "Pesadas", "Snipers", "Pistolas", "Corpo a corpo"), ORDEM_CATEGORIAS)
    }

    @Test
    fun `parse com dois itens em minusculas`() {
        assertEquals(setOf("aaaa-1", "bbbb-2"), parseColecao(json(ENTITLEMENTS)))
    }

    @Test
    fun `parse vazio da vazio`() {
        assertEquals(emptySet<String>(), parseColecao(json("""{"Entitlements":[]}""")))
        assertEquals(emptySet<String>(), parseColecao(json("""{}""")))
    }

    @Test
    fun `agrupa por arma e id desconhecido vai para Outras`() {
        val detalhes = mapOf(
            "v1" to skin("v1", "Vandal Reaver", "Vandal"),
            "v2" to skin("v2", "Vandal Prime", "Vandal"),
            "p1" to skin("p1", "Phantom Oni", "Phantom"),
        )
        val g = agruparPorArma(setOf("v2", "v1", "p1", "zz"), detalhes)
        assertEquals(listOf("Phantom", "Vandal", "Outras"), g.keys.toList())
        assertEquals(listOf("Vandal Prime", "Vandal Reaver"), g.getValue("Vandal").map { it.nome })
        assertEquals(listOf("zz"), g.getValue("Outras").map { it.nivel1 })
    }

    @Test
    fun `niveis 2 em diante contam como a mesma skin`() {
        val detalhes = mapOf("v1" to skin("v1", "Vandal Reaver", "Vandal", listOf("v1-2", "v1-3")))
        val g = agruparPorArma(setOf("v1", "v1-2", "v1-3"), detalhes)
        assertEquals(mapOf("Vandal" to listOf(detalhes.getValue("v1"))), g)
        assertEquals(1, contarSkins(g))
    }

    @Test
    fun `possui pelo nivel 1 ignorando maiusculas`() {
        assertTrue(possui(setOf("aaaa-1"), "AAAA-1"))
    }

    @Test
    fun `busca filtra por nome ou arma`() {
        val detalhes = mapOf(
            "v1" to skin("v1", "Reaver", "Vandal"),
            "p1" to skin("p1", "Oni", "Phantom"),
        )
        val g = agruparPorArma(setOf("v1", "p1"), detalhes)
        assertEquals(listOf("Phantom"), filtrarColecao(g, "oni").keys.toList())
        assertEquals(listOf("Vandal"), filtrarColecao(g, "vand").keys.toList())
        assertEquals(g, filtrarColecao(g, " "))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ColecaoViewModelTest {
    private val despachante = StandardTestDispatcher()

    @Before
    fun preparar() = Dispatchers.setMain(despachante)

    @After
    fun encerrar() = Dispatchers.resetMain()

    private var ssidGuardado: String? = "SSID"

    private fun vm(riot: RiotFalso, sessao: SessaoRiot? = SESSAO) = ColecaoViewModel(
        riot,
        lerSsid = { ssidGuardado },
        guardarSsid = { ssidGuardado = it },
        sessaoAtual = { sessao },
    )

    @Test
    fun usaSessaoDaLoja() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ json(ENTITLEMENTS) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoColecao.Pronta(setOf("aaaa-1", "bbbb-2")), v.estado.value)
        assertEquals(emptyList<String>(), riot.sessoesAbertas)
        assertEquals(
            listOf("store/v1/entitlements/PUUID/e7c63390-eda7-46e0-bb7a-a6abdacd2433"),
            riot.caminhos,
        )
    }

    @Test
    fun tokenVencidoAbreSessaoNovaUmaVez() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ throw RiotHttp(401, "store") }, { json(ENTITLEMENTS) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoColecao.Pronta(setOf("aaaa-1", "bbbb-2")), v.estado.value)
        assertEquals(listOf("SSID"), riot.sessoesAbertas)
        assertEquals("SSID-NOVO", ssidGuardado)
    }

    @Test
    fun semSessaoDaLojaAbreUma() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ json(ENTITLEMENTS) }))
        val v = vm(riot, sessao = null)
        v.carregar(1)
        advanceUntilIdle()
        assertTrue(v.estado.value is EstadoColecao.Pronta)
        assertEquals(listOf("SSID"), riot.sessoesAbertas)
    }

    @Test
    fun cookieExpiradoViraLoginExpirou() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ throw RiotHttp(400, "store") }), erroSessao = CookieExpirado())
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(EstadoColecao.LoginExpirou, v.estado.value)
    }

    @Test
    fun outraFalhaViraErroSemRetentar() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ throw IOException("rede") }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        assertTrue(v.estado.value is EstadoColecao.Erro)
        assertEquals(emptyList<String>(), riot.sessoesAbertas)
    }

    @Test
    fun carregaUmaVezPorSessao() = runTest(despachante) {
        val riot = RiotFalso(mutableListOf({ json(ENTITLEMENTS) }, { json(ENTITLEMENTS) }))
        val v = vm(riot)
        v.carregar(1)
        advanceUntilIdle()
        v.carregar(1)
        advanceUntilIdle()
        assertEquals(1, riot.caminhos.size)
        v.carregar(2)
        advanceUntilIdle()
        assertEquals(2, riot.caminhos.size)
    }
}

class TierColecaoTest {
    private fun sk(id: String, tier: String) = SkinDetalhe(id, id, null, emptyList(), emptyList(), "Vandal", tierConteudo = tier)

    @Test
    fun agrupaPorRaridadeNaOrdemEOutrasPorUltimo() {
        val tiers = mapOf("u" to br.lojavava.loja.TierConteudo("Ultra", null, null), "s" to br.lojavava.loja.TierConteudo("Select", null, null))
        val r = agruparPorTier(listOf(sk("a", ""), sk("b", "s"), sk("c", "u")), tiers)
        assertEquals(listOf("Ultra", "Select", null), r.map { it.first })
    }
}
