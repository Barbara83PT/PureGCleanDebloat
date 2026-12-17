package io.pureg.cleanyourtv.cleanyourtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class CleanYourTvBoundedReaderTest {

    @Test
    fun `le a arvore atual de 1_4 MB com o limite de 8 MB`() {
        val payload = ByteArray(1_428_014) { 0x61 }
        val text = CleanYourTvBoundedReader.readUtf8(
            ByteArrayInputStream(payload),
            CleanYourTvSyncRepository.MAX_TREE_RESPONSE_BYTES,
            "tree",
        )
        assertEquals(payload.size, text.length)
    }

    @Test
    fun `rejeita resposta acima do limite antigo de 512 KB com a origem no erro`() {
        val payload = ByteArray(600 * 1024) { 0x61 }
        val error = runCatching {
            CleanYourTvBoundedReader.readUtf8(
                ByteArrayInputStream(payload),
                512 * 1024,
                "https://api.github.com/repos/Gathin23/cleanyourtv/git/trees/main",
            )
        }.exceptionOrNull()

        assertTrue(error is SecurityException)
        assertTrue(error!!.message.orEmpty().contains("524288"))
        assertTrue(error.message.orEmpty().contains("api.github.com"))
    }

    @Test
    fun `aceita uma resposta exatamente no limite`() {
        val payload = ByteArray(64 * 1024) { 0x61 }
        val text = CleanYourTvBoundedReader.readUtf8(
            ByteArrayInputStream(payload),
            payload.size,
            "teste",
        )
        assertEquals(payload.size, text.length)
    }

    @Test
    fun `limite da arvore tem margem para o crescimento do upstream`() {
        assertTrue(CleanYourTvSyncRepository.MAX_TREE_RESPONSE_BYTES > 2 * 1024 * 1024)
        assertTrue(CleanYourTvSyncRepository.MAX_TREE_RESPONSE_BYTES > 1_428_014)
    }
}
