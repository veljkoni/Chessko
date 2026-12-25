package com.veljkoni.chessko.ui

import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locF

import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.veljkoni.chessko.ui.theme.ButtonShape
import com.veljkoni.chessko.ui.theme.dsSecondaryButtonColors
import coil.compose.AsyncImage
import com.veljkoni.chessko.models.*
import com.veljkoni.chessko.logic.SoundManager
import com.veljkoni.chessko.logic.HapticManager
import com.veljkoni.chessko.logic.ChessAI
import com.veljkoni.chessko.logic.MoveGenerator
import com.veljkoni.chessko.viewmodels.LearnScenario
import com.veljkoni.chessko.viewmodels.LearnViewModel
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// MARK: - Sta je ovaj fajl posle Faze 6c (Task 8)
//
// Do Task-a 5 ove faze ovaj fajl je bio i EKRAN (spisak lekcija, `LearnView`
// composable + `LessonCard`/`LessonInfo`) i skladiste deljenih komponenti za
// renderovanje sadrzaja lekcije. Otkad je treci tab postao Put (`PathView`),
// `LearnView(` se odnigde ne poziva — isto stanje u kom je iOS `LearnView.swift`
// u Fazi 4a OBRISAN u celosti.
//
// Android ovaj fajl NIJE obrisao: `LBox`/`LPara`/`LBullet`/`LSectionHeader`/
// `LNumberedRule`/`PieceExplorer`/`OpeningExerciseCard`/`MateExerciseCard`/
// `MatePuzzleCard`/`OpeningLine`/`OpeningPhase`/`OpeningExerciseState`/
// `MateExerciseState` su i dalje jedini nosioci renderovanja sadrzaja lekcije
// i `LessonRenderer.kt` ih zove direktno (isti paket, bez importa) — to je
// vecina sadrzaja ovog fajla. Preseljavanje bi značilo premestiti skoro citav
// fajl u `LessonRenderer.kt`/`LessonDetailView.kt` radi brisanja par stotina
// mrtvih linija; odluka je da OSTANE pod ovim imenom, uz brisanje SAMO onoga
// sto je stvarno mrtvo: `LearnView()` composable, `LessonCard()` i
// `LessonInfo` (spisak lekcija i njegova kartica — zamenio ih je Put), plus
// neiskoriscen `learnViewModel` u `MainActivity.kt`. `accentFor(id)` je bio u
// `LessonDetailView.kt` od Faze 6c, Task 5 — Faza 6d-2, Task 2 ga je OBRISAO u
// celosti (jedino pozivno mesto sada cita `DS.accent` direktno, vidi komentar
// iznad `LessonDetailView` u tom fajlu).

enum class OpeningPhase {
    PLAYING, WRONG_MOVE, SOLVED
}

data class OpeningLine(
    val name: String,
    val uciMoves: List<String>,
    val hint: String,
    val icon: LessonGlyph,
    val solvedMessage: String = loc("Bravo! Otvaranje savladano! ✓"),
    val wrongMessage: String = loc("Pogrešan potez — pokušaj ponovo."),
    val playingPrompt: String? = null,
    val startFEN: String? = null
)

class OpeningExerciseState(val line: OpeningLine) {
    var gameState by mutableStateOf(line.startFEN?.let { GameState.fromFEN(it) } ?: GameState.initial())
    var selectedPosition by mutableStateOf<Position?>(null)
    var legalMovesForSelected by mutableStateOf<List<ChessMove>>(emptyList())
    var lastMove by mutableStateOf<ChessMove?>(null)
    var phase by mutableStateOf(OpeningPhase.PLAYING)
    var movePointer by mutableStateOf(0)

    val isPlayerTurn: Boolean
        get() = phase != OpeningPhase.SOLVED && gameState.currentTurn == PieceColor.WHITE

