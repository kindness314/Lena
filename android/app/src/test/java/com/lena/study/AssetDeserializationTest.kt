package com.lena.study

import com.lena.study.core.*
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 直接反序列化 `android/app/src/main/assets/data/` 下的全部真实导出 JSON 资产，
 * 确保任意一个字段类型变更都能在 CI 单测阶段被立即拦截，不会带到真机运行时。
 */
class AssetDeserializationTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private fun assetFile(rel: String): File {
        val candidates = listOf(
            File("src/main/assets/data/$rel"),
            File("app/src/main/assets/data/$rel"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Missing exported asset: $rel (checked ${candidates.map { it.absolutePath }})")
    }

    @Test
    fun deserializesAllRealExportedAssetsCleanly() {
        val words = json.decodeFromString<List<Word>>(assetFile("words.json").readText())
        assertEquals(2636, words.size)

        val wb = json.decodeFromString<WordbooksFile>(assetFile("wordbooks.json").readText())
        assertTrue(wb.books.containsKey("zk"))
        assertEquals(5406, wb.books["cet6_full"]?.size)
        assertTrue(wb.books.containsKey("toefl"))
        assertTrue(wb.entries.isNotEmpty())

        val forms = json.decodeFromString<Map<String, String>>(assetFile("forms.json").readText())
        assertTrue(forms.size > 20_000)

        val lookup = json.decodeFromString<Map<String, LookupEntry>>(assetFile("lookup.json").readText())
        assertTrue(lookup.size > 25_000)

        val details = json.decodeFromString<Map<String, WordDetail>>(assetFile("word-details.json").readText())
        assertTrue(details.size >= 10_800)

        val sentences = json.decodeFromString<Map<String, List<List<String>>>>(assetFile("sentences.json").readText())
        assertTrue(sentences.size > 2500)
        val cet6FullSentences = json.decodeFromString<Map<String, List<List<String>>>>(assetFile("sentences/cet6_full.json").readText())
        assertTrue(cet6FullSentences.keys.none { it in sentences })
        val mergedCet6FullKeys = sentences.keys + cet6FullSentences.keys
        assertEquals(5406, wb.books["cet6_full"]!!.count { it in mergedCet6FullKeys })

        val idx = json.decodeFromString<List<ArticleSummary>>(assetFile("articles-index.json").readText())
        assertEquals(2194, idx.size)
        assertTrue(idx.map { it.bookKey }.distinct().size >= 300)
        assertTrue(idx.count { it.era == "现代" } >= 1600)
        assertTrue(idx.all { it.bookTitleZh.isNotBlank() && it.bookKey.isNotBlank() })

        val catFiles = idx.map { it.catFile }.distinct()
        var totalArticles = 0
        for (cat in catFiles) {
            val list = json.decodeFromString<List<Article>>(assetFile("articles/$cat.json").readText())
            totalArticles += list.size
        }
        assertEquals(2194, totalArticles)

        val feed = json.decodeFromString<List<FeedEntry>>(assetFile("feed.json").readText())
        assertEquals(1083, feed.size)

        val letters = json.decodeFromString<StoryLettersFile>(assetFile("story-letters.json").readText())
        assertTrue(letters.scenes.containsKey(letters.start))
        assertEquals(3, letters.endings.size)
        assertTrue(letters.glossary.isNotEmpty())

        val sprites = json.decodeFromString<SpriteCatalogFile>(assetFile("sprites.json").readText())
        assertEquals(143, sprites.catalog.size)
        for (entry in sprites.catalog) {
            val f = artFile("story/${entry.file}")
            assertTrue("Missing sprite asset: ${entry.file}", f.exists())
        }

        val covers = json.decodeFromString<List<String>>(assetFile("covers-index.json").readText())
        assertEquals(296, covers.size)
        for (gid in covers) {
            val f = artFile("covers/$gid.webp")
            assertTrue("Missing cover asset: $gid.webp", f.exists())
        }

        for (bg in GalgameEngine.ALL_BACKDROPS) {
            val f = artFile("story/${bg.file}")
            assertTrue("Missing story backdrop asset: ${bg.file}", f.exists())
            val animePath = GalgameEngine.animeBackdropFor(bg.file)
            val af = artFile("story/$animePath")
            assertTrue("Missing pure anime backdrop asset: $animePath", af.exists())
        }
        for (cg in StoryCgCatalog.bundledCgs) {
            val f = artFile("story/${cg.filePath}")
            assertTrue("Missing bundled CG/standee asset: ${cg.filePath}", f.exists())
        }

        for (book in BOOK_IDS) {
            val chatEx = json.decodeFromString<ChatExamplesFile>(assetFile("chat-examples/$book.json").readText())
            assertTrue("chat-examples/$book non-empty", chatEx.s.isNotEmpty() && chatEx.w.isNotEmpty())

            val story = json.decodeFromString<BookStory>(assetFile("stories/$book.json").readText())
            val bgs0 = GalgameEngine.chapterBackdrops(book, emptyList())
            val scene0 = GalgameEngine.bookScene(story, emptyList())
            assertTrue("story/$book opening beats", GalgameEngine.buildBeats(scene0, bgs0).isNotEmpty())
            val bgsEnd = GalgameEngine.chapterBackdrops(book, listOf(0, 0, 0, 0, 0))
            val ending = GalgameEngine.bookScene(story, listOf(0, 0, 0, 0, 0))
            assertTrue("story/$book ending beats", GalgameEngine.buildBeats(ending, bgsEnd).isNotEmpty())
        }
    }

    private fun artFile(rel: String): File {
        val candidates = listOf(
            File("src/main/assets/art/$rel"),
            File("app/src/main/assets/art/$rel"),
        )
        return candidates.firstOrNull { it.exists() } ?: candidates.first()
    }
}
