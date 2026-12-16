package com.lena.study

import com.lena.study.core.*
import com.lena.study.ui.importedArticleContentHash
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.nio.file.Files

class SecurityHardeningTest {

    @Test
    fun boundedInputStreamCountsReadsAndSkipsAgainstBudget() {
        val data = ByteArray(1024) { 1 }
        val bounded = BoundedInputStream(ByteArrayInputStream(data), 512L, "limit exceeded")
        assertEquals(300L, bounded.skip(300L))
        try {
            bounded.skip(300L)
            fail("Expected BoundedInputStream to throw on skip overflow")
        } catch (err: IllegalStateException) {
            assertEquals("limit exceeded", err.message)
        }
    }

    @Test
    fun validatePublicHttpsDownloadUrlRejectsPrivateAndInvalidUrls() {
        val blocked = listOf(
            "http://example.com/pack.zip",
            "https://user:pass@example.com/pack.zip",
            "https://localhost/pack.zip",
            "https://127.0.0.1/pack.zip",
            "https://10.0.2.2/pack.zip",
            "https://192.168.1.1/pack.zip",
            "https://169.254.169.254/latest/meta-data",
            "https://[::1]/pack.zip",
            "https://example.com:8080/pack.zip",
        )
        for (url in blocked) {
            try {
                validatePublicHttpsDownloadUrl(url)
                fail("Expected URL to be rejected: $url")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test
    fun isPrivateOrLoopbackHostRejectsOctalIpv4AndPublicIpv6PrefixConfusion() {
        assertFalse(isPrivateOrLoopbackHost("0127.0.0.1"))
        assertFalse(isPrivateOrLoopbackHost("010.0.0.1"))
        assertFalse(isPrivateOrLoopbackHost("[fc::1]"))
        assertFalse(isPrivateOrLoopbackHost("[fd0::1]"))
        assertTrue(isPrivateOrLoopbackHost("127.0.0.1"))
        assertTrue(isPrivateOrLoopbackHost("[fd12::1]"))
        assertTrue(isPrivateOrLoopbackHost("[fe80::1]"))
        assertTrue(isPrivateOrLoopbackHost("[::1]"))
    }

    @Test
    fun sanitizeBoundedJsonElementRejectsDeepNestingWithoutStackOverflow() {
        var nested: kotlinx.serialization.json.JsonElement = JsonPrimitive(1)
        repeat(200) {
            nested = JsonArray(listOf(nested))
        }
        assertNull(StateRepository.sanitizeBoundedJsonElement(nested))

        val shallow = JsonObject(mapOf("sceneId" to JsonPrimitive("s1"), "lineIdx" to JsonPrimitive(3)))
        assertEquals(shallow, StateRepository.sanitizeBoundedJsonElement(shallow))
    }

    @Test
    fun sanitizeImportedArticlesPreventsBuiltinShadowingAndPreservesPrivateIds() {
        val raw = listOf(
            ImportedArticle(id = "a1", title = "Shadow attempt", paragraphs = listOf("Body one.")),
            ImportedArticle(id = "user_1710000000_1001", title = "Android doc", paragraphs = listOf("Body two.")),
            ImportedArticle(id = "own-99", title = "Web doc", paragraphs = listOf("Body three.")),
        )
        val clean = StateRepository.sanitizeImportedArticlesList(raw)
        assertEquals(3, clean.size)
        assertTrue(clean[0].id.startsWith("user_"))
        assertNotEquals("a1", clean[0].id)
        assertEquals("user_1710000000_1001", clean[1].id)
        assertEquals("own-99", clean[2].id)
    }

    @Test
    fun sanitizeWordStateAndSrsEnginePreventIntegerAndLongOverflow() {
        val extreme = StateRepository.sanitizeWordState(
            WordState(
                box = 5,
                due = Long.MAX_VALUE,
                seen = Int.MAX_VALUE,
                wrong = Int.MAX_VALUE,
                lapses = Int.MAX_VALUE,
                last = Long.MAX_VALUE,
            ),
        )
        assertTrue(extreme.seen <= 1_000_000)
        assertTrue(extreme.wrong <= 1_000_000)
        assertTrue(extreme.due <= 4_102_444_800_000L)
        assertTrue(SrsEngine.isTouched(extreme))

        val rated = SrsEngine.rateBox(extreme, RecallRating.EASY, now = 1_700_000_000_000L)
        assertTrue(rated.due > 0L)
        assertTrue(rated.seen > 0)
        assertFalse(SrsEngine.describeProgress(extreme).contains("-"))
    }

    @Test
    fun applyWebPrefsIgnoresNaNReaderLineScaleAndContextsMarkPrivateSources() {
        val webPrefs = JsonObject(mapOf("readerLineScale" to JsonPrimitive("NaN")))
        val merged = StateRepository.applyWebPrefsToNative(webPrefs, NativePrefs(readerLineScale = 1.6f))
        assertTrue(merged.readerLineScale.isFinite())
        assertEquals(1.6f, merged.readerLineScale, 0.001f)

        val contexts = StateRepository.sanitizeWordContexts(
            mapOf(
                "anchor" to listOf(
                    SavedWordContext(
                        sentence = "Private sentence from imported document.",
                        sourceType = "read",
                        sourceId = "own-42",
                        addedAt = 1000L,
                    ),
                ),
            ),
        )
        assertTrue(contexts["anchor"]!!.first().isUserImported)
    }

    @Test
    fun secondaryPrefsFileUnlocksForUserWriteAfterCorruption() {
        val dir = Files.createTempDirectory("lena-sec-test").toFile()
        try {
            val prefsFile = dir.resolve("lena_native_prefs_v1.json")
            prefsFile.writeText("{corrupted-json", Charsets.UTF_8)

            val repo = StateRepository(dir)
            assertEquals(NativePrefs(), repo.loadNativePrefs())

            // 用户后续主动开启隐私模式必须能落盘生效，而非被 writeProtectedFiles 永久丢弃
            repo.saveNativePrefs(NativePrefs(strictOfflineVoice = true))
            repo.flushPendingWrites()

            val reloaded = StateRepository(dir).loadNativePrefs()
            assertTrue(reloaded.strictOfflineVoice)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun nat64AllowsPublicEmbeddedIpv4AndBlocksPrivateEmbeddedIpv4() {
        // GitHub public IPv4 140.82.114.4 over RFC 6052 NAT64 (64:ff9b::/96)
        assertFalse(isNonPublicAddress(InetAddress.getByName("64:ff9b::8c52:7204")))
        // Loopback / RFC1918 / link-local embedded in NAT64 must remain blocked
        assertTrue(isNonPublicAddress(InetAddress.getByName("64:ff9b::7f00:0001")))
        assertTrue(isNonPublicAddress(InetAddress.getByName("64:ff9b::0a00:0001")))
        assertTrue(isNonPublicAddress(InetAddress.getByName("64:ff9b::a9fe:a9fe")))
    }

    @Test
    fun sanitizeBoundedJsonElementRejectsOversizedWideArrayEarly() {
        val wide = JsonArray(List(45_000) { JsonPrimitive(it) })
        assertNull(StateRepository.sanitizeBoundedJsonElement(wide))
    }

    @Test
    fun streamingImportedArticleContentHashMatchesExpectedSha1() {
        val h1 = importedArticleContentHash("  Demo Title ", listOf(" First line ", "Second line"))
        val h2 = importedArticleContentHash("Demo Title", listOf("First line", "Second line"))
        assertEquals(h1, h2)
        assertEquals(40, h1.length)
    }
}
