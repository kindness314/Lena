package com.lena.study

import com.lena.study.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalgameEngineTest {
    @Test
    fun buildsSceneAndSplitsAlignedBeatsWithoutDroppingText() {
        val stubStory = BookStory(
            title = listOf("Salt Line", "盐线以北"),
            opening = StoryChapter(
                title = listOf("Ch 1", "第一章"),
                text = listOf(
                    listOf("Rain fell on the pier. Lena opened the notebook.", "雨落在码头上。Lena 翻开了笔记本。"),
                    listOf("Five lines used to run here.", "这里曾有五条线路。"),
                ),
            ),
            openingChoice = StoryChoice(listOf("Go", "出发"), listOf("Next", "下一章")),
            expansion = listOf(
                listOf(listOf("An anchor rested by the gate.", "一只锚搁在门边。")),
            ),
        )
        val scene = GalgameEngine.bookScene(stubStory, emptyList())
        assertEquals(3, scene.text.size)
        val beats = GalgameEngine.buildBeats(scene, 4)
        assertTrue(beats.size >= 4)
        assertTrue(beats.any { it.en.contains("anchor") })
    }
}