    val statusMessage: String
        get() = when (phase) {
            OpeningPhase.SOLVED -> line.solvedMessage
            OpeningPhase.WRONG_MOVE -> line.wrongMessage
            OpeningPhase.PLAYING -> {
                val moveNum = (movePointer / 2) + 1
                // Kljuc POSTOJI u `Loc.kt` na svih 8 jezika i postojao je i pre
                // ove faze — samo ga niko nije zvao, pa je vezba otvaranja na
                // svakom jeziku pisala srpski. Vidi se na svakoj vezbi bez
                // `playingPrompt` (sve tri u lekciji `openings`).
                locF("Potez %d — pronađi pravi potez za bele!", moveNum)
            }
        }

    fun tap(position: Position, soundManager: SoundManager, hapticManager: HapticManager, scope: kotlinx.coroutines.CoroutineScope) {
        if (!isPlayerTurn) return

        val selected = selectedPosition
        if (selected != null) {
            val move = legalMovesForSelected.firstOrNull { it.to == position }
            if (move != null) {
                attempt(move, soundManager, hapticManager, scope)
                return
            }
        }

        val piece = gameState.board[position.row][position.col]
        if (piece != null && piece.color == PieceColor.WHITE) {
            hapticManager.selection()
            selectedPosition = position
            legalMovesForSelected = MoveGenerator.legalMoves(PieceColor.WHITE, gameState)
                .filter { it.from == position }
            if (phase == OpeningPhase.WRONG_MOVE) phase = OpeningPhase.PLAYING
        } else {
            selectedPosition = null
            legalMovesForSelected = emptyList()
        }
    }

    private fun attempt(move: ChessMove, soundManager: SoundManager, hapticManager: HapticManager, scope: kotlinx.coroutines.CoroutineScope) {
        if (movePointer >= line.uciMoves.size) return
        val expected = ChessMove.fromUCI(line.uciMoves[movePointer], gameState) ?: return

        if (move.from != expected.from || move.to != expected.to) {
            hapticManager.warning()
            phase = OpeningPhase.WRONG_MOVE
            selectedPosition = null
            legalMovesForSelected = emptyList()
            return
        }

        hapticManager.mediumImpact()
        applyMove(move, soundManager)
        movePointer++

        if (movePointer >= line.uciMoves.size) {
            phase = OpeningPhase.SOLVED
            hapticManager.success()
            return
        }

        phase = OpeningPhase.PLAYING
        scope.launch {
            delay(500)
            playBlack(soundManager, hapticManager)
        }
    }

    private fun playBlack(soundManager: SoundManager, hapticManager: HapticManager) {
        if (movePointer >= line.uciMoves.size) return
        val move = ChessMove.fromUCI(line.uciMoves[movePointer], gameState) ?: return

        applyMove(move, soundManager)
        movePointer++

        if (movePointer >= line.uciMoves.size) {
            phase = OpeningPhase.SOLVED
            hapticManager.success()
        }
    }

    private fun applyMove(move: ChessMove, soundManager: SoundManager) {
        val captured = gameState.board[move.to.row][move.to.col] != null || move.flag is MoveFlag.EnPassant
        if (captured) {
            soundManager.playCapture()
        } else {
            soundManager.playMove()
        }
        gameState = gameState.applying(move)
        lastMove = move
        selectedPosition = null
        legalMovesForSelected = emptyList()
    }

    fun reset() {
        gameState = line.startFEN?.let { GameState.fromFEN(it) } ?: GameState.initial()
        selectedPosition = null
        legalMovesForSelected = emptyList()
        lastMove = null
        phase = OpeningPhase.PLAYING
        movePointer = 0
    }
}

