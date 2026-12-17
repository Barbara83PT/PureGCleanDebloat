package io.pureg.cleanyourtv.cleanyourtv

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanYourTvRemoteTreeTest {

    @Test
    fun `agrupa apenas debloat txt em examples por slug`() {
        val tree = JSONObject().put(
            "tree",
            JSONArray().apply {
                put(entry("examples/foo/debloat.txt"))
                put(entry("examples/foo/debloat-safe.txt"))
                put(entry("examples/foo/README.md"))
                put(entry("examples/foo/tv.json"))
                put(entry("examples/bar/debloat.txt"))
                put(entry("examples/nested/dir/debloat.txt"))
                put(entry("debloat.txt"))
                put(entry("src/examples/foo/debloat.txt"))
            },
        )

        val parsed = CleanYourTvRemoteTree.parseFilesBySlug(tree.toString())

        assertEquals(listOf("bar", "foo"), parsed.keys.sorted())
        assertEquals(listOf("debloat.txt", "debloat-safe.txt"), parsed["foo"])
        assertEquals(listOf("debloat.txt"), parsed["bar"])
    }

    @Test
    fun `processa uma arvore do tamanho atual do upstream`() {
        val tree = JSONObject().put(
            "tree",
            JSONArray().apply {
                for (index in 0 until 6000) {
                    put(entry("examples/device-$index/debloat.txt"))
                    put(entry("examples/device-$index/tv.json"))
                }
            },
        )
        val json = tree.toString()
        assertTrue(json.toByteArray(Charsets.UTF_8).size > 512 * 1024)

        val parsed = CleanYourTvRemoteTree.parseFilesBySlug(json)

        assertEquals(6000, parsed.size)
        assertEquals(listOf("debloat.txt"), parsed["device-0"])
    }

    @Test
    fun `rejeita json invalido com mensagem diagnostica`() {
        val error = runCatching {
            CleanYourTvRemoteTree.parseFilesBySlug("<html>erro</html>")
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertTrue(error!!.message.orEmpty().contains("JSON"))
    }

    @Test
    fun `rejeita resposta sem campo tree`() {
        val error = runCatching {
            CleanYourTvRemoteTree.parseFilesBySlug("""{"sha":"abc"}""")
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertTrue(error!!.message.orEmpty().contains("tree"))
    }

    @Test
    fun `rejeita arvore sem perfis debloat`() {
        val tree = JSONObject().put(
            "tree",
            JSONArray().apply {
                put(entry("README.md"))
                put(entry("examples/foo/tv.json"))
            },
        )
        val error = runCatching {
            CleanYourTvRemoteTree.parseFilesBySlug(tree.toString())
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertTrue(error!!.message.orEmpty().contains("debloat"))
    }

    private fun entry(path: String): JSONObject = JSONObject()
        .put("path", path)
        .put("type", "blob")
}
