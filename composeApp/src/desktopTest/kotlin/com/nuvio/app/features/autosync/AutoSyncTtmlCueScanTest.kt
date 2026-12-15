package com.nuvio.app.features.autosync

import com.nuvio.app.features.player.SubtitleSyncCue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-158: TTML paragraphs were found with a backtracking pattern that rescanned the rest of
 * the file for every paragraph that never closes (37.9 s for 40,000 of them on the Mac), with a
 * cancel check only once per 64 matches. The scan now stops at the first missing close and
 * checks for a cancel per paragraph; well-formed TTML gives the same cues as before.
 */
class AutoSyncTtmlCueScanTest {
    private val ttmlUrl = "https://example.invalid/subtitles.ttml"

    @Test
    fun wellFormedTtmlParsesAsBefore() {
        val text = """
            <?xml version="1.0" encoding="utf-8"?>
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttp="http://www.w3.org/ns/ttml#parameter" ttp:frameRate="25"><body><div>
            <p begin="00:00:05.000" end="00:00:07.500">Second <span tts:color="red">line</span></p>
            <P BEGIN="1s" END="2.5s">First<br/>cue</P>
            <p begin="00:00:10:05" end="00:00:12:00">Frames</p>
            <p begin="12s">No end</p>
            <p end="20s">No begin</p>
            <p begin="30s" end="29s">Backwards</p>
            <p begin="40s" end="41s">   </p>
            <para begin="50s" end="51s">Not a paragraph</para>
            <p
              begin="60s" end="61s">Multi
            line &amp; more</p>
            <p start="80s" end="81s">Start attribute</p>
            <p begin="70s" end="71s">Outer<p>inner</p>
            <p begin="90s" end="91s">Never closed
            </div></body></tt>
        """.trimIndent()

        assertEquals(
            listOf(
                SubtitleSyncCue(startTimeMs = 1_000, endTimeMs = 2_500, text = "First\ncue"),
                SubtitleSyncCue(startTimeMs = 5_000, endTimeMs = 7_500, text = "Second line"),
                SubtitleSyncCue(startTimeMs = 10_200, endTimeMs = 12_000, text = "Frames"),
                SubtitleSyncCue(startTimeMs = 12_000, endTimeMs = 15_000, text = "No end"),
                SubtitleSyncCue(startTimeMs = 60_000, endTimeMs = 61_000, text = "Multi\nline & more"),
                SubtitleSyncCue(startTimeMs = 70_000, endTimeMs = 71_000, text = "Outerinner"),
                SubtitleSyncCue(startTimeMs = 80_000, endTimeMs = 81_000, text = "Start attribute"),
            ),
            AutoSyncSubtitleCueParser.parse(text, ttmlUrl),
        )
    }

    @Test
    fun unclosedParagraphsStopTheScanInsteadOfRescanningTheFile() {
        val text = buildString {
            append("""<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="1s" end="2s">Closed</p>""")
            repeat(20_000) { append("<p>") }
            append("</div></body></tt>")
        }
        // A real timing check: the old scan took seconds here (quadratic in the paragraph count),
        // the index scan takes milliseconds. The budget leaves room for a slow, busy machine.
        val started = System.nanoTime()
        val cues = AutoSyncSubtitleCueParser.parse(text, ttmlUrl)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(listOf(SubtitleSyncCue(startTimeMs = 1_000, endTimeMs = 2_000, text = "Closed")), cues)
        assertTrue(elapsedMs < 2_000, "parsing 20,000 unclosed paragraphs took $elapsedMs ms")
    }

    @Test
    fun cancelIsCheckedForEveryParagraph() {
        val text = buildString {
            append("""<tt xmlns="http://www.w3.org/ns/ttml"><body><div>""")
            repeat(200) { index -> append("""<p begin="${index}s" end="${index}.5s">cue $index</p>""") }
            append("</div></body></tt>")
        }
        var checks = 0
        val cancelled = assertFailsWith<IllegalStateException> {
            AutoSyncSubtitleCueParser.parse(text = text, sourceUrl = ttmlUrl, cancellationCheck = {
                if (++checks == 10) throw IllegalStateException("cancelled")
            })
        }
        assertEquals("cancelled", cancelled.message)
    }
}
