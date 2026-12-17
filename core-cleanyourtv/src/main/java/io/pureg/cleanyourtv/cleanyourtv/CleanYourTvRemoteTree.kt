package io.pureg.cleanyourtv.cleanyourtv

import org.json.JSONObject

/**
 * Parser puro da resposta `git/trees/{ref}?recursive=1` do GitHub.
 *
 * A árvore do repositório upstream cresceu para mais de 1,4 MB (milhares de entradas),
 * pelo que o limite de resposta deve ser independente do limite dos catálogos JSON
 * declarativos.
 */
object CleanYourTvRemoteTree {

    fun parseFilesBySlug(treeJson: String): Map<String, List<String>> {
        val root = try {
            JSONObject(treeJson)
        } catch (error: Exception) {
            throw IllegalStateException(
                "Resposta da árvore do GitHub não é um JSON válido " +
                    "(${treeJson.length} caracteres): ${error.message}",
                error,
            )
        }
        val tree = root.optJSONArray("tree")
            ?: throw IllegalStateException("Resposta da árvore do GitHub sem o campo 'tree'.")

        val bySlug = LinkedHashMap<String, MutableList<String>>()
        for (i in 0 until tree.length()) {
            val item = tree.optJSONObject(i) ?: continue
            val path = item.optString("path")
            if (!path.startsWith("examples/")) continue
            val rest = path.removePrefix("examples/")
            val slashIdx = rest.indexOf('/')
            if (slashIdx <= 0) continue
            val slug = rest.substring(0, slashIdx)
            val fileName = rest.substring(slashIdx + 1)
            if ('/' !in fileName && fileName.startsWith("debloat") && fileName.endsWith(".txt")) {
                bySlug.getOrPut(slug) { ArrayList() }.add(fileName)
            }
        }
        if (bySlug.isEmpty()) {
            throw IllegalStateException(
                "A árvore do GitHub não contém perfis 'examples/<slug>/debloat*.txt'.",
            )
        }
        return bySlug
    }
}
