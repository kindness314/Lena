package com.lena.study

import com.lena.study.core.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class VoiceEngineTest {

    private val baseCfg = VoiceConfig(
        baseUrl = "https://provider.example/api/v1/",
        chatModel = "gpt-4o-mini",
        sttModel = "whisper-1",
        ttsModel = "tts-1",
        voice = "alloy",
        persistToken = true,
    )

    @Test
    fun baseUrlSupportsHttpAndHttpsAndRejectsUnsafeForms() {
        assertEquals("https://provider.example/api/v1", normalizeVoiceBaseUrl("https://provider.example/api/v1/"))
        assertEquals("http://192.168.1.10:8000/v1", normalizeVoiceBaseUrl("http://192.168.1.10:8000/v1///"))
        assertEquals("http://localhost:9880", normalizeVoiceBaseUrl("  http://localhost:9880/  "))

        val invalid = listOf(
            "",
            "ftp://provider.example/v1",
            "file:///etc/passwd",
            "https://user:pass@provider.example/v1",
            "https://provider.example/v1?key=secret",
            "https://provider.example/v1#frag",
            "https://provider.example/v1 bad",
            "http:///no-host",
        )
        for (url in invalid) {
            try {
                normalizeVoiceBaseUrl(url)
                fail("Expected exception for invalid URL: $url")
            } catch (_: VoiceProviderException) {
                // expected
            }
        }
    }

    @Test
    fun bearerTokenValidationAllowsBlankAndRejectsInvalidChars() {
        assertEquals("", validateVoiceBearerToken("   "))
        assertEquals("sk-test_123", validateVoiceBearerToken("  sk-test_123  "))
        try {
            validateVoiceBearerToken("sk-bad token")
            fail("Expected invalid token error")
        } catch (_: VoiceProviderException) {
            // expected
        }
        try {
            validateVoiceBearerToken("sk-中文")
            fail("Expected invalid token error")
        } catch (_: VoiceProviderException) {
            // expected
        }
    }

    @Test
    fun conversationRetainsPrefixEnforcesLimitAndClears() {
        val conv = VoiceConversation(limit = 2)
        val first = conv.request("Hello")
        assertEquals(2, first.size)
        assertEquals("system", first[0].role)
        assertEquals("user", first[1].role)

        conv.append("Hello", "Hi there!")
        val second = conv.request("How are you?")
        assertEquals(4, second.size)
        assertEquals(first, second.take(2))
        assertEquals(VoiceChatMessage("assistant", "Hi there!"), second[2])
        assertEquals(VoiceChatMessage("user", "How are you?"), second[3])

        conv.append("How are you?", "Doing great!")
        assertTrue(conv.full)
        assertEquals(2, conv.turns().size)
        try {
            conv.request("One more")
            fail("Expected turn limit exception")
        } catch (_: VoiceProviderException) {
            // expected
        }

        conv.clear()
        assertFalse(conv.full)
        assertEquals(0, conv.turns().size)
        assertEquals(2, conv.request("Fresh start").size)
    }

    @Test
    fun clientVerifyChatAndChatParseCachedTokensAndHeaders() = runBlocking {
        val recorded = mutableListOf<VoiceHttpRequest>()
        val transport = object : VoiceTransport {
            override suspend fun execute(request: VoiceHttpRequest): VoiceHttpResponse {
                recorded.add(request)
                val body = """{"choices":[{"message":{"content":"Sounds great!"}}],"usage":{"prompt_tokens_details":{"cached_tokens":42}}}"""
                return VoiceHttpResponse(200, "application/json", body.toByteArray(Charsets.UTF_8))
            }
        }
        val client = VoiceClient(baseCfg, "fixture-token", transport)
        assertEquals("Sounds great!", client.verifyChat())
        assertEquals("https://provider.example/api/v1/chat/completions", recorded[0].url)
        assertEquals("Bearer fixture-token", recorded[0].headers["Authorization"])
        assertTrue(String(recorded[0].body, Charsets.UTF_8).contains("Reply with OK."))

        val reply = client.chat(VoiceConversation().request("Hi Lena"))
        assertEquals("Sounds great!", reply.text)
        assertEquals(42, reply.cachedTokens)
    }

    @Test
    fun clientMapsHttpErrorsWithoutLeakingUntrustedBody() = runBlocking {
        val cases = listOf(
            401 to "令牌",
            403 to "权限",
            404 to "基础地址",
            429 to "额度",
            502 to "暂时异常",
        )
        for ((status, expectedHint) in cases) {
            val transport = object : VoiceTransport {
                override suspend fun execute(request: VoiceHttpRequest): VoiceHttpResponse =
                    VoiceHttpResponse(status, "application/json", """{"error":{"message":"untrusted secret dump"}}""".toByteArray())
            }
            val client = VoiceClient(baseCfg, "tok", transport)
            try {
                client.verifyChat()
                fail("Expected failure for HTTP $status")
            } catch (err: VoiceProviderException) {
                assertTrue("Expected '$expectedHint' in '${err.message}'", err.message!!.contains(expectedHint))
                assertFalse(err.message!!.contains("untrusted secret dump"))
            }
        }
    }

    @Test
    fun clientTranscribeSendsMultipartWithNormalizedHintAndKeylessProxy() = runBlocking {
        var captured: VoiceHttpRequest? = null
        val transport = object : VoiceTransport {
            override suspend fun execute(request: VoiceHttpRequest): VoiceHttpResponse {
                captured = request
                return VoiceHttpResponse(200, "application/json", """{"text":"Good morning"}""".toByteArray())
            }
        }
        val lanCfg = baseCfg.copy(baseUrl = "http://192.168.1.20:8000/v1")
        val client = VoiceClient(lanCfg, "", transport)
        val longHint = "  Weekend\nplans " + "a".repeat(300)
        val text = client.transcribe("fake-m4a".toByteArray(), promptHint = longHint)
        assertEquals("Good morning", text)
        val req = captured!!
        assertEquals("http://192.168.1.20:8000/v1/audio/transcriptions", req.url)
        assertNull(req.headers["Authorization"])
        val bodyStr = String(req.body, Charsets.UTF_8)
        assertTrue(bodyStr.contains("name=\"language\"\r\n\r\nen"))
        assertTrue(bodyStr.contains("name=\"model\"\r\n\r\nwhisper-1"))
        assertTrue(bodyStr.contains("filename=\"recording.m4a\""))
        assertTrue(bodyStr.contains("Weekend plans "))
        assertFalse(bodyStr.contains("a".repeat(250)))
    }

    @Test
    fun clientSpeechRejectsJsonAndAcceptsOctetStreamAudio() = runBlocking {
        val badTransport = object : VoiceTransport {
            override suspend fun execute(request: VoiceHttpRequest): VoiceHttpResponse =
                VoiceHttpResponse(200, "application/json", """{"error":"not audio"}""".toByteArray())
        }
        val badClient = VoiceClient(baseCfg, "", badTransport)
        try {
            badClient.speech("Hello")
            fail("Expected audio format rejection")
        } catch (err: VoiceProviderException) {
            assertTrue(err.message!!.contains("音频"))
        }

        val goodTransport = object : VoiceTransport {
            override suspend fun execute(request: VoiceHttpRequest): VoiceHttpResponse {
                val reqStr = String(request.body, Charsets.UTF_8)
                assertTrue(reqStr.contains("\"voice\":\"ling\""))
                return VoiceHttpResponse(200, "application/octet-stream", byteArrayOf(73, 68, 51, 1))
            }
        }
        val goodClient = VoiceClient(baseCfg, "", goodTransport)
        val clip = goodClient.speech("Hello", voiceOverride = "ling")
        assertEquals("audio/mpeg", clip.mimeType)
        assertArrayEquals(byteArrayOf(73, 68, 51, 1), clip.bytes)
    }

    @Test
    fun audioCacheCoalescesEvictsAndDropsClearedInflight() = runBlocking {
        val cache = VoiceAudioCache(maxEntries = 4, maxBytes = 4)
        var loads = 0
        val clip1 = VoiceAudioClip("mp3".toByteArray())
        val res = listOf(
            async {
                cache.get("one") {
                    delay(20)
                    loads++
                    clip1
                }
            },
            async {
                cache.get("one") {
                    delay(20)
                    loads++
                    clip1
                }
            },
        ).awaitAll()
        assertEquals(1, loads)
        assertEquals(clip1, res[0])
        assertEquals(clip1, res[1])

        // Hit
        assertEquals(clip1, cache.get("one") { error("should hit cache") })
        // Evict due to 4-byte max
        cache.get("two") {
            loads++
            VoiceAudioClip("mp4".toByteArray())
        }
        val stats = cache.stats()
        assertEquals(1, stats.hits)
        assertEquals(2, stats.misses)
        assertEquals(1, stats.coalesced)
        assertEquals(1, stats.entries)
        assertEquals(3, stats.bytes)

        // Clear during in-flight must not repopulate
        val pending = async {
            cache.get("three") {
                delay(40)
                VoiceAudioClip("ab".toByteArray())
            }
        }
        delay(10)
        cache.clear()
        pending.await()
        assertEquals(0, cache.stats().entries)
    }

    @Test
    fun voiceSlideCancelThresholdMatchesSpec() {
        assertFalse(voiceSlideCancels(200f, 137f, 64f))
        assertTrue(voiceSlideCancels(200f, 136f, 64f))
        assertFalse(voiceSlideCancels(200f, 280f, 64f))
    }

    @Test
    fun voicePresetCatalogIncludes16VoicesAnd5CharactersWithDistinctSelection() {
        assertEquals(16, VoicePresetCatalog.presets.size)
        val requiredChars = listOf("ling", "nearl", "mlynar", "kaltsit", "lemuen")
        for (id in requiredChars) {
            val preset = VoicePresetCatalog.find(id)
            assertNotNull("Missing character preset: $id", preset)
            assertTrue(preset!!.previewEn.isNotBlank())
        }

        val sampleSystemVoices = listOf(
            SystemVoiceInfo("en-gb-x-gba-local", "en-GB", "GB", false, 400),
            SystemVoiceInfo("en-gb-x-gbc-local", "en-GB", "GB", false, 400),
            SystemVoiceInfo("en-gb-x-gbd-local", "en-GB", "GB", false, 400),
            SystemVoiceInfo("en-gb-x-fis-local", "en-GB", "GB", false, 400),
            SystemVoiceInfo("en-us-x-iob-local", "en-US", "US", false, 400),
            SystemVoiceInfo("en-us-x-iom-local", "en-US", "US", false, 400),
        )
        val mlynarPicked = VoicePresetCatalog.selectBestSystemVoice(
            voices = sampleSystemVoices,
            accent = "us",
            preset = VoicePresetCatalog.find("mlynar"),
            strictOffline = true,
        )
        val lingPicked = VoicePresetCatalog.selectBestSystemVoice(
            voices = sampleSystemVoices,
            accent = "us",
            preset = VoicePresetCatalog.find("ling"),
            strictOffline = true,
        )
        val nearlPicked = VoicePresetCatalog.selectBestSystemVoice(
            voices = sampleSystemVoices,
            accent = "us",
            preset = VoicePresetCatalog.find("nearl"),
            strictOffline = true,
        )
        val kaltsitPicked = VoicePresetCatalog.selectBestSystemVoice(
            voices = sampleSystemVoices,
            accent = "us",
            preset = VoicePresetCatalog.find("kaltsit"),
            strictOffline = true,
        )
        val lemuenPicked = VoicePresetCatalog.selectBestSystemVoice(
            voices = sampleSystemVoices,
            accent = "us",
            preset = VoicePresetCatalog.find("lemuen"),
            strictOffline = true,
        )

        assertEquals("en-gb-x-gbd-local", mlynarPicked?.name)
        assertEquals("en-gb-x-gbc-local", lingPicked?.name)
        assertEquals("en-gb-x-gba-local", nearlPicked?.name)
        assertEquals("en-gb-x-fis-local", kaltsitPicked?.name)
        assertEquals("en-us-x-iob-local", lemuenPicked?.name)

        // 5 位角色各自映射到不同本机英文发音人
        val distinctNames = setOf(mlynarPicked?.name, lingPicked?.name, nearlPicked?.name, kaltsitPicked?.name, lemuenPicked?.name)
        assertEquals(5, distinctNames.size)

        // 自定义供应商音色映射覆盖
        assertEquals("ling", VoicePresetCatalog.effectiveProviderVoice("ling", emptyMap(), "alloy"))
        assertEquals("custom_ling_v2", VoicePresetCatalog.effectiveProviderVoice("ling", mapOf("ling" to "custom_ling_v2"), "alloy"))
        assertEquals("nova", VoicePresetCatalog.effectiveProviderVoice("auto", emptyMap(), "nova"))
    }
}
