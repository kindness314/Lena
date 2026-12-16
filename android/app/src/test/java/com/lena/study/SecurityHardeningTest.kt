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

    @Test
    fun ssrfGuardsBlockRfc8215Nat64MulticastTeredoEmptyUserinfoAndTrailingDotLocalhost() {
        // RFC 8215 local-use NAT64 64:ff9b:1::/48 must be blocked
        assertTrue(isNonPublicAddress(InetAddress.getByName("64:ff9b:1::8c52:7204")))
        // NAT64 multicast 224.0.0.1 & TEST-NET-1 192.0.2.1 must be blocked
        assertTrue(isNonPublicAddress(InetAddress.getByName("64:ff9b::e000:0001")))
        assertTrue(isNonPublicAddress(InetAddress.getByName("64:ff9b::c000:0201")))
        // IPv4-compatible ::127.0.0.1 and Teredo 2001:0000::/32 must be blocked
        assertTrue(isNonPublicAddress(InetAddress.getByName("::127.0.0.1")))
        assertTrue(isNonPublicAddress(InetAddress.getByName("2001:0000:4136:e378:8000:63bf:3fff:fdd2")))
        // Empty userinfo @ and trailing-dot localhost must be rejected
        for (url in listOf("https://@example.com/pack.zip", "https://localhost./pack.zip")) {
            try {
                validatePublicHttpsDownloadUrl(url)
                fail("Expected URL to be rejected: $url")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test
    fun validateJsonStructureBoundsRejectsDeepNestingBeforeAstParsing() {
        val deep = "[".repeat(40) + "0" + "]".repeat(40)
        try {
            StateRepository.validateJsonStructureBounds(deep)
            fail("Expected deep JSON to be rejected")
        } catch (_: IllegalArgumentException) {
            // expected
        }
        try {
            StateRepository.parseBackupStrict(deep)
            fail("Expected deep backup JSON to be rejected before AST build")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun sanitizeWebPrefsPreservesLargeReaderProgressAndCrossPlatformReaderTiers() {
        val progressMap = (1..1200).associate { "art_$it" to JsonPrimitive(it % 101) }
        val prefs = JsonObject(
            mapOf(
                "readerProgress" to JsonObject(progressMap),
                "readerPrefs" to JsonObject(mapOf("size" to JsonPrimitive(0), "leading" to JsonPrimitive(2))),
                "reviewStyle" to JsonPrimitive("quiz"),
            ),
        )
        val cleaned = StateRepository.sanitizeWebPrefsJson(prefs)
        assertNotNull(cleaned)
        assertEquals(1200, (cleaned!!["readerProgress"] as JsonObject).size)

        val mapped = StateRepository.applyWebPrefsToNative(cleaned, NativePrefs())
        assertEquals(16, mapped.readerFontSize)
        assertEquals(1.85f, mapped.readerLineScale, 0.01f)
        assertEquals("quiz", mapped.reviewStyle)

        val exported = StateRepository.mergeNativePrefsIntoWebJson(null, NativePrefs(readerFontSize = 18, readerLineScale = 1.65f))
        val rp = exported["readerPrefs"] as JsonObject
        assertEquals(1, (rp["size"] as JsonPrimitive).content.toInt())
        assertEquals(1, (rp["leading"] as JsonPrimitive).content.toInt())
    }

    @Test
    fun voiceUrlGuardsBlockMetadataEmptyUserinfoAndTraversalAndAudioMagicValidatesHeaders() {
        for (bad in listOf(
            "http://169.254.169.254/latest/meta-data",
            "https://@api.example.com/v1",
            "https://api.example.com/v1/../admin",
            "https://api.example.com/v1/%2e%2e/admin",
        )) {
            try {
                normalizeVoiceBaseUrl(bad)
                fail("Expected voice URL rejection: $bad")
            } catch (_: VoiceProviderException) {
                // expected
            }
        }
        assertTrue(hasValidAudioMagic(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 0x03)))
        assertTrue(hasValidAudioMagic(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)))
        assertFalse(hasValidAudioMagic("<html>error</html>".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun parseBackupGracefullyHandlesFutureCampaignVersionAndPartialDirtyChatMsgs() {
        val raw = """
            {
              "v": 1,
              "words": { "anchor": { "box": 2, "due": 1750000000000, "seen": 3, "wrong": 0 } },
              "chat": {
                "day": "2026-12-16",
                "idx": 0,
                "msgs": [
                  12345,
                  { "id": "ok1", "w": "anchor", "zh": "锚", "opts": ["锚", "船"], "correct": 0 }
                ]
              },
              "goals": [],
              "settings": { "quota": 12, "newCap": 8, "sound": true, "book": "cet6" },
              "campaign": { "version": 3, "books": { "cet6": "future-schema" } }
            }
        """.trimIndent()
        val (st, camp, warnings) = StateRepository.parseBackupStrict(raw)
        assertEquals(1, st.words.size)
        assertEquals(1, st.chat.msgs.size)
        assertEquals("anchor", st.chat.msgs[0].w)
        assertNull(camp)
        assertTrue(warnings.any { it.contains("v3") })
    }

    @Test
    fun voiceGuardsRejectEncodedDotSegmentsAndMetadataAddresses() {
        for (bad in listOf(
            "https://api.example.com/v1/.%2e/admin",
            "https://api.example.com/v1/%2e./admin",
            "https://api.example.com/v1/%252e%252e/admin",
            "https://[fe80::1]/v1",
            "https://[fd00:ec2::254]/v1",
            "https://[::ffff:169.254.169.254]/v1",
            "http://2852039166/latest/meta-data",
        )) {
            try {
                normalizeVoiceBaseUrl(bad)
                fail("Expected voice URL rejection: $bad")
            } catch (_: VoiceProviderException) {
                // expected
            }
        }
        assertTrue(isMetadataOrForbiddenVoiceAddress(InetAddress.getByName("169.254.169.254")))
        assertTrue(isMetadataOrForbiddenVoiceAddress(InetAddress.getByName("0.0.0.0")))
        assertTrue(isMetadataOrForbiddenVoiceAddress(InetAddress.getByName("fe80::1")))
        assertTrue(isMetadataOrForbiddenVoiceAddress(InetAddress.getByName("fd00:ec2::254")))
        assertFalse(isMetadataOrForbiddenVoiceAddress(InetAddress.getByName("127.0.0.1")))
        assertFalse(isMetadataOrForbiddenVoiceAddress(InetAddress.getByName("192.168.1.10")))
    }

    @Test
    fun exportBackupSupportsPrivacyExclusionAndPreservesWordleAndWardrobeNull() {
        val dir = Files.createTempDirectory("lena-sec-priv").toFile()
        try {
            val repo = StateRepository(dir)
            val prefsWithNull = JsonObject(
                mapOf(
                    "galWardrobe" to JsonObject(
                        mapOf(
                            "cast" to JsonPrimitive("auto"),
                            "pinnedId" to kotlinx.serialization.json.JsonNull,
                        ),
                    ),
                ),
            )
            val cleanedPrefs = StateRepository.sanitizeWebPrefsJson(prefsWithNull)
            assertNotNull(cleanedPrefs)
            val gw = cleanedPrefs!!["galWardrobe"] as JsonObject
            assertTrue(gw["pinnedId"] is kotlinx.serialization.json.JsonNull)

            val rawPrivate = repo.exportBackupJson(
                state = AppState(reads = mapOf("a1" to 1, "user_secret" to 1)),
                campaign = BookCampaign(),
                nativePrefs = NativePrefs(arcadeBest = mapOf("sprint" to 42)),
                importedArticles = listOf(ImportedArticle(id = "user_secret", title = "Secret", paragraphs = listOf("Private body."))),
                wordContexts = mapOf(
                    "anchor" to listOf(
                        SavedWordContext(sentence = "Private context sentence.", sourceType = "read", sourceId = "user_secret", isUserImported = true),
                        SavedWordContext(sentence = "Public context sentence.", sourceType = "read", sourceId = "a1", isUserImported = false),
                    ),
                ),
                dailyWordle = DailyWordleRecord(setOf("2026-12-16")),
                includePrivateImports = false,
            )
            val parsed = repo.parseBackupFull(rawPrivate)
            assertNull(parsed.imports)
            assertFalse(parsed.state.reads.containsKey("user_secret"))
            assertTrue(parsed.state.reads.containsKey("a1"))
            assertEquals(1, parsed.contexts?.get("anchor")?.size)
            assertEquals("a1", parsed.contexts?.get("anchor")?.first()?.sourceId)
            assertTrue("2026-12-16" in StateRepository.extractWordleDailyKeys(parsed.state.prefs))

            val merged = StateRepository.applyWebPrefsToNative(
                JsonObject(mapOf("arcadeBest" to JsonObject(mapOf("sprint" to JsonPrimitive(10))))),
                NativePrefs(arcadeBest = mapOf("sprint" to 42)),
            )
            assertEquals(42, merged.arcadeBest["sprint"])
        } finally {
            dir.deleteRecursively()
        }
    }
}
