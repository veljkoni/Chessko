package com.veljkoni.chessko

import com.veljkoni.chessko.logic.FigureState
import com.veljkoni.chessko.logic.FigureState.CURRENT
import com.veljkoni.chessko.logic.FigureState.EARNED
import com.veljkoni.chessko.logic.FigureState.LOCKED
import com.veljkoni.chessko.logic.PathProgress
import com.veljkoni.chessko.logic.StepState
import com.veljkoni.chessko.models.PieceType
import org.junit.Assert.assertEquals
import org.junit.Test

class PathProgressTest {

    private val ids = listOf("a", "b", "c", "d")

    @Test
    fun emptyProgressUnlocksOnlyTheFirstStep() {
        val s = PathProgress.stepStates(ids, emptySet())
        assertEquals(StepState.AVAILABLE, s["a"])
        assertEquals(StepState.LOCKED, s["b"])
        assertEquals(StepState.LOCKED, s["c"])
        assertEquals(StepState.LOCKED, s["d"])
    }

    @Test
    fun completingAStepUnlocksExactlyTheNextOne() {
        val s = PathProgress.stepStates(ids, setOf("a"))
        assertEquals(StepState.COMPLETED, s["a"])
        assertEquals(StepState.AVAILABLE, s["b"])
        assertEquals(StepState.LOCKED, s["c"])
    }

    /**
     * Dostupan je PRVI NEZAVRSEN u redosledu, ne "onaj posle poslednjeg
     * zavrsenog". Sa rupom (a i c zavrseni, b nije) dostupan mora biti b.
     */
    @Test
    fun aGapInProgressMakesTheGapAvailableNotTheStepAfterTheLastCompleted() {
        val s = PathProgress.stepStates(ids, setOf("a", "c"))
        assertEquals(StepState.COMPLETED, s["a"])
        assertEquals(StepState.AVAILABLE, s["b"])
        assertEquals(StepState.COMPLETED, s["c"])
        assertEquals(StepState.LOCKED, s["d"])
    }

    @Test
    fun goalIsOneStepOrThreePuzzles() {
        assertEquals(false, PathProgress.goalMet(steps = 0, puzzles = 0))
        assertEquals(false, PathProgress.goalMet(steps = 0, puzzles = 2))
        assertEquals(true, PathProgress.goalMet(steps = 0, puzzles = 3))
        assertEquals(true, PathProgress.goalMet(steps = 1, puzzles = 0))
    }

    /** Kartica „Danas: 1 / 1 korak" (spec § 8) — traka puna tacno kad je cilj ispunjen. Isto kao iOS. */
    @Test
    fun dailyGoalCardAgreesWithGoalMet() {
        for (steps in 0..3) for (puzzles in 0..5) {
            val g = PathProgress.dailyGoal(steps, puzzles)
            assertEquals("steps $steps puzzles $puzzles", PathProgress.goalMet(steps, puzzles), g.done >= g.goal)
            assertEquals(true, g.done <= g.goal)
        }
        assertEquals(PathProgress.DailyGoal(false, 0, 1), PathProgress.dailyGoal(0, 0))
        assertEquals(PathProgress.DailyGoal(true, 2, 3), PathProgress.dailyGoal(0, 2))
        assertEquals(PathProgress.DailyGoal(false, 1, 1), PathProgress.dailyGoal(2, 5))
    }

    @Test
    fun streakCountsConsecutiveDaysEndingToday() {
        val days = setOf("2026-09-11", "2026-09-12", "2026-09-13")
        assertEquals(3, PathProgress.currentStreak(days, today = "2026-09-13"))
    }

    /**
     * NAJVAZNIJI test ove faze. Ako cilj DANAS jos nije ispunjen, niz se broji
     * od juce — dan jos traje. Bez ovoga bi korisniku streak nestajao svako
     * jutro, pre nego sto uopste stigne da odigra nesto.
     */
    @Test
    fun streakSurvivesADayThatHasNotEndedYet() {
        val days = setOf("2026-09-11", "2026-09-12")
        assertEquals(2, PathProgress.currentStreak(days, today = "2026-09-13"))
    }

    @Test
    fun aMissedDayBreaksTheStreak() {
        val days = setOf("2026-09-10", "2026-09-11")
        assertEquals(0, PathProgress.currentStreak(days, today = "2026-09-13"))
    }

    @Test
    fun noHistoryMeansNoStreak() {
        assertEquals(0, PathProgress.currentStreak(emptySet(), today = "2026-09-13"))
    }

    /**
     * Dan ulazi kao string bas zato da test ne zavisi ni od vremenske zone ni
     * od trenutka pokretanja. Neispravan datum ne sme da srusi ekran Puta.
     */
    @Test
    fun malformedTodayYieldsZeroInsteadOfCrashing() {
        assertEquals(0, PathProgress.currentStreak(setOf("2026-09-13"), today = "juce"))
    }

    // Figure u sceni Puta — isto kao iOS `figuresFollowChapterProgress` i ostali.

    @Test
    fun figuresFollowChapterProgress() {
        val total = listOf(3, 2, 3, 3, 3, 3)
        val twoDone = listOf(EARNED, EARNED, CURRENT, LOCKED, LOCKED, LOCKED)
        assertEquals(twoDone, PathProgress.figures(listOf(3, 2, 0, 0, 0, 0), total))
        assertEquals(twoDone, PathProgress.figures(listOf(3, 2, 1, 0, 0, 0), total))
        assertEquals(listOf(CURRENT) + List(5) { LOCKED }, PathProgress.figures(List(6) { 0 }, total))
        assertEquals(List(6) { EARNED }, PathProgress.figures(total, total))
    }

    /** Zavrseno poglavlje ostaje osvetljeno i iza rupe; trenutno je samo prvo nezavrseno. */
    @Test
    fun figuresKeepAFinishedChapterAfterAGap() {
        assertEquals(listOf(CURRENT, EARNED, LOCKED), PathProgress.figures(listOf(0, 2, 0), listOf(3, 2, 3)))
    }

    @Test
    fun figuresSurviveAnUnexpectedCurriculum() {
        assertEquals(emptyList<FigureState>(), PathProgress.figures(emptyList(), emptyList()))
        // Kraci spisak uradjenog = nula uradjenih; prazno poglavlje se ne moze osvojiti.
        assertEquals(listOf(EARNED, CURRENT), PathProgress.figures(listOf(3), listOf(3, 2)))
        assertEquals(listOf(LOCKED, CURRENT), PathProgress.figures(listOf(0, 0), listOf(0, 2)))
    }

    /** Svako poglavlje isporucenog kurikuluma ima svoju figuru, redom iz spec-a. */
    @Test
    fun everyShippedChapterHasItsOwnFigure() {
        val ids = listOf("basics", "notation", "opening", "tactics", "middlegame", "endgame")
        assertEquals(
            listOf(PieceType.PAWN, PieceType.KNIGHT, PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN, PieceType.KING),
            ids.map { PathProgress.figureFor(it) }
        )
        assertEquals(null, PathProgress.figureFor("novo-poglavlje"))
    }
}
