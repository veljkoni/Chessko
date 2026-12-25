package com.veljkoni.chessko

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.veljkoni.chessko.logic.ArchiveSnapshot
import com.veljkoni.chessko.logic.ArchivedGame
import com.veljkoni.chessko.logic.ArchivedOpponent
import com.veljkoni.chessko.logic.ArchivedResult
import com.veljkoni.chessko.logic.GameArchive
import com.veljkoni.chessko.logic.SavedMistake
import com.veljkoni.chessko.models.MistakeTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Fajl arhive (`org.json` radi samo na uredjaju). Pravila su u JVM `MistakeTest`-u. */
@RunWith(AndroidJUnit4::class)
class GameArchiveFileTest {

    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "archive-test")
        .apply { deleteRecursively(); mkdirs() }
    private val file = File(dir, "archive.json")

    @After
    fun cleanUp() { dir.deleteRecursively() }

    private val moves = "e2e4 e7e5 g1f3 b8c6 f1c4 d7d6 b1c3 c8g4 h2h3 g4h5".split(" ")

    @Test
    fun survivesRestart() {
        val archive = GameArchive.ofFile(file)
        archive.add(ArchivedOpponent.ONLINE, false, ArchivedResult.LOSS, moves, "2026-12-25")
        archive.add(ArchivedOpponent.FRIEND, null, ArchivedResult.WHITE_WON, moves, "2026-12-26")
        val reopened = GameArchive.ofFile(file)
        assertEquals(2, reopened.snapshot.games.size)
        assertEquals(archive.snapshot, reopened.snapshot)
        assertNull(reopened.snapshot.games[0].playerIsWhite)
        assertEquals(false, reopened.snapshot.games[1].playerIsWhite)
    }

    /** Oblik koji pise iOS `JSONEncoder`: polja bez vrednosti nedostaju, nisu `null`. */
    @Test
    fun readsTheFileIosWrites() {
        file.writeText(
            """{"games":[{"analyzed":true,"accuracy":81.5,"day":"2026-12-25","id":"ab","moves":["e2e4"],
               "opponent":"computer","playerIsWhite":true,"result":"loss"},
               {"analyzed":false,"day":"2026-12-24","id":"cd","moves":[],"opponent":"friend","result":"blackWon"}],
               "mistakes":[{"better":"d1h5","box":2,"due":"2026-12-28","fen":"x w","id":"ab:4","learned":false,
               "played":"d1f3","scoreBefore":120,"theme":"hanging"}]}"""
        )
        assertEquals(
            ArchiveSnapshot(
                games = listOf(
                    ArchivedGame("ab", "2026-12-25", ArchivedOpponent.COMPUTER, true, ArchivedResult.LOSS, listOf("e2e4"), 81.5, true),
                    ArchivedGame("cd", "2026-12-24", ArchivedOpponent.FRIEND, null, ArchivedResult.BLACK_WON, emptyList())
                ),
                mistakes = listOf(
                    SavedMistake("ab:4", "x w", "d1f3", "d1h5", MistakeTheme.HANGING, 120, 2, "2026-12-28", false)
                )
            ),
            GameArchive.ofFile(file).snapshot
        )
    }

    @Test
    fun damagedFileIsSetAsideNotDeleted() {
        file.writeText("{\"games\": [oops")
        val archive = GameArchive.ofFile(file)
        assertEquals(ArchiveSnapshot(), archive.snapshot)
        assertFalse(file.exists())
        assertTrue(File(dir, "archive.json.corrupt").readText().contains("oops"))
        archive.add(ArchivedOpponent.COMPUTER, true, ArchivedResult.WIN, moves, "2026-12-25")
        assertEquals(1, GameArchive.ofFile(file).snapshot.games.size)
    }
}
