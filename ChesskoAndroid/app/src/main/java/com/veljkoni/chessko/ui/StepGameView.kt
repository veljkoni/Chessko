package com.veljkoni.chessko.ui

import com.veljkoni.chessko.ui.theme.DialogShape
import com.veljkoni.chessko.ui.theme.ButtonShape
import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.veljkoni.chessko.models.GameStatus
import com.veljkoni.chessko.models.PieceColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.ui.theme.dsPrimaryButtonColors
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.veljkoni.chessko.logic.HumanOpponent
import com.veljkoni.chessko.logic.BoardSizing
import com.veljkoni.chessko.logic.GameDifficulty
import com.veljkoni.chessko.logic.ProgressStore
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.viewmodels.GameViewModel

// MARK: - Pokretac koraka `game` (Faza 6c, Task 7)
//
// Partija protiv racunara sa tezinom (i opciono startnom pozicijom) iz
// koraka. Ceo tok partije -- tap, legalnost, AI, zvuk, haptika, promocija,
// kraj partije -- vec zivi u `GameViewModel`-u i deli se sa tabom Igra; ovaj
// ekran dodaje samo ono sto korak ima a slobodna partija nema: zavrsetak
// KORAKA.
//
// Tri odluke koje ekran nosi:
// 1. SOPSTVENI `GameViewModel`, sa sopstvenim slotom za cuvanje
//    (`GameViewModel.stepSaveKey(stepId)`). Deljeni primerak (ili zajednicki
//    kljuc) bi ulaskom u korak ucitao/pregazio partiju koju korisnik ima u
//    toku na tabu Igra -- isti razlog zbog kog `StepPracticeView` drzi
//    sopstveni `PuzzleViewModel`.
// 2. Korak se zavrsava kad partija dodje do KRAJA, BEZ OBZIRA NA ISHOD --
//    spec trazi "partija odigrana do kraja", ne pobedu. Predaja je takodje
//    kraj.
// 3. Upis koraka je gejtovan na `pendingStepId`, da se ne bi desio dvaput za
//    isti ulazak (npr. ako se status pozicije ponovo izracuna dok je partija
//    vec gotova).
@Composable
fun StepGameView(
    difficulty: String,
    startFEN: String?,
    stepId: String,
    opponent: HumanOpponent? = null,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val progressStore = remember { ProgressStore.getInstance(app) }

    // Sirov string iz kurikuluma ("beginner", "easy", ...) -- `Curriculum.parse`
    // ga vec proverava protiv `KNOWN_DIFFICULTIES`, pa je ovo mapiranje totalno
    // u praksi; fallback na `MEDIUM` postoji samo da ekran nikad ne padne.
    val gameDifficulty = remember(difficulty) {
        GameDifficulty.values().find { it.name.equals(difficulty, ignoreCase = true) }
            ?: GameDifficulty.MEDIUM
    }

    // Sopstveni model po `stepId`: novi korak dobija nov primerak, a s njim i
    // nov slot za cuvanje (`stepSaveKey`).
    val viewModel = remember(stepId) { GameViewModel(app, GameViewModel.stepSaveKey(stepId)) }

    // `viewModel` je napravljen kroz `remember`, NE kroz `ViewModelStore`, pa mu se
    // `onCleared()` NIKAD ne izvrsi -- `SoundManager` (nije singleton, svaki
    // `GameViewModel` pravi SVOJ `SoundPool`) bi bez ovoga procureo na svaki izlazak
    // iz koraka. Kljuc je `stepId`, isto kao `remember` iznad: ako se `stepId`
    // promeni dok je ekran ziv, STARI model se oslobadja pre nego sto se efekat
    // za novi instalira, ne tek kad ceo ekran nestane. Isti obrazac kao
    // `ChessClockView.kt` (`DisposableEffect` + `release()`).
    DisposableEffect(stepId) {
        onDispose { viewModel.releaseSounds() }
    }

    // `null` znaci "vec upisan" -- zavrsetak se okida TACNO jednom po ulasku,
    // ne na svako ponovno izracunavanje statusa partije.
    var pendingStepId by remember(stepId) { mutableStateOf<String?>(stepId) }

    var showResignConfirm by remember { mutableStateOf(false) }
    var showAnalysis by remember { mutableStateOf(false) }

    // Zavrsnica iz zadate pozicije mora da se dobije; posle remija ili poraza igra se ponovo.
    val mustWin = startFEN != null
    fun stepIsDone() = viewModel.isGameOver && (!mustWin || viewModel.playerWon)

    LaunchedEffect(stepId) {
        viewModel.startStepGame(gameDifficulty, startFEN, opponent)
        // Branik za slucaj da je partija gotova pre nego sto donji efekat ima
        // sta da uporedi. `startStepGame` zavrsenu partiju ne nastavlja (resetuje
        // je), pa je ovo danas nedostizno -- ali uslov zavrsetka stoji na oba
        // puta do njega, isto kao iOS `start()`/`completeStepOnce()`.
        if (stepIsDone() && pendingStepId == stepId) {
            pendingStepId = null
            progressStore.completeStep(stepId)
            GameViewModel.clearStepSave(app, stepId)
        }
    }

    // Reaguje na SVAKU promenu statusa partije (potez, mat, remi, predaja).
    LaunchedEffect(viewModel.gameState.status) {
        if (stepIsDone() && pendingStepId == stepId) {
            pendingStepId = null
            progressStore.completeStep(stepId)
            GameViewModel.clearStepSave(app, stepId)
        }
    }

    val settings = remember { SettingsManager.getInstance(context) }
    val activeTheme = remember(settings.boardTheme) {
        BoardTheme.values().find { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC
    }
    val activeStyle = remember(settings.pieceStyle) {
        PieceStyle.values().find { it.rawValue == settings.pieceStyle } ?: PieceStyle.defaultStyle
    }

    val isTablet = isTabletWindow()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        // Tabla se smanjuje samo koliko mora da dugme u podnozju stane bez
        // skrolovanja. Telefon u pejzazu zadrzava rezervu po visini.
        val blockHeights = remember { mutableStateMapOf<String, Int>() }
        val measuredBlocks = with(LocalDensity.current) { blockHeights.values.sum().toDp() }
        fun Modifier.measured(block: String) = onSizeChanged { blockHeights[block] = it.height }
        val layout = BoardSizing.portrait(
            maxWidth.value, maxHeight.value, isTablet,
            regular = BoardSizing.StepGameChrome.REGULAR,
            tight = BoardSizing.StepGameChrome.TIGHT,
            measuredBlocks = measuredBlocks.value,
            enlargedText = LocalDensity.current.fontScale > 1f
        )
        val gap = layout.chrome.gap.dp
        val side = if (isLandscape) stepBoardSide(maxWidth, maxHeight, isTablet, isLandscape) else layout.side.dp
        val fullBleed = side >= maxWidth - 0.5.dp
        val columnWidth = if (isTablet || isLandscape) side else maxWidth
        val margin = if (isTablet || isLandscape) 0.dp else 20.dp
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.padding(horizontal = DS.Space.l)) { StepHeader(title = if (mustWin) loc("Dobij završnicu") else loc("Partija"), onClose = onClose) {
                IconButton(
                    onClick = { viewModel.undo() },
                    enabled = viewModel.canUndo,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = DS.ink,
                        // `ink` ukljuceno / `inkMuted` iskljuceno na `ground`
                        // (15,72 / 16,15 naspram 5,28 / 5,94).
                        disabledContentColor = DS.inkMuted
                    )
                ) {
                    // Ikona stoji SAMA, pa dobija opis.
                    DSIcon("vrati", size = 22.dp, contentDescription = loc("Vrati potez"))
                }
                if (viewModel.canResign) {
                    IconButton(onClick = { showResignConfirm = true }) {
                        DSIcon("predaj", size = 22.dp, tint = DS.danger, contentDescription = loc("Predaj partiju"))
                    }
                }
            } }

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
            val footer: @Composable () -> Unit = {
                StepGameFooter(
                    viewModel = viewModel,
                    isGameOver = viewModel.isGameOver,
                    mustWin = mustWin,
                    onRetry = { viewModel.startStepGame(gameDifficulty, startFEN, opponent) },
                    onClose = onClose,
                    onAnalyze = { showAnalysis = true }
                )
            }
            if (isTablet && isLandscape) {
                // spec § 13: tabla + panel 400 centrirani kao par, vrhovi poravnati
                // (isti raspored kao Igra i Zadaci na tabletu).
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
                        verticalArrangement = Arrangement.spacedBy(DS.Space.m)
                    ) {
                        StepOpponentCard(viewModel, activeStyle)
                        StepPlayerCard(viewModel, activeStyle)
                        footer()
                    }
                }
            } else {
                // Iste komponente kao Igra: protivnik, tabla, ti, pa podnozje.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = gap),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.width(columnWidth),
                        verticalArrangement = Arrangement.spacedBy(gap),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(modifier = Modifier.padding(horizontal = margin).measured("opponent")) {
                            StepOpponentCard(viewModel, activeStyle)
                        }
                        board()
                        Box(modifier = Modifier.padding(horizontal = margin).measured("player")) {
                            StepPlayerCard(viewModel, activeStyle)
                        }
                        Box(modifier = Modifier.padding(horizontal = margin).measured("footer")) { footer() }
                    }
                }
            }
        }
    }

    if (viewModel.showPromotion) {
        PromotionOverlay(viewModel)
    }

    // Korak se upisuje kao zavrsen PRE ovoga (vidi LaunchedEffect-e iznad,
    // oba gejtovana na `isGameOver && pendingStepId == stepId`), pa analiza
    // NIKAD ne stoji na putu zavrsetka koraka -- ako motor nije dostupan,
    // korak je vec zavrsen, samo dugme ostaje bez efekta.
    if (showAnalysis) {
        // spec § 4: preko celog prozora, iznad donje trake (`FullScreen.kt`).
        FullScreenDestination(onDismiss = { showAnalysis = false }) {
            AnalysisView(input = remember { viewModel.analysisInput }, onClose = { showAnalysis = false })
        }
    }

    if (showResignConfirm) {
        // spec § 5: „Predati partiju?" · „Nastavi" (accent) · „Predaj" (danger) — isto
        // kao ekran Igra (Task 4), bez recenice na „Vi".
        AlertDialog(
            onDismissRequest = { showResignConfirm = false },
            title = { Text(text = loc("Predati partiju?"), color = DS.ink, style = Type.section) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resign()
                    showResignConfirm = false
                }) {
                    Text(text = loc("Predaj"), color = DS.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResignConfirm = false }) {
                    Text(text = loc("Nastavi"), color = DS.accent)
                }
            },
            containerColor = DS.surface,
            shape = DialogShape
        )
    }
}

