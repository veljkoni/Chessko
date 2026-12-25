package com.veljkoni.chessko.ui

import com.veljkoni.chessko.ui.theme.ButtonShape
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locF

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.veljkoni.chessko.logic.StatsManager
import com.veljkoni.chessko.ui.theme.dsPrimaryButtonColors
import com.veljkoni.chessko.logic.BoardSizing
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.models.CurriculumStep
import com.veljkoni.chessko.models.StepKind
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.viewmodels.PuzzlePhase
import com.veljkoni.chessko.viewmodels.PuzzleViewModel

// MARK: - Pokretac koraka `practice`/`test` (Faza 6c, Task 6)
//
// Ekran je NAMERNO tanak. Ceo tok resavanja (tap, provera poteza,
// protivnikov odgovor, rejting, dnevni cilj) vec zivi u `PuzzleViewModel`-u i
// deli se sa tabom Zadaci; ovde se dodaje samo ono sto korak ima a
// pojedinacan zadatak nema — red zadataka, traka napretka i zavrsetak koraka.
//
// Dve stvari koje ekran svesno NE nudi:
// 1. "Prikazi resenje" — na tabu Zadaci je izlaz iz zaglavljenog zadatka; u
//    koraku Puta bi bio izlaz iz same PROVERE.
// 2. "Sledeci zadatak" — red je fiksan i napunjen unapred; sledeci stize sam
//    kad se tekuci resi.
//
// Sopstveni `PuzzleViewModel` (NE `viewModel()`/deljena instanca) je bitan:
// deljeni model bi ulaskom u korak pregazio zadatak dana koji korisnik ima
// zapocet na tabu Zadaci, i obrnuto.
@Composable
fun StepPracticeView(step: CurriculumStep, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    // `PuzzleViewModel` vise NEMA autoload u `init`-u (Faza 6c, Task 7) -- pravljenje
    // instance ovde vise ne pokrece ucitavanje dnevnog zadatka koje bi se trkalo sa
    // `startStepPractice()` ispod.
    val viewModel = remember { PuzzleViewModel(app) }

    // `viewModel` je napravljen kroz `remember`, NE kroz `ViewModelStore`, pa mu se
    // `onCleared()` NIKAD ne izvrsi -- `SoundManager` (nije singleton, svaki
    // `PuzzleViewModel` pravi SVOJ `SoundPool`) bi bez ovoga procureo na svaki izlazak
    // iz koraka. Isti obrazac kao `ChessClockView.kt` (`DisposableEffect` + `release()`).
    DisposableEffect(Unit) {
        onDispose { viewModel.releaseSounds() }
    }

    // `step.id` kao kljuc: ako se ikad otvori drugi korak dok je ovaj ekran
    // ziv (nije slucaj danas), red se ponovo puni za novi korak.
    LaunchedEffect(step.id) { viewModel.startStepPractice(step) }

    val isTablet = isTabletWindow()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        // Isti raspored kao Zadaci, uz napredak; tabla se smanjuje samo koliko mora da
        // dugme stane bez skrolovanja. Telefon u pejzazu zadrzava rezervu po visini.
        val blockHeights = remember { mutableStateMapOf<String, Int>() }
        val measuredBlocks = with(LocalDensity.current) { blockHeights.values.sum().toDp() }
        fun Modifier.measured(block: String) = onSizeChanged { blockHeights[block] = it.height }
        val layout = BoardSizing.portrait(
            maxWidth.value, maxHeight.value, isTablet,
            regular = BoardSizing.PuzzleChrome.STEP,
            tight = BoardSizing.PuzzleChrome.STEP_TIGHT,
            measuredBlocks = measuredBlocks.value,
            enlargedText = LocalDensity.current.fontScale > 1f
        )
        val chrome = layout.chrome
        val side = if (isLandscape) stepBoardSide(maxWidth, maxHeight, isTablet, isLandscape) else layout.side.dp
        val fullBleed = side >= maxWidth - 0.5.dp
        val columnWidth = if (isTablet || isLandscape) side else maxWidth
        val margin = if (isTablet || isLandscape) 0.dp else 20.dp
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.padding(horizontal = DS.Space.l)) {
                StepHeader(title = stepTitle(step), onClose = onClose)
            }

            when (viewModel.phase) {
                PuzzlePhase.LOADING -> Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = DS.accent)
                }
                PuzzlePhase.NETWORK_ERROR -> Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = DS.Space.l),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // Dekorativna: poruka o gresci stoji odmah ispod ikone.
                        DSIcon("info", size = 40.dp, tint = DS.warning)
                        Spacer(modifier = Modifier.height(DS.Space.s))
                        Text(
                            text = viewModel.networkErrorMessage,
                            color = DS.ink,
                            style = Type.body,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                else -> {
                    val settings = remember { SettingsManager.getInstance(context) }
                    val activeTheme = remember(settings.boardTheme) {
                        BoardTheme.values().find { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC
                    }
                    val activeStyle = remember(settings.pieceStyle) {
                        PieceStyle.values().find { it.rawValue == settings.pieceStyle } ?: PieceStyle.defaultStyle
                    }
                    val board: @Composable () -> Unit = {
                        BoardView(
                            board = viewModel.gameState.board,
                            isFlipped = viewModel.isFlipped,
                            selectedPosition = viewModel.selectedPosition,
                            legalMoves = viewModel.legalMovesForSelected,
                            lastMove = viewModel.lastMove,
                            gameStatus = viewModel.gameState.status,
                            boardTheme = activeTheme,
                            pieceStyle = activeStyle,
                            showCoordinates = settings.showCoordinates,
                            showLastMoveHighlight = settings.showLastMoveHighlight,
                            showLegalMoves = settings.showLegalMoves,
                            fullBleed = fullBleed,
                            onTap = { pos -> viewModel.tap(pos) },
                            modifier = Modifier.size(side)
                        )
                    }
                    val heading: @Composable () -> Unit = {
                        StepPuzzleHeading(viewModel, step.isThemePractice, titleLines = if (isLandscape && !isTablet) 2 else 1)
                    }
                    val progressHeader: @Composable () -> Unit = {
                        ProgressHeader(
                            progress = viewModel.stepProgress,
                            requiresFlawless = viewModel.stepRequiresFlawless,
                            finished = isStepFinished(viewModel.stepProgress, viewModel.stepFailed)
                        )
                    }
                    val stats: @Composable () -> Unit = {
                        viewModel.currentPuzzle?.let { puzzle ->
                            val playerRating = remember(viewModel.phase, puzzle) {
                                StatsManager.getInstance(context).puzzleRating
                            }
                            PuzzleStats(puzzle.rating, puzzle.difficultyLabel, playerRating)
                        }
                    }
                    val footer: @Composable () -> Unit = {
                        StepFooter(progress = viewModel.stepProgress, stepFailed = viewModel.stepFailed, isTheme = step.isThemePractice, onClose = onClose)
                    }
                    if (isTablet && isLandscape) {
                        // spec § 13: korak vezbe u pejzazu na tabletu isto kao Zadaci —
                        // tabla + panel 400 centrirani kao par, vrhovi poravnati.
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DS.Space.xl, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.padding(vertical = DS.Space.xl)) { board() }
                            Column(
                                modifier = Modifier
                                    .width(TabletPanelWidth)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = DS.Space.xl),
                                verticalArrangement = Arrangement.spacedBy(DS.Space.l)
                            ) {
                                heading()
                                progressHeader()
                                stats()
                                footer()
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Column(
                                modifier = Modifier.width(columnWidth),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = chrome.titleTop.dp)
                                        .padding(horizontal = margin)
                                        .measured("title")
                                ) { heading() }
                                Box(
                                    modifier = Modifier
                                        .padding(bottom = chrome.titleBottom.dp)
                                        .padding(horizontal = margin)
                                        .measured("progress")
                                        // Razmak iznad je deo mere (nije u `chrome.spacing`).
                                        .padding(top = DS.Space.s)
                                ) { progressHeader() }
                                board()
                                Box(
                                    modifier = Modifier
                                        .padding(top = chrome.statsTop.dp, bottom = chrome.statsBottom.dp)
                                        .padding(horizontal = margin)
                                        .measured("stats")
                                ) { stats() }
                                Box(
                                    modifier = Modifier
                                        .padding(top = chrome.actionsTop.dp, bottom = chrome.actionsBottom.dp)
                                        .padding(horizontal = margin)
                                        .measured("actions")
                                ) { footer() }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepPuzzleHeading(viewModel: PuzzleViewModel, isTheme: Boolean, titleLines: Int) {
    val side = PuzzleStatus(sideToMoveText(viewModel.playerColor))
    val finished = PuzzleStatus(if (isTheme) loc("Vežba je završena") else loc("Korak je završen"), InstructionTone.SOLVED)
    val status = when {
        isStepFinished(viewModel.stepProgress, viewModel.stepFailed) -> finished
        viewModel.phase == PuzzlePhase.PLAYING -> side
        else -> PuzzleStatus(viewModel.statusMessage, viewModel.phase.instructionTone())
    }
    PuzzleHeading(
        title = viewModel.currentPuzzle?.let { puzzleTitle(it.themeList) } ?: loc("Pronađi najbolji potez"),
        status = status,
        reserved = listOf(
            side,
            PuzzleStatus(loc("Pogrešno. Pokušaj ponovo."), InstructionTone.WRONG),
            PuzzleStatus(loc("Greška — test kreće ispočetka"), InstructionTone.WRONG),
            finished
        ),
        titleLines = titleLines
    )
}

/**
 * Strana table za ekrane koraka — zajednicka funkcija `boardSide` (spec § 13).
 * Na telefonu ostaje zatecena rezerva 220 po visini, da tabla u pejzazu ne proguta
 * ceo ekran (isti racun kao iOS). Deli je `StepGameView`.
 */
internal fun stepBoardSide(width: Dp, height: Dp, isTablet: Boolean, isLandscape: Boolean): Dp =
    boardSide(width, height, isTablet, isLandscape,
        // Na tabletu `StepHeader` stoji iznad table u istom prostoru (hrom po § 13);
        // na telefonu ga zatecena rezerva 220 vec ukljucuje.
        chromeTop = if (isTablet) StepHeaderMinHeight else 0.dp,
        phoneHeightReserve = BoardSizing.STEP_PHONE_HEIGHT_RESERVE.dp)

/** Najmanja visina zaglavlja koraka (`StepHeader`). */
internal val StepHeaderMinHeight = 56.dp

/**
 * Zaglavlje ekrana koraka: naslov + „Zatvori" kao tekst-dugme u `accent`
 * (spec § 7, § 3 — nikad `inkMuted`). Deli ga i `StepGameView`.
 */
@Composable
internal fun StepHeader(title: String, onClose: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = StepHeaderMinHeight)
    ) {
        Text(
            text = title,
            color = DS.ink,
            style = Type.heading,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        actions()
        TextButton(onClick = onClose, shape = ButtonShape) {
            Text(text = loc("Zatvori"), color = DS.accent, style = Type.body, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun isStepFinished(progress: Pair<Int, Int>, stepFailed: Boolean): Boolean =
    !stepFailed && progress.second > 0 && progress.first >= progress.second

@Composable
private fun ProgressHeader(progress: Pair<Int, Int>, requiresFlawless: Boolean, finished: Boolean) {
    // Pre nego sto se red napuni total je 0; brojac tada ne sme da kaze
    // "Zadatak 1 od 0".
    val total = maxOf(progress.second, 1)
    val current = minOf(progress.first + 1, total)

    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s), modifier = Modifier.fillMaxWidth()) {
        Text(
            text = locF("Zadatak %d od %d", current, total),
            // spec § 7: `inkMuted` (5,28 / 5,94 na `ground`).
            color = DS.inkMuted,
            style = Type.caption,
            fontWeight = FontWeight.SemiBold
        )

        // spec § 7: reseni segmenti `accent` (7,69 / 7,03), tekuci `accent` 40 %,
        // nereseni `fill` — isto kao iOS. (Ranije je reseno bilo `success`.)
        Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.xs), modifier = Modifier.fillMaxWidth()) {
            for (index in 0 until total) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            when {
                                index < progress.first -> DS.accent
                                index == progress.first && !finished -> DS.accent.copy(alpha = 0.4f)
                                else -> DS.fill
                            }
                        )
                )
            }
        }

        if (requiresFlawless) {
            // Ostaje i posle kraja (nevidljivo), da tabla ne skoci.
            // spec § 7: tekst testa u `warning` direktno na `ground` — posle
            // promene tokena (§ 2) 5,16 / 9,27, preko AA, pa tonirana podloga
            // vise nije potrebna. Isto kao iOS.
            Text(
                text = loc("Test mora biti rešen bez greške"),
                color = DS.warning,
                style = Type.caption,
                modifier = if (finished) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier
            )
        }
    }
}

/**
 * Dugme koraka: tek kad je resen SVAKI zadatak iz reda. Za `test` ovo je dostizno
 * samo bez greske — prva greska ga vrati na pocetak sa novim zadacima. Visina je
 * stalna, da tabla ne skoci.
 */
@Composable
private fun StepFooter(progress: Pair<Int, Int>, stepFailed: Boolean, isTheme: Boolean, onClose: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        // `!stepFailed` je drugi branik za isti slucaj koji `isPlayerTurn` vec gasi na
        // izvoru: pao test NIJE zavrsen korak, ma koliko zadataka bilo reseno.
        if (isStepFinished(progress, stepFailed)) {
            Button(
                shape = ButtonShape,
                onClick = onClose,
                colors = dsPrimaryButtonColors(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(text = if (isTheme) loc("Zatvori") else loc("Nazad na Put"), style = Type.body, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/// Isti tekst koji red nosi na ekranu Puta — korisnik dolazi sa tog ekrana i
/// mora da prepozna gde je usao.
private fun stepTitle(step: CurriculumStep): String = when (val k = step.kind) {
    is StepKind.Practice -> locF("Vežba · %d", k.count)
    is StepKind.Test -> locF("Test · %d", k.count)
    else -> loc("Put")
}