class MateExerciseState(
    val fen: String,
    val title: String,
    val hint: String
) {
    var gameState by mutableStateOf(GameState.fromFEN(fen) ?: GameState.initial())
    var selectedPosition by mutableStateOf<Position?>(null)
    var legalMovesForSelected by mutableStateOf<List<ChessMove>>(emptyList())
    var lastMove by mutableStateOf<ChessMove?>(null)
    var isThinking by mutableStateOf(false)

    val isPlayerTurn: Boolean
        get() = gameState.currentTurn == PieceColor.WHITE && !isThinking && !isOver

    val isOver: Boolean
        get() = when (gameState.status) {
            is GameStatus.Checkmate, is GameStatus.Draw -> true
            else -> false
        }

    val isSolved: Boolean
        get() {
            val status = gameState.status
            return status is GameStatus.Checkmate && status.color == PieceColor.BLACK
        }

    val statusMessage: String
        get() = when (val status = gameState.status) {
            is GameStatus.Checkmate -> {
                if (status.color == PieceColor.BLACK) loc("Bravo! Mat! 🎉") else loc("Poraz — pokušaj ponovo.")
            }
            is GameStatus.Draw -> loc("Remi — pazi na pat! Pokušaj ponovo.")
            is GameStatus.Check -> {
                if (status.color == PieceColor.BLACK) loc("Šah! Nastavi...") else loc("Šah — moraš da se braniš!")
            }
            is GameStatus.Playing -> {
                if (isThinking) loc("Crni razmišlja...") else loc("Na potezu si!")
            }
            is GameStatus.Resigned -> loc("Predaja")
        }

    fun tap(position: Position, soundManager: SoundManager, hapticManager: HapticManager, scope: kotlinx.coroutines.CoroutineScope) {
        if (!isPlayerTurn) return

        val selected = selectedPosition
        if (selected != null) {
            val move = legalMovesForSelected.firstOrNull { it.to == position }
            if (move != null) {
                execute(move, soundManager, hapticManager, scope)
                return
            }
        }

        val piece = gameState.board[position.row][position.col]
        if (piece != null && piece.color == PieceColor.WHITE) {
            hapticManager.selection()
            selectedPosition = position
            legalMovesForSelected = MoveGenerator.legalMoves(PieceColor.WHITE, gameState)
                .filter { it.from == position }
        } else {
            selectedPosition = null
            legalMovesForSelected = emptyList()
        }
    }

    private fun execute(move: ChessMove, soundManager: SoundManager, hapticManager: HapticManager, scope: kotlinx.coroutines.CoroutineScope) {
        val captured = gameState.board[move.to.row][move.to.col] != null || move.flag is MoveFlag.EnPassant
        if (captured) {
            soundManager.playCapture()
            hapticManager.mediumImpact()
        } else {
            soundManager.playMove()
            hapticManager.lightImpact()
        }

        gameState = gameState.applying(move)
        lastMove = move
        selectedPosition = null
        legalMovesForSelected = emptyList()

        when (gameState.status) {
            is GameStatus.Checkmate -> hapticManager.success()
            is GameStatus.Draw -> hapticManager.warning()
            else -> triggerAI(soundManager, hapticManager, scope)
        }
    }

    private fun triggerAI(soundManager: SoundManager, hapticManager: HapticManager, scope: kotlinx.coroutines.CoroutineScope) {
        if (gameState.currentTurn != PieceColor.BLACK) return
        isThinking = true
        val snap = gameState

        scope.launch(Dispatchers.Default) {
            delay(450)
            val move = ChessAI(ChessAI.Difficulty.EASY).bestMove(PieceColor.BLACK, snap)

            withContext(Dispatchers.Main) {
                if (move != null) {
                    val captured = gameState.board[move.to.row][move.to.col] != null || move.flag is MoveFlag.EnPassant
                    if (captured) {
                        soundManager.playCapture()
                        hapticManager.mediumImpact()
                    } else {
                        soundManager.playMove()
                        hapticManager.lightImpact()
                    }
                    gameState = gameState.applying(move)
                    lastMove = move
                }
                isThinking = false
            }
        }
    }

    fun reset() {
        gameState = GameState.fromFEN(fen) ?: GameState.initial()
        selectedPosition = null
        legalMovesForSelected = emptyList()
        lastMove = null
        isThinking = false
    }
}

/**
 * Pravilo i upozorenje: kutija u boji (10 % preko `surface`). Info i citat
 * (`isBoxed = false`): bez kutije, tanka linija levo.
 *
 * Tekst sa „ · " razdvojenim uslovima (kutija „Uslovi za rokadu", svih 8 jezika)
 * crta se kao lista sa tackama. Sadrzaj (JSON) se ne menja.
 */