private fun stepActive(viewModel: GameViewModel, color: PieceColor): Boolean =
    viewModel.gameState.currentTurn == color && !viewModel.isGameOver

private fun stepCaptured(viewModel: GameViewModel, color: PieceColor) =
    if (color == PieceColor.WHITE) viewModel.gameState.capturedByWhite else viewModel.gameState.capturedByBlack

/** Red protivnika „Chessko · Početnik" — bez strelice: nivo zadaje korak. */
@Composable
private fun StepOpponentCard(viewModel: GameViewModel, pieceStyle: PieceStyle) {
    val color = if (viewModel.playerColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
    val active = stepActive(viewModel, color)
    DSPlayerRow(
        color = color,
        name = viewModel.opponent?.displayName ?: HumanOpponent.COMPUTER_NAME,
        isComputer = true,
        person = viewModel.opponent,
        pieceStyle = pieceStyle,
        subtitle = viewModel.opponent?.ratingText ?: viewModel.difficulty.label,
        status = if (active && viewModel.isThinking) PlayerCardStatus.Thinking else null,
        isActive = active,
        materialAdvantage = getMaterialAdvantage(viewModel.gameState, color),
        capturedPieces = stepCaptured(viewModel, color)
    )
}

/** Red igraca: „Na potezu" (+ „· Šah"), kraj partije kao `Type.body`. */
@Composable
private fun StepPlayerCard(viewModel: GameViewModel, pieceStyle: PieceStyle) {
    val color = viewModel.playerColor
    val active = stepActive(viewModel, color)
    val status: PlayerCardStatus? = when {
        viewModel.isGameOver -> PlayerCardStatus.Result(getStatusMessage(viewModel))
        !active -> null
        else -> PlayerCardStatus.ToMove(
            inCheck = (viewModel.gameState.status as? GameStatus.Check)?.color == color
        )
    }
    DSPlayerRow(
        color = color,
        name = loc("Ti"),
        pieceStyle = pieceStyle,
        status = status,
        isActive = active,
        materialAdvantage = getMaterialAdvantage(viewModel.gameState, color),
        capturedPieces = stepCaptured(viewModel, color)
    )
}

/** Podnozje iste visine pre i posle kraja, da tabla ne skoci. */
@Composable
private fun StepGameFooter(
    viewModel: GameViewModel,
    isGameOver: Boolean,
    mustWin: Boolean,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onAnalyze: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = BoardSizing.StepGameChrome.FOOTER_HEIGHT.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.s)
    ) {
        if (isGameOver) {
            val failed = mustWin && !viewModel.playerWon
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!failed) DSIcon("kvacica", size = 18.dp, tint = DS.success)
                Text(
                    text = if (failed) loc("Ovog puta bez pobede. Pozicija je dobijena, pokušaj ponovo.") else loc("Korak je završen"),
                    color = DS.ink, style = Type.footnote, fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Korak je vec upisan kao zavrsen (vidi komentar na mestu poziva) --
                // analiza je dodatna informacija, ne uslov za nastavak Puta. Kratak natpis
                // i sirina po tekstu, da oba dugmeta stanu u po jedan red.
                if (canAnalyzeGame(viewModel)) {
                    PuzzleButton(icon = "analiza", label = loc("Analiza"), onClick = onAnalyze)
                }
                Button(
                    shape = ButtonShape,
                    onClick = if (failed) onRetry else onClose,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    colors = dsPrimaryButtonColors(),
                    contentPadding = PaddingValues(horizontal = DS.Space.m)
                ) {
                    Text(text = if (failed) loc("Pokušaj ponovo") else loc("Nazad na Put"), style = Type.body, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            // Uslov zavrsetka se kaze unapred: korisnik koji ocekuje da mora da
            // POBEDI odustao bi od izgubljene partije umesto da je odigra.
            Text(
                text = if (mustWin) loc("Pozicija je dobijena. Pobedi da završiš korak.") else loc("Korak se završava kad partija dođe do kraja."),
                color = if (mustWin) DS.ink else DS.inkMuted,
                style = if (mustWin) Type.footnote else Type.caption,
                fontWeight = if (mustWin) FontWeight.SemiBold else null,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
