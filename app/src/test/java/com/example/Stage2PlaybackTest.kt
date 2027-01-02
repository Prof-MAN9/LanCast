package com.example

import com.example.model.CastMediaKind
import com.example.model.HistoryItem
import com.example.util.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage2PlaybackTest {

    @Test
    fun subtitleParser_parsesSrtAndConvertsToWebVtt() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,250
            Hello, world!
            Second line

            2
            00:01:02,000 --> 00:01:05,750
            Another cue
        """.trimIndent()

        assertFalse(SubtitleParser.isWebVtt(srt))
        val cues = SubtitleParser.parse(srt)
        assertEquals(2, cues.size)
        assertEquals(1_500L, cues[0].startMs)
        assertEquals(4_250L, cues[0].endMs)
        assertEquals("Hello, world!\nSecond line", cues[0].text)
        assertEquals(62_000L, cues[1].startMs)

        val vtt = SubtitleParser.toWebVtt(srt)
        assertTrue(vtt.startsWith("WEBVTT\n\n"))
        assertTrue(vtt.contains("00:00:01.500 --> 00:00:04.250"))
        assertTrue(vtt.contains("00:01:02.000 --> 00:01:05.750"))
    }

    @Test
    fun subtitleParser_parsesWebVttAndHandlesBomAndShortTimestamps() {
        val vtt = "\uFEFFWEBVTT\r\n\r\n00:05.100 --> 00:08.900\r\nShort timestamp cue\r\n"
        assertTrue(SubtitleParser.isWebVtt(vtt))
        val cues = SubtitleParser.parse(vtt)
        assertEquals(1, cues.size)
        assertEquals(5_100L, cues[0].startMs)
        assertEquals(8_900L, cues[0].endMs)
        assertEquals("Short timestamp cue", cues[0].text)
    }

    @Test
    fun subtitleParser_skipsMalformedAndZeroDurationCues() {
        val broken = """
            NOTE comment block

            1
            00:00:10,000 --> 00:00:05,000
            Backwards cue

            2
            00:00:12,000 --> 00:00:12,000
            Zero length

            3
            00:00:15,000 --> 00:00:18,000

            4
            00:00:20,000 --> 00:00:24,000
            Valid cue
        """.trimIndent()
        val cues = SubtitleParser.parse(broken)
        assertEquals(1, cues.size)
        assertEquals("Valid cue", cues[0].text)
    }

    @Test
    fun historyMigration_mapsLegacyUrlsWithInferredKinds() {
        val legacy = listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://example.com/song.mp3",
            "https://example.com/photo.jpg",
            "https://example.com/deck.pdf",
            "https://example.com/movie.mp4",
            "   ",
        )
        val migrated = HistoryItem.fromLegacyRecentUrls(legacy, nowMs = 10_000L)
        assertEquals(5, migrated.size)
        assertEquals(CastMediaKind.YOUTUBE, migrated[0].kind)
        assertEquals(CastMediaKind.AUDIO, migrated[1].kind)
        assertEquals(CastMediaKind.IMAGE, migrated[2].kind)
        assertEquals(CastMediaKind.PDF, migrated[3].kind)
        assertEquals(CastMediaKind.VIDEO, migrated[4].kind)
        assertTrue(migrated[0].lastPlayedMs > migrated[1].lastPlayedMs)
        assertFalse(migrated.any { it.isFavorite })
    }

    @Test
    fun historySerialization_roundTripsFavoritesAndResumePosition() {
        val items = listOf(
            HistoryItem(
                id = "h1",
                title = "Documentary",
                urlOrMediaId = "https://example.com/doc.mp4",
                kind = CastMediaKind.VIDEO,
                thumbnailUrl = "https://example.com/thumb.jpg",
                lastPlayedMs = 123_456L,
                isFavorite = true,
                positionSeconds = 245L,
                durationSeconds = 3600L,
                isLocal = false,
            ),
            HistoryItem(
                id = "h2",
                title = "Trip photo",
                urlOrMediaId = "local://abc",
                kind = CastMediaKind.IMAGE,
                lastPlayedMs = 123_000L,
                isFavorite = false,
                isLocal = true,
            ),
        )
        val json = HistoryItem.serializeList(items)
        val restored = HistoryItem.deserializeList(json)
        assertEquals(2, restored.size)
        assertEquals(items[0], restored[0])
        assertEquals(items[1], restored[1])
        assertEquals(emptyList<HistoryItem>(), HistoryItem.deserializeList("not json"))
    }

    @Test
    fun historyCanResume_enforcesStartAndEndThresholdsAndVideoKind() {
        val base = HistoryItem(
            id = "v1",
            title = "Film",
            urlOrMediaId = "https://example.com/film.mp4",
            kind = CastMediaKind.VIDEO,
            durationSeconds = 600L,
        )
        assertFalse(base.copy(positionSeconds = 5L).canResume)
        assertTrue(base.copy(positionSeconds = 10L).canResume)
        assertTrue(base.copy(positionSeconds = 584L).canResume)
        assertFalse(base.copy(positionSeconds = 585L).canResume)
        assertFalse(base.copy(kind = CastMediaKind.AUDIO, positionSeconds = 120L).canResume)
        assertFalse(base.copy(kind = CastMediaKind.YOUTUBE, positionSeconds = 120L).canResume)
        assertTrue(base.copy(durationSeconds = 0L, positionSeconds = 30L).canResume)
    }
}