@Composable
fun LBox(icon: LessonGlyph, title: String, text: String, color: Color, isBoxed: Boolean = true) {
    val items = text.split(" · ")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isBoxed) Modifier
                    .clip(RoundedCornerShape(DS.Radius.m))
                    .background(DS.surface)
                    .background(color.copy(alpha = 0.1f))
                    .padding(14.dp)
                else Modifier
                    .drawBehind { drawRect(color, size = Size(2.dp.toPx(), size.height)) }
                    .padding(start = 14.dp)
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
        ) {
            LessonGlyphView(icon, fontSize = Type.reading.fontSize, tint = color)
            Text(text = title, color = DS.ink, style = Type.reading, fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(DS.Space.s))
        if (items.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
                for (item in items) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                        Text(text = "•", color = DS.ink, style = LessonBodyStyle)
                        Text(text = mdBold(item.trim()), color = DS.ink, style = LessonBodyStyle, modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            Text(text = mdBold(text), color = DS.ink, style = LessonBodyStyle)
        }
    }
}

@Composable
fun LPara(text: String) {
    Text(
        // Podebljanje iz JSON-a (`**ovako**`) — vidi `mdBold` u LessonRenderer.kt.
        text = mdBold(text),
        // Telo lekcije: `Type.reading`, visina reda 1,5, `ink`.
        color = DS.ink,
        style = LessonBodyStyle,
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * Stavka nabrajanja: naslov je pod-blok, telo je telo lekcije.
 * Ikona: neutralna `inkMuted`, a pravilo/upozorenje nose svoju boju.
 */
@Composable
fun LBullet(icon: LessonGlyph, title: String, text: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.Top
    ) {
        LessonGlyphView(icon, fontSize = Type.body.fontSize, tint = color, modifier = Modifier.padding(top = 3.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = DS.ink, style = Type.reading, fontWeight = FontWeight.SemiBold)
            Text(text = mdBold(text), color = DS.ink, style = LessonBodyStyle)
        }
    }
}

/**
 * Naslov sekcije: serif 25 `ink`, bez ikone. Simbol koji mapa ne poznaje se i dalje
 * crta, da greska u sadrzaju ostane vidljiva.
 */
@Composable
fun LSectionHeader(icon: LessonGlyph, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
    ) {
        if (icon is LessonGlyph.Unknown) LessonGlyphView(icon, fontSize = Type.body.fontSize, tint = DS.danger)
        Text(text = title, color = DS.ink, style = Type.serif(25.sp), modifier = Modifier.semantics { heading() })
    }
}

/** Numerisano pravilo: broj u krugu `fill` u `ink` (statican broj nije `accent`). */
@Composable
fun LNumberedRule(number: Int, title: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 28.dp, minHeight = 28.dp)
                .clip(CircleShape)
                .background(DS.fill)
                .padding(DS.Space.xs),
            contentAlignment = Alignment.Center
        ) {
            Text(text = number.toString(), color = DS.ink, style = Type.body, fontWeight = FontWeight.Bold)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = DS.ink, style = Type.reading, fontWeight = FontWeight.SemiBold)
            Text(text = mdBold(text), color = DS.ink, style = LessonBodyStyle)
        }
    }
}

// Istrazivac figura: birac figura + sandbox tabla + info kartica + scenario
// dugmad (rokada/en passant/promocija).
//
// Cipovi figura su kapsule: izabrani `accent` + `onAccent`, ostali `surface` + `ink`.
// Lekcijska tabla i figure prate korisnikova podesavanja, kao na iOS-u (`BoardView` tamo
// sam cita `boardTheme`/`pieceStyle`). Prevlacenjem se ne menjaju (`allowsStyleSwipe = false`).

