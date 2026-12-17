package io.pureg.cleanyourtv.cleanyourtv

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Leitura de respostas HTTP com limite estrito de bytes, partilhada pelos pedidos
 * do catálogo remoto. O erro inclui sempre a origem e o limite para diagnóstico.
 */
internal object CleanYourTvBoundedReader {

    fun readUtf8(stream: InputStream, maxBytes: Int, source: String): String {
        require(maxBytes > 0) { "O limite de resposta deve ser positivo." }
        stream.use { input ->
            val out = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    throw SecurityException(
                        "Resposta de $source excede o limite de $maxBytes bytes " +
                            "(lidos $total bytes).",
                    )
                }
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
