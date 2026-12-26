package com.veljkoni.chessko

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.veljkoni.chessko.logic.GameDifficulty
import com.veljkoni.chessko.models.Position
import com.veljkoni.chessko.viewmodels.GameViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Zavrsnica koju treba dobiti: broji se samo pobeda, a posle remija ista pozicija krece iznova. */
@RunWith(AndroidJUnit4::class)
class StepMustWinTest {
    @Test
    fun onlyAWinCountsAndRetryRestoresThePosition() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        val fen = "k7/8/1K6/8/8/8/2Q5/8 w - - 0 1"
        GameViewModel.clearStepSave(app, "test.mustwin")
        instrumentation.runOnMainSync {
            val vm = GameViewModel(app, GameViewModel.stepSaveKey("test.mustwin"))
            try {
                vm.startStepGame(GameDifficulty.BEGINNER, fen)
                assertFalse(vm.playerWon)
                vm.tap(Position(6, 2))
                vm.tap(Position(1, 2))
                assertTrue("Dc7 je pat", vm.isGameOver)
                assertFalse("remi nije pobeda", vm.playerWon)

                vm.startStepGame(GameDifficulty.BEGINNER, fen)
                assertFalse(vm.isGameOver)
                vm.tap(Position(6, 2))
                vm.tap(Position(0, 2))
                assertTrue("Dc8 je mat", vm.isGameOver)
                assertTrue(vm.playerWon)
            } finally {
                vm.releaseSounds()
                GameViewModel.clearStepSave(app, "test.mustwin")
            }
        }
    }
}
