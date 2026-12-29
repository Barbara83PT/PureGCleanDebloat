package io.pureg.cleanyourtv.updater

import io.pureg.cleanyourtv.ui.CompanionUpdatesPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GitHubUpdaterTest {

    @Test
    fun `comparador de versões reconhece v1_1_0 superior a 1_0_0-debloat`() {
        assertTrue(GitHubVersionComparator.isRemoteNewer("1.0.0-debloat", "v1.1.0"))
        assertTrue(GitHubVersionComparator.isRemoteNewer("1.0.0-debloat", "1.0.1"))
        assertFalse(GitHubVersionComparator.isRemoteNewer("1.0.0-debloat", "v1.0.0"))
        assertFalse(GitHubVersionComparator.isRemoteNewer("1.2.0-debloat", "v1.1.9"))
    }

    @Test
    fun `canOfferDownload bloqueia downgrade quando versao instalada e superior ou igual a release`() {
        assertFalse(GitHubVersionComparator.canOfferDownload("0.1.1", "v0.1.0"))
        assertFalse(GitHubVersionComparator.canOfferDownload("0.1.1", "v0.1.1"))
        assertTrue(GitHubVersionComparator.canOfferDownload("0.1.1", "v0.1.2"))
        assertTrue(GitHubVersionComparator.canOfferDownload("0.1.1", "v0.2.0"))
    }

    @Test
    fun `validador e normalizador de repositório tratam URLs completos e rejeitam caminhos inválidos`() {
        assertTrue(GitHubVersionComparator.isValidRepoSlug("Barbara83PT/PureGLauncher"))
        assertFalse(GitHubVersionComparator.isValidRepoSlug("https://github.com/a/b"))
        assertFalse(GitHubVersionComparator.isValidRepoSlug("../a/b"))
        assertFalse(GitHubVersionComparator.isValidRepoSlug("apenas-um-segmento"))

        assertEquals(
            "Barbara83PT/PureGLauncher",
            GitHubVersionComparator.normalizeRepoSlug("https://github.com/Barbara83PT/PureGLauncher.git"),
        )
        assertEquals(
            "Barbara83PT/PureGLauncher",
            GitHubVersionComparator.normalizeRepoSlug("https://github.com/Barbara83PT/PureGLauncher/releases/tag/v1.0.0"),
        )
        assertEquals(
            "owner-ex/repo-ex",
            GitHubVersionComparator.normalizeRepoSlug("git@github.com:owner-ex/repo-ex.git"),
        )
    }

    @Test
    fun `parser de release e lista ignoram drafts, escolhem APK debloat e extraem SHA-256`() {
        val stdHash = "1111111111111111111111111111111111111111111111111111111111111111"
        val debHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val json = """
            {
              "tag_name": "v1.0.1",
              "name": "PureG Launcher v1.0.1",
              "published_at": "2026-11-22T15:00:00Z",
              "body": "Checksums:\n$stdHash  PureGLauncher-v1.0.1-standard.apk\n$debHash  PureGLauncher-v1.0.1-debloat.apk",
              "assets": [
                {
                  "name": "PureGLauncher-v1.0.1-standard.apk",
                  "url": "https://api.github.com/repos/Barbara83PT/PureGLauncher/releases/assets/101",
                  "size": 1700000,
                  "content_type": "application/vnd.android.package-archive"
                },
                {
                  "name": "PureGLauncher-v1.0.1-debloat.apk",
                  "url": "https://api.github.com/repos/Barbara83PT/PureGLauncher/releases/assets/102",
                  "size": 9800000,
                  "content_type": "application/vnd.android.package-archive"
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseParser.parseLatestRelease(json)
        assertNotNull(parsed)
        assertEquals("v1.0.1", parsed?.tagName)
        assertEquals("PureGLauncher-v1.0.1-debloat.apk", parsed?.apkAsset?.name)
        assertEquals(debHash, parsed?.apkAsset?.expectedSha256)

        val listJson = """
            [
              {
                "tag_name": "v9.9.9-draft",
                "draft": true,
                "assets": [
                  {
                    "name": "PureGLauncher-v9.9.9-debloat.apk",
                    "url": "https://api.github.com/repos/Exemplo/App/releases/assets/999"
                  }
                ]
              },
              $json
            ]
        """.trimIndent()
        val fromList = GitHubReleaseParser.parseReleasesList(listJson)
        assertNotNull(fromList)
        assertEquals("v1.0.1", fromList?.tagName)
    }

    @Test
    fun `parser ignora release quando existe apenas APK standard`() {
        val json = """
            {
              "tag_name": "v1.0.1",
              "body": "",
              "assets": [
                {
                  "name": "PureGLauncher-v1.0.1-standard.apk",
                  "url": "https://api.github.com/repos/Barbara83PT/PureGLauncher/releases/assets/101",
                  "size": 1700000
                }
              ]
            }
        """.trimIndent()

        assertNull(GitHubReleaseParser.parseLatestRelease(json))
    }

    @Test
    fun `badge SHA-256 so e marcado como ativo quando expectedSha256 esta presente e nao vazio`() {
        fun sampleRelease(sha256: String?): GitHubReleaseInfo = GitHubReleaseInfo(
            tagName = "v0.1.5",
            releaseName = "Release v0.1.5",
            publishedAt = "2026-12-28T10:00:00Z",
            notes = "Correções",
            apkAsset = GitHubReleaseAsset(
                name = "PureGCleanDebloat-TV.apk",
                apiUrl = "https://api.github.com/repos/Barbara83PT/PureGCleanDebloat/releases/assets/1",
                sizeBytes = 8_000_000L,
                contentType = "application/vnd.android.package-archive",
                expectedSha256 = sha256,
            ),
        )

        assertFalse(CompanionUpdatesPolicy.hasPublishedSha256(null))
        assertFalse(CompanionUpdatesPolicy.hasPublishedSha256(sampleRelease(null)))
        assertFalse(CompanionUpdatesPolicy.hasPublishedSha256(sampleRelease("")))
        assertFalse(CompanionUpdatesPolicy.hasPublishedSha256(sampleRelease("   ")))
        assertTrue(CompanionUpdatesPolicy.hasPublishedSha256(sampleRelease("a".repeat(64))))
    }

    @Test
    fun `codigo morto LocalTokenBridgeServer e GitHubTokenVault foi removido`() {
        val bridgeExists = runCatching {
            Class.forName("io.pureg.cleanyourtv.updater.LocalTokenBridgeServer")
        }.isSuccess
        assertFalse("LocalTokenBridgeServer não deve existir", bridgeExists)

        val vaultExists = runCatching {
            Class.forName("io.pureg.cleanyourtv.updater.GitHubTokenVault")
        }.isSuccess
        assertFalse("GitHubTokenVault não deve existir", vaultExists)
    }

    @Test
    fun `comparador de versoes trata prefixo debloat e pre-lancamentos corretamente`() {
        assertTrue(GitHubVersionComparator.isRemoteNewer("1.0.3-debloat", "debloat-v1.0.4"))
        assertTrue(GitHubVersionComparator.isRemoteNewer("1.0.4-rc1", "1.0.4"))
        assertEquals(false, GitHubVersionComparator.isRemoteNewer("1.0.4", "v1.0.4-rc2"))
        assertTrue(GitHubVersionComparator.isRemoteNewer("1.0.4-alpha1", "1.0.4-beta1"))
    }

    @Test
    fun `parser ignora pre-releases e prefere APK release em vez de debug ou unsigned`() {
        val json = """
            [
              {
                "tag_name": "v1.0.9-rc1",
                "prerelease": true,
                "draft": false,
                "body": "",
                "assets": [
                  {
                    "name": "PureGLauncher-v1.0.9-rc1-debloat.apk",
                    "url": "https://api.github.com/repos/exemplo/projeto-exemplo/releases/assets/901",
                    "size": 1900000
                  }
                ]
              },
              {
                "tag_name": "v1.0.4",
                "prerelease": false,
                "draft": false,
                "body": "",
                "assets": [
                  {
                    "name": "PureGLauncher-v1.0.4-debloat-debug.apk",
                    "url": "https://api.github.com/repos/exemplo/projeto-exemplo/releases/assets/401",
                    "size": 2100000
                  },
                  {
                    "name": "PureGLauncher-v1.0.4-debloat-unsigned.apk",
                    "url": "https://api.github.com/repos/exemplo/projeto-exemplo/releases/assets/402",
                    "size": 1800000
                  },
                  {
                    "name": "PureGLauncher-v1.0.4-debloat.apk",
                    "url": "https://api.github.com/repos/exemplo/projeto-exemplo/releases/assets/403",
                    "size": 1850000
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = GitHubReleaseParser.parseReleasesList(json)
        assertNotNull(parsed)
        assertEquals("v1.0.4", parsed!!.tagName)
        assertEquals("PureGLauncher-v1.0.4-debloat.apk", parsed.apkAsset.name)
    }

    @Test
    fun `throttle da verificação automática respeita o intervalo mínimo de 12 horas`() {
        // Nunca verificou: deve verificar de imediato
        assertTrue(UpdateCheckThrottle.shouldCheck(nowEpochMs = 10_000L, lastCheckEpochMs = 0L))
        // Dentro do intervalo de 12 h: não verificar
        val now = 1_700_000_000_000L
        assertFalse(UpdateCheckThrottle.shouldCheck(nowEpochMs = now, lastCheckEpochMs = now))
        assertFalse(
            UpdateCheckThrottle.shouldCheck(
                nowEpochMs = now + UpdateCheckThrottle.MIN_CHECK_INTERVAL_MS - 1,
                lastCheckEpochMs = now,
            ),
        )
        // Intervalo cumprido (e relógios em retrocesso não ficam bloqueados)
        assertTrue(
            UpdateCheckThrottle.shouldCheck(
                nowEpochMs = now + UpdateCheckThrottle.MIN_CHECK_INTERVAL_MS,
                lastCheckEpochMs = now,
            ),
        )
        assertTrue(UpdateCheckThrottle.shouldCheck(nowEpochMs = 5_000L, lastCheckEpochMs = 10_000L))
    }

    @Test
    fun `estado do throttle faz roundtrip de JSON com etag e corpo em cache`() {
        val state = UpdateCheckThrottle.State(
            lastCheckEpochMs = 1_234_567_890L,
            etag = "\"abc123\"",
            cachedBody = "{\"tag_name\":\"v0.1.0\"}",
            cachedBodyTag = "v0.1.0",
        )
        val parsed = UpdateCheckThrottle.parseState(UpdateCheckThrottle.toJson(state))
        assertEquals(state, parsed)

        // JSON inválido/parcial devolve estado vazio seguro
        assertEquals(UpdateCheckThrottle.State(), UpdateCheckThrottle.parseState("não é json"))
    }

    @Test
    fun `parser aceita APK PureGCleanDebloat TV e ignora APK mobile`() {
        val json = """
            {
              "tag_name": "v0.0.2",
              "name": "PureG Clean Debloat v0.0.2",
              "body": "",
              "assets": [
                {
                  "name": "PureGCleanDebloat-Mobile.apk",
                  "url": "https://api.github.com/repos/Barbara83PT/PureGCleanDebloat/releases/assets/1",
                  "size": 5000000
                },
                {
                  "name": "PureGCleanDebloat-TV-debug.apk",
                  "url": "https://api.github.com/repos/Barbara83PT/PureGCleanDebloat/releases/assets/2",
                  "size": 9000000
                },
                {
                  "name": "PureGCleanDebloat-TV.apk",
                  "url": "https://api.github.com/repos/Barbara83PT/PureGCleanDebloat/releases/assets/3",
                  "size": 8000000
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseParser.parseLatestRelease(json)
        assertNotNull(parsed)
        assertEquals("v0.0.2", parsed!!.tagName)
        assertEquals("PureGCleanDebloat-TV.apk", parsed.apkAsset.name)
    }

    @Test
    fun `validacao estrita de SHA-256 rejeita ausente vazio e formato invalido`() {
        val valid = "a".repeat(64)
        assertTrue(GitHubReleaseClient.isValidSha256Hex(valid))
        assertTrue(GitHubReleaseClient.isValidSha256Hex("A".repeat(64)))
        assertEquals(valid, GitHubReleaseClient.normalizeExpectedSha256("  ${"A".repeat(64)}  "))
        assertFalse(GitHubReleaseClient.isValidSha256Hex(null))
        assertFalse(GitHubReleaseClient.isValidSha256Hex(""))
        assertFalse(GitHubReleaseClient.isValidSha256Hex("   "))
        assertFalse(GitHubReleaseClient.isValidSha256Hex("a".repeat(63)))
        assertFalse(GitHubReleaseClient.isValidSha256Hex("z".repeat(64)))
    }

    @Test
    fun `validacao de tamanho rejeita corpo vazio truncado ou maior que o esperado`() {
        assertFalse(GitHubReleaseClient.isDownloadSizeComplete(0L, 100L, 100L))
        assertFalse(GitHubReleaseClient.isDownloadSizeComplete(99L, 100L, 100L))
        assertFalse(GitHubReleaseClient.isDownloadSizeComplete(101L, 100L, 100L))
        assertFalse(GitHubReleaseClient.isDownloadSizeComplete(100L, 100L, 101L))
        assertTrue(GitHubReleaseClient.isDownloadSizeComplete(100L, 100L, 100L))
        assertTrue(GitHubReleaseClient.isDownloadSizeComplete(100L, -1L, 100L))
        assertTrue(GitHubReleaseClient.isDownloadSizeComplete(100L, -1L, 0L))
    }

    @Test
    fun `part temporario e unico por tentativa e limpeza preserva ficheiro ativo`() {
        val dir = File.createTempFile("pureg-updater-test", "").apply {
            delete()
            mkdirs()
        }
        try {
            val dest = File(dir, "pureg-update-app.apk")
            val first = GitHubReleaseClient.createAttemptPartFile(dest)
            val second = GitHubReleaseClient.createAttemptPartFile(dest)
            assertNotEquals(first.name, second.name)
            assertTrue(first.name.startsWith("${dest.name}."))
            assertTrue(first.name.endsWith(".part"))
            assertTrue(first.exists())
            assertTrue(second.exists())

            assertTrue(
                GitHubUpdaterController.shouldPreserveCacheFile(
                    file = first,
                    activePart = first,
                    activeDest = dest,
                    downloadedApkPath = null,
                    hasActiveDownload = true,
                ),
            )
            assertFalse(
                GitHubUpdaterController.shouldPreserveCacheFile(
                    file = second,
                    activePart = first,
                    activeDest = dest,
                    downloadedApkPath = null,
                    hasActiveDownload = true,
                ),
            )
            assertTrue(
                GitHubUpdaterController.shouldPreserveCacheFile(
                    file = dest,
                    activePart = null,
                    activeDest = null,
                    downloadedApkPath = dest.absolutePath,
                    hasActiveDownload = false,
                ),
            )
            first.delete()
            second.delete()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `preflight bloqueia descarga sem SHA valido e cancelamento limpa caminho descarregado`() {
        fun sampleAsset(sha: String?): GitHubReleaseAsset = GitHubReleaseAsset(
            name = "PureGCleanDebloat-TV.apk",
            apiUrl = "https://api.github.com/repos/Barbara83PT/PureGCleanDebloat/releases/assets/1",
            sizeBytes = 8_000_000L,
            contentType = "application/vnd.android.package-archive",
            expectedSha256 = sha,
        )

        assertEquals(
            UpdaterErrorKind.SHA256_MISSING,
            GitHubUpdaterController.preflightDownloadError(sampleAsset(null)),
        )
        assertEquals(
            UpdaterErrorKind.SHA256_MISSING,
            GitHubUpdaterController.preflightDownloadError(sampleAsset("inválido")),
        )
        assertNull(GitHubUpdaterController.preflightDownloadError(sampleAsset("a".repeat(64))))

        val downloading = GitHubUpdaterUiState(
            currentVersionName = "0.1.5",
            repositorySlug = "Barbara83PT/PureGCleanDebloat",
            phase = UpdatePhase.DOWNLOADING,
            downloadedApkPath = "/tmp/pureg.apk",
            downloadProgressPercent = 42,
            totalBytes = 8_000_000L,
        )
        val cancelled = GitHubUpdaterController.stateAfterCancel(downloading)
        assertEquals(UpdatePhase.IDLE, cancelled.phase)
        assertNull(cancelled.downloadedApkPath)
        assertEquals(0, cancelled.downloadProgressPercent)
        assertEquals(0L, cancelled.totalBytes)
    }

    @Test
    fun `badge SHA-256 rejeita hash com formato invalido`() {
        val release = GitHubReleaseInfo(
            tagName = "v0.1.5",
            releaseName = "Release v0.1.5",
            publishedAt = "2026-12-28T10:00:00Z",
            notes = "Correções",
            apkAsset = GitHubReleaseAsset(
                name = "PureGCleanDebloat-TV.apk",
                apiUrl = "https://api.github.com/repos/Barbara83PT/PureGCleanDebloat/releases/assets/1",
                sizeBytes = 8_000_000L,
                contentType = "application/vnd.android.package-archive",
                expectedSha256 = "z".repeat(64),
            ),
        )
        assertFalse(CompanionUpdatesPolicy.hasPublishedSha256(release))
    }
}