@Composable
internal fun lessonBoardTheme(): BoardTheme {
    val settings = SettingsManager.getInstance(LocalContext.current)
    return BoardTheme.values().find { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC
}

@Composable
internal fun lessonPieceStyle(): PieceStyle {
    val settings = SettingsManager.getInstance(LocalContext.current)
    return PieceStyle.values().find { it.rawValue == settings.pieceStyle } ?: PieceStyle.defaultStyle
}

/**
 * Natpis na cipu: jedan red koji se smanjuje do 0,7 (iOS `minimumScaleFactor(0.7)`),
 * da se dugacko ime ne prelomi usred reci. Jedan red drzi i cipove jednako visokim.
 */
@Composable
private fun ChipLabel(text: String, color: Color) {
    BasicText(
        text = text,
        style = Type.caption.copy(color = color, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(
            minFontSize = Type.caption.fontSize * 0.7f,
            maxFontSize = Type.caption.fontSize,
            stepSize = 0.25.sp
        )
    )
}

@Composable
fun PieceExplorer(viewModel: LearnViewModel) {
    val piecesList = listOf(PieceType.PAWN, PieceType.KNIGHT, PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN, PieceType.KING)
    val large = isLargeText()
    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.m)) {
        Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            for (rowPieces in piecesList.chunked(if (large) 2 else 3)) {
                Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                    for (piece in rowPieces) {
                        val isSelected = viewModel.selectedPieceType == piece
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(ButtonShape)
                                .background(if (isSelected) DS.accent else DS.surface)
                                .selectable(selected = isSelected, role = Role.Button) { viewModel.select(piece) }
                                .padding(vertical = DS.Space.s, horizontal = DS.Space.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            val pieceAsset = getAssetName(ChessPiece(piece, PieceColor.WHITE), lessonPieceStyle())
                            AsyncImage(
                                model = "file:///android_asset/pieces/$pieceAsset.svg",
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            // `srbName` je bukvalno srpski string u modelu; kljucevi
                            // postoje u `Loc.kt` na svih 8 jezika.
                            ChipLabel(loc(piece.srbName), if (isSelected) DS.onAccent else DS.ink)
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BoardView(
                board = viewModel.board,
                isFlipped = false,
                selectedPosition = viewModel.selectedPosition,
                legalMoves = viewModel.legalMoves,
                lastMove = null,
                boardTheme = lessonBoardTheme(),
                pieceStyle = lessonPieceStyle(),
                // Lekcijska tabla ne menja globalno podešavanje — isti izuzetak i
                // istih pet mesta kao iOS (`allowsStyleSwipe: false`).
                allowsStyleSwipe = false,
                fullBleed = LocalLessonBoardBleed.current > 0.dp,
                onTap = { viewModel.tap(it) },
                modifier = Modifier.lessonBoardBleed()
                    .widthIn(max = LocalLessonBoardMaxSide.current).fillMaxWidth()
            )
        }

        // Opis izabrane figure, bez kartice.
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = viewModel.infoTitle,
                color = DS.ink,
                style = Type.reading,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(DS.Space.xs))
            Text(text = viewModel.infoText, color = DS.ink, style = LessonBodyStyle)
            Spacer(modifier = Modifier.height(DS.Space.s))
            Text(text = viewModel.movesCountLabel, color = DS.inkMuted, style = Type.footnote)
        }

        val scenarios = viewModel.availableScenarios
        if (scenarios.isNotEmpty()) {
            val chip: @Composable (LearnScenario, Modifier) -> Unit = { sc, m ->
                val active = viewModel.activeScenario == sc
                Button(
                    onClick = { viewModel.toggleScenario(sc) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (active) DS.accent else DS.surface,
                        contentColor = if (active) DS.onAccent else DS.ink
                    ),
                    shape = ButtonShape,
                    contentPadding = PaddingValues(horizontal = DS.Space.s, vertical = DS.Space.s),
                    modifier = m.heightIn(min = 48.dp)
                ) {
                    ChipLabel(sc.label, if (active) DS.onAccent else DS.ink)
                }
            }
            if (large) {
                Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                    scenarios.forEach { chip(it, Modifier.fillMaxWidth()) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                    scenarios.forEach { chip(it, Modifier.weight(1f)) }
                }
            }
        }
    }
}

// Telo lekcija je od Faze 6b u `assets/lessons/*.json`; crta ga
// `LessonRenderer.LessonBlocks`.

// ── Vezbe ────────────────────────────────────────────────────────────────────
//
// Vezba je naslov, uputstvo, tabla i status, bez kartice. Okvir se crta samo za
// ishod (`success` / `danger`), a tamo gde tabla ide do ivica ekrana ni tada: ishod
// nose ikona i tekst statusa i kvacica uz naslov.

/** Okvir ishoda, izvan kolone da sadrzaj ne bude uvucen. `null` = vezba je u toku. */
@Composable
private fun Modifier.exerciseOutcome(border: Color?): Modifier {
    if (border == null || LocalLessonBoardBleed.current > 0.dp) return this.fillMaxWidth()
    val radius = DS.Radius.m
    return this
        .fillMaxWidth()
        .drawBehind {
            val out = 12.dp.toPx()
            drawRoundRect(
                color = border,
                topLeft = Offset(-out, -out),
                size = Size(size.width + out * 2, size.height + out * 2),
                cornerRadius = CornerRadius(radius.toPx()),
                style = Stroke(1.dp.toPx())
            )
        }
}

@Composable
private fun ExerciseHeader(
    icon: LessonGlyph,
    title: String,
    hint: String,
    solved: Boolean,
    badge: String? = null
) {
    val name: @Composable (Modifier) -> Unit = { m ->
        Text(
            text = title,
            color = DS.ink,
            style = Type.reading,
            fontWeight = FontWeight.SemiBold,
            modifier = m.semantics { heading() }
        )
    }
    // Oznaka „Mat u N": meta cip `fill` + `ink`.
    val chip: @Composable () -> Unit = {
        if (badge != null) {
            Text(
                text = badge,
                color = DS.ink,
                style = Type.label,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(ButtonShape)
                    .background(DS.fill)
                    .padding(horizontal = DS.Space.s, vertical = 2.dp)
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
    ) {
        // Ikona vezbe se ne crta; nepoznat simbol ostaje vidljiva greska.
        if (icon is LessonGlyph.Unknown) LessonGlyphView(icon, fontSize = Type.body.fontSize, tint = DS.danger)
        Column(modifier = Modifier.weight(1f)) {
            if (isLargeText()) {
                name(Modifier)
                chip()
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
                ) {
                    name(Modifier.weight(1f, fill = false))
                    chip()
                }
            }
            Text(text = hint, color = DS.inkMuted, style = Type.footnote)
        }
        // Mesto kvacice je zauzeto od pocetka, da se naslov ne prelama i tabla ne
        // pomera pri resavanju. Kvacica stoji sama, pa nosi opis (samo kad se vidi).
        DSIcon(
            "kvacica",
            size = 22.dp,
            tint = if (solved) DS.success else Color.Transparent,
            contentDescription = if (solved) loc("Rešeno") else null
        )
    }
}

/** Lekcijska tabla u kartici: granica iz `LocalLessonBoardMaxSide` (spec § 13), centrirana. */
@Composable
private fun exerciseBoardModifier(): Modifier {
    val bleed = LocalLessonBoardBleed.current > 0.dp
    return Modifier
        .lessonBoardBleed()
        .widthIn(max = LocalLessonBoardMaxSide.current)
        .fillMaxWidth()
        .aspectRatio(1f)
        .then(if (bleed) Modifier else Modifier.clip(RoundedCornerShape(DS.Radius.s)))
}

/** `outcome` je ime ikone ishoda (`null` dok je vezba u toku) — ishod se prepoznaje i bez boje. */
@Composable
private fun ExerciseFooter(
    status: String,
    statusColor: Color,
    outcome: String?,
    onReset: () -> Unit,
    leading: @Composable () -> Unit = {}
) {
    val statusRow: @Composable (Modifier) -> Unit = { m ->
        Row(
            modifier = m.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
        ) {
            leading()
            if (outcome != null) DSIcon(outcome, size = 18.dp, tint = statusColor)
            Text(
                text = if (outcome == null) status else withoutTrailingMark(status),
                color = statusColor,
                style = Type.footnote,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
        }
    }
    val reset: @Composable () -> Unit = {
        Button(
            onClick = onReset,
            colors = dsSecondaryButtonColors(),
            contentPadding = PaddingValues(horizontal = DS.Space.l, vertical = DS.Space.s),
            shape = ButtonShape,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            DSIcon("ponovo", size = 18.dp)
            Spacer(Modifier.width(6.dp))
            Text(text = loc("Ponovo"), style = Type.footnote, fontWeight = FontWeight.SemiBold)
        }
    }
    if (isLargeText()) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            statusRow(Modifier.fillMaxWidth())
            reset()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
        ) {
            statusRow(Modifier.weight(1f))
            reset()
        }
    }
}

private val OpeningPhase.color: Color
    @Composable get() = when (this) {
        OpeningPhase.SOLVED -> DS.success
        OpeningPhase.WRONG_MOVE -> DS.danger
        OpeningPhase.PLAYING -> DS.ink
    }

private val OpeningPhase.icon: String?
    get() = when (this) {
        OpeningPhase.SOLVED -> "kvacica"
        OpeningPhase.WRONG_MOVE -> "zatvori"
        OpeningPhase.PLAYING -> null
    }

private val OpeningPhase.border: Color?
    @Composable get() = if (this == OpeningPhase.PLAYING) null else color

@Composable
fun OpeningExerciseCard(line: OpeningLine) {
    val context = LocalContext.current
    val soundManager = remember { SoundManager(context.applicationContext as android.app.Application) }
    val hapticManager = remember { HapticManager(context.applicationContext as android.app.Application) }
    val scope = rememberCoroutineScope()
    val state = remember { OpeningExerciseState(line) }

    Column(
        modifier = Modifier.exerciseOutcome(state.phase.border),
        verticalArrangement = Arrangement.spacedBy(DS.Space.m)
    ) {
        ExerciseHeader(line.icon, line.name, line.hint, solved = state.phase == OpeningPhase.SOLVED)
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BoardView(
                board = state.gameState.board,
                isFlipped = false,
                selectedPosition = state.selectedPosition,
                legalMoves = state.legalMovesForSelected,
                lastMove = state.lastMove,
                boardTheme = lessonBoardTheme(),
                pieceStyle = lessonPieceStyle(),
                // Lekcijska tabla ne menja globalno podešavanje — isti izuzetak i
                // istih pet mesta kao iOS (`allowsStyleSwipe: false`).
                allowsStyleSwipe = false,
                onTap = { state.tap(it, soundManager, hapticManager, scope) },
                fullBleed = LocalLessonBoardBleed.current > 0.dp,
                modifier = exerciseBoardModifier()
            )
        }
        ExerciseFooter(
            // `playingPrompt` je uputstvo koje JSON pise uz vezbu; bez njega
            // genericko „Potez N — pronadji pravi potez za bele!".
            status = if (state.phase == OpeningPhase.PLAYING && line.playingPrompt != null)
                line.playingPrompt
            else
                state.statusMessage,
            statusColor = state.phase.color,
            outcome = state.phase.icon,
            onReset = { state.reset() },
            leading = {
                // Pilule napretka: odigrano `success`, preostalo `fill`.
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat((line.uciMoves.size + 1) / 2) { n ->
                        Box(
                            modifier = Modifier
                                .size(width = 18.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (n * 2 < state.movePointer) DS.success else DS.fill)
                        )
                    }
                }
            }
        )
    }
}

