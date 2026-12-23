package br.lojavava.galera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GalerasTest {
    private val a = Galera("a", "Turma A", true, "ABCD2345")
    private val b = Galera("b", "Turma B", false)

    @Test
    fun escolheASalvaDepoisAPrincipalDepoisAPrimeira() {
        assertEquals(b, escolherGalera("b", true, listOf(a, b)))
        assertNull(escolherGalera(null, true, listOf(a, b)))
        assertNull(escolherGalera("saiu", true, listOf(a)))
        assertEquals(a, escolherGalera("saiu", false, listOf(a, b)))
        assertNull(escolherGalera(null, false, emptyList()))
    }

    @Test
    fun soAceitaOLinkDoConvite() {
        assertEquals("ABCD2345", codigoDoLink("havenhub://convite/abcd2345"))
        for (l in listOf(null, "havenhub://convite/", "havenhub://convite/abc", "havenhub://outra/ABCD2345", "https://x.com/convite/ABCD2345", "havenhub://convite/ABCD2345?x=1")) {
            assertNull(codigoDoLink(l))
        }
    }

    @Test
    fun conviteLevaOLinkEOCodigo() {
        val t = textoDoConvite(a, "https://site")
        assertEquals(true, "https://site/convite/ABCD2345" in t && "ABCD-2345" in t && "Turma A" in t)
    }
}
