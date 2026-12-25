package com.veljkoni.chessko.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locF
import com.veljkoni.chessko.logic.locMove
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.viewmodels.MistakePhase
import com.veljkoni.chessko.viewmodels.MistakePracticeViewModel

// MARK: - Vezba sopstvenih gresaka
//
// Isti raspored kao zadatak: naslov i red ispod, tabla, dugme. iOS:
// `Views/MistakePracticeView.swift`.

@Composable
fun MistakePracticeView(onClose: () -> Unit) {
    val context = LocalContext.current
    // `remember`, ne `ViewModelStore` (kao `StepPracticeView`), pa se zvuk i provera motora
    // oslobadjaju ovde, a ne u `onCleared()`.
    val viewModel = remember { MistakePracticeViewModel(context.applicationContext as Application) }
    DisposableEffect(Unit) { onDispose { viewModel.close() } }

    Column(modifier = Modifier.fillMaxSize().background(DS.ground)) {
        AnalysisTitleBar(loc("Moje greške"), onClose)
        if (viewModel.phase == MistakePhase.FINISHED) {
            Finished(viewModel, onClose)
            return@Column
        }
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isTablet = isTabletWindow()
            if (maxWidth > maxHeight) {
                val side = minOf(
                    boardSide(maxWidth, maxHeight, isTablet, isLandscape = true, phoneHeightReserve = DS.Space.l * 2),
                    maxWidth * 0.6f
                ).coerceAtLeast(200.dp)
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = DS.Space.l),
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.xl, Alignment.CenterHorizontally)
                ) {
                    PracticeBoard(viewModel, fullBleed = false, Modifier.padding(vertical = DS.Space.l).size(side))
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .widthIn(max = TabletPanelWidth)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = DS.Space.l),
                        verticalArrangement = Arrangement.spacedBy(DS.Space.l)
                    ) {
                        Heading(viewModel)
                        Actions(viewModel)
                    }
                }
            } else {
                // Ispod table moraju da stanu objasnjenje i dugme; ostatak uzima tabla.
                val side = minOf(boardSide(maxWidth, maxHeight, isTablet, isLandscape = false), maxHeight - 230.dp)
                    .coerceAtLeast(200.dp)
                val fullBleed = side >= maxWidth - 0.5.dp
                // Uza tabla (nizak ekran) ne suzava tekst na telefonu.
                val columnWidth = if (isTablet) side else maxWidth
                val margin = if (isTablet) 0.dp else 20.dp
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.width(columnWidth).padding(bottom = DS.Space.l),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Heading(viewModel, Modifier.padding(horizontal = margin))
                        PracticeBoard(viewModel, fullBleed, Modifier.padding(vertical = DS.Space.l).size(side))
                        Box(modifier = Modifier.padding(horizontal = margin)) { Actions(viewModel) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PracticeBoard(viewModel: MistakePracticeViewModel, fullBleed: Boolean, modifier: Modifier) {
    AnalysisBoard(
        state = viewModel.state,
        isFlipped = viewModel.playerColor == PieceColor.BLACK,
        lastMove = viewModel.lastMove,
        selected = viewModel.selected,
        legalMoves = viewModel.legalMoves,
        fullBleed = fullBleed,
        onTap = viewModel::tap,
        modifier = modifier
    )
}

// MARK: - Naslov

@Composable
private fun Heading(viewModel: MistakePracticeViewModel, modifier: Modifier = Modifier) {
    val better = locMove(viewModel.betterNotation)
    val status = when (viewModel.phase) {
        MistakePhase.PLAYING, MistakePhase.FINISHED -> null
        MistakePhase.CHECKING -> PuzzleStatus(loc("Proveravam…"))
        MistakePhase.UNVERIFIED -> PuzzleStatus(loc("Provera nije uspela. Pokušaj ponovo."))
        MistakePhase.WRONG -> PuzzleStatus(loc("Pogrešno. Pokušaj ponovo."), InstructionTone.WRONG)
        MistakePhase.SOLVED -> PuzzleStatus(
            if (viewModel.foundAlternative) locF("I to je dobar potez. Motor bi igrao %s.", better)
            else locF("Tačno: %s.", better),
            InstructionTone.SOLVED
        )
        MistakePhase.SHOWN -> PuzzleStatus(locF("Bolje: %s", better))
    }
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = 84.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = locF("Greška %d od %d", viewModel.index + 1, viewModel.queue.size),
            color = DS.inkMuted,
            style = Type.footnote
        )
        Text(
            text = loc("Nađi bolji potez"),
            color = DS.ink,
            style = Type.screen,
            modifier = Modifier.semantics { heading() }
        )
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            status?.tone?.icon?.let { DSIcon(it, size = 16.dp, tint = status.tone.tint) }
            Text(
                text = status?.text ?: locF("U partiji je odigrano %s.", locMove(viewModel.playedNotation)),
                color = if (status == null) DS.inkMuted else DS.ink,
                style = Type.body
            )
        }
    }
}

// MARK: - Dugmad

@Composable
private fun Actions(viewModel: MistakePracticeViewModel) {
    when (viewModel.phase) {
        MistakePhase.SOLVED, MistakePhase.SHOWN -> PuzzleButton(
            icon = "desno",
            label = loc("Dalje"),
            onClick = { viewModel.next() },
            primary = true,
            modifier = Modifier.fillMaxWidth()
        )
        else -> PuzzleButton(
            icon = "oko",
            label = loc("Prikaži rešenje"),
            onClick = { viewModel.showSolution() },
            enabled = viewModel.canMove,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ColumnScope.Finished(viewModel: MistakePracticeViewModel, onClose: () -> Unit) {
    Column(
        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.l, Alignment.CenterVertically)
    ) {
        DSIcon("kvacica", size = 40.dp, tint = DS.success)
        Text(text = loc("Gotovo za danas"), color = DS.ink, style = Type.screen, textAlign = TextAlign.Center)
        Text(
            text = locF("Iz prvog pokušaja: %d od %d.", viewModel.correctCount, viewModel.queue.size),
            color = DS.inkMuted,
            style = Type.body,
            textAlign = TextAlign.Center
        )
        PuzzleButton(
            icon = "kvacica",
            label = loc("Zatvori"),
            onClick = onClose,
            primary = true,
            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth()
        )
    }
}