@Composable
fun MateExerciseCard(
    fen: String,
    title: String,
    hint: String,
    icon: LessonGlyph
) {
    val context = LocalContext.current
    val soundManager = remember { SoundManager(context.applicationContext as android.app.Application) }
    val hapticManager = remember { HapticManager(context.applicationContext as android.app.Application) }
    val scope = rememberCoroutineScope()
    val state = remember { MateExerciseState(fen, title, hint) }

    val status = state.gameState.status
    val isDraw = status is GameStatus.Draw
    val isLost = state.isOver && !state.isSolved && !isDraw
    Column(
        modifier = Modifier.exerciseOutcome(if (state.isSolved) DS.success else if (isLost) DS.danger else null),
        verticalArrangement = Arrangement.spacedBy(DS.Space.m)
    ) {
        ExerciseHeader(icon, title, hint, solved = state.isSolved)
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BoardView(
                board = state.gameState.board,
                isFlipped = false,
                selectedPosition = state.selectedPosition,
                legalMoves = state.legalMovesForSelected,
                lastMove = state.lastMove,
                boardTheme = lessonBoardTheme(),
                pieceStyle = lessonPieceStyle(),
                // Lekcijska tabla ne menja globalno podešavanje — isti izuzetak i
                // istih pet mesta kao iOS (`allowsStyleSwipe: false`).
                allowsStyleSwipe = false,
                onTap = { state.tap(it, soundManager, hapticManager, scope) },
                fullBleed = LocalLessonBoardBleed.current > 0.dp,
                modifier = exerciseBoardModifier()
            )
        }
        ExerciseFooter(
            status = state.statusMessage,
            statusColor = when {
                state.isSolved -> DS.success
                isDraw -> DS.warning
                isLost -> DS.danger
                status is GameStatus.Check -> DS.warning
                // „Na potezu si!" je `ink` (spec § 9).
                else -> DS.ink
            },
            outcome = when {
                state.isSolved -> "kvacica"
                isDraw -> "info"
                isLost -> "zatvori"
                else -> null
            },
            onReset = { state.reset() },
            leading = {
                if (state.isThinking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = DS.inkMuted,
                        strokeWidth = 2.dp
                    )
                }
            }
        )
    }
}

@Composable
fun MatePuzzleCard(
    fen: String,
    moves: List<String>,
    title: String,
    hint: String,
    icon: LessonGlyph,
    mateIn: Int,
    // Poruke iz JSON-a. `null` = koristi podrazumevanu. Bez ovih parametara
    // izmena sadrzaja ne bi imala efekta za mat-zadatke (iOS ih prosledjuje).
    solvedMessage: String? = null,
    wrongMessage: String? = null,
    playingPrompt: String? = null
) {
    val line = remember(fen, moves, title, hint, icon, solvedMessage, wrongMessage, playingPrompt) {
        OpeningLine(
            name = title,
            uciMoves = moves,
            hint = hint,
            icon = icon,
            solvedMessage = solvedMessage ?: loc("Sjajno! Mat pronađen! 🏆"),
            wrongMessage = wrongMessage ?: loc("Nije to — traži pravi ključni potez!"),
            playingPrompt = playingPrompt
                ?: if (mateIn == 1) loc("Pronađi mat u 1 potezu!") else loc("Pronađi ključni potez!"),
            startFEN = fen
        )
    }

    val context = LocalContext.current
    val soundManager = remember { SoundManager(context.applicationContext as android.app.Application) }
    val hapticManager = remember { HapticManager(context.applicationContext as android.app.Application) }
    val scope = rememberCoroutineScope()
    val state = remember(line) { OpeningExerciseState(line) }

    Column(
        modifier = Modifier.exerciseOutcome(state.phase.border),
        verticalArrangement = Arrangement.spacedBy(DS.Space.m)
    ) {
        ExerciseHeader(
            icon, title, hint,
            solved = state.phase == OpeningPhase.SOLVED,
            badge = locF("Mat u %d", mateIn)
        )
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BoardView(
                board = state.gameState.board,
                isFlipped = false,
                selectedPosition = state.selectedPosition,
                legalMoves = state.legalMovesForSelected,
                lastMove = state.lastMove,
                boardTheme = lessonBoardTheme(),
                pieceStyle = lessonPieceStyle(),
                // Lekcijska tabla ne menja globalno podešavanje — isti izuzetak i
                // istih pet mesta kao iOS (`allowsStyleSwipe: false`).
                allowsStyleSwipe = false,
                onTap = { state.tap(it, soundManager, hapticManager, scope) },
                fullBleed = LocalLessonBoardBleed.current > 0.dp,
                modifier = exerciseBoardModifier()
            )
        }
        ExerciseFooter(
            status = if (state.phase == OpeningPhase.PLAYING && line.playingPrompt != null) line.playingPrompt else state.statusMessage,
            statusColor = state.phase.color,
            outcome = state.phase.icon,
            onReset = { state.reset() }
        )
    }
}
