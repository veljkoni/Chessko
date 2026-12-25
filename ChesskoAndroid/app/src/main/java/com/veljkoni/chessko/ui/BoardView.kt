package com.veljkoni.chessko.ui

import com.veljkoni.chessko.ui.theme.LocalChesskoColors
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.veljkoni.chessko.logic.BoardCoordinates
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.HapticManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import com.veljkoni.chessko.models.*

/**
 * Jedno mesto koje primenjuje prečicu prevlačenjem — zove se iz OBE putanje
 * (obično prevlačenje i naoružan dug pritisak). Bez izdvajanja bi dve kopije
 * istih pragova ćutke otišle u različitim pravcima.
 */
private fun applyBoardSwipe(
    settings: SettingsManager,
    hapticManager: HapticManager,
    swipeX: Float,
    swipeY: Float
) {
    if (kotlin.math.abs(swipeX) > kotlin.math.abs(swipeY)) {
        if (settings.swipeToChangeBoardTheme && kotlin.math.abs(swipeX) > 100f) {
            val themes = BoardTheme.values()
            // Nepoznata (obrisana) vrednost = klasična, indeks 0 — kao iOS `?? .classic`.
            val currentIdx = themes.indexOfFirst { it.rawValue == settings.boardTheme }.coerceAtLeast(0)
            val nextIdx = if (swipeX < 0) {
                (currentIdx + 1) % themes.size
            } else {
                (currentIdx - 1 + themes.size) % themes.size
            }
            settings.updateBoardTheme(themes[nextIdx].rawValue)
            hapticManager.mediumImpact()
        }
    } else {
        if (settings.swipeToChangePieceStyle && kotlin.math.abs(swipeY) > 100f) {
            val styles = PieceStyle.values()
            val currentIdx = styles.indexOfFirst { it.rawValue == settings.pieceStyle }.coerceAtLeast(0)
            val nextIdx = if (swipeY < 0) {
                (currentIdx + 1) % styles.size
            } else {
                (currentIdx - 1 + styles.size) % styles.size
            }
            settings.updatePieceStyle(styles[nextIdx].rawValue)
            hapticManager.mediumImpact()
        }
    }
}

/**
 * Velicina koordinatne oznake na tabli (a-h, 1-8) — **namerno van tipografske
 * skale**, isto kao iOS: `Chessko/Views/SquareView.swift:212` i `:224` crtaju
 * `.font(.system(size: 9, weight: .semibold))`, dakle isti broj i ista tezina.
 *
 * Razlog je isti kao za boje table: koordinata nije tekst interfejsa nego deo
 * table, jedinog elementa koji namerno ostaje netokenizovan. `Type.label` (11)
 * bi oznaku prelio preko polja na malim ekranima, a i razisao bi je sa iOS-om.
 * Vrednost stoji ovde, na jednom mestu, umesto dvaput doslovno u kodu.
 */
private val BoardCoordinateSize = 9.sp

/**
 * Razmak oko figure na polju, kao udeo strane polja, sa svake strane — figura zauzima
 * 90 % polja. Ista vrednost kao iOS (`SquareView.swift`, `.padding(geo.size.width * 0.05)`),
 * pa figure imaju istu veličinu u odnosu na polje na obe platforme i na svakom uređaju.
 */
internal const val PIECE_INSET_FRACTION = 0.05f

@Composable
fun BoardView(
    board: List<List<ChessPiece?>>,
    isFlipped: Boolean,
    selectedPosition: Position?,
    legalMoves: List<ChessMove>,
    lastMove: ChessMove?,
    boardTheme: BoardTheme,
    pieceStyle: PieceStyle,
    gameStatus: GameStatus = GameStatus.Playing,
    showCoordinates: Boolean = true,
    showLastMoveHighlight: Boolean = true,
    showLegalMoves: Boolean = true,
    /**
     * Precica prevlacenjem (tema table / stil figura) pripada IGRACKOJ tabli.
     * Table ugradjene u lekciju je ne dobijaju — isto ime i isto znacenje kao
     * iOS-ov `BoardView.allowsStyleSwipe` (`Chessko/Views/BoardView.swift:21`,
     * komentar: „Boards embedded in a scrolling lesson must not swallow vertical
     * drags — the page has to scroll"), i istih **pet** pozivnih mesta: staticka
     * tabla bloka, istrazivac figura i tri kartice vezbi.
     *
     * Na Androidu razlog nije gutanje skrola (od Faze 7 prazno polje ne trosi
     * nista) nego to sto lekcija ne sme da menja globalno podesavanje — iOS je
     * tu granicu povukao ranije, Android je nije imao.
     */
    allowsStyleSwipe: Boolean = true,
    /**
     * Tabla od ivice do ivice ekrana (telefon u portretu): obican kvadrat, bez
     * zaobljenih uglova i okvira — inace bi uz ivicu ekrana ostala pruga.
     */
    fullBleed: Boolean = false,
    /** Strelice iznad figura (analiza): odigran i bolji potez, sa bojom koju bira ekran. */
    arrows: List<BoardArrow> = emptyList(),
    /**
     * `false`: tabla samo prikazuje (analiza) — nijedan dodir se ne trosi, pa skrol radi i
     * kad prst krene sa figure, a citac ekrana polja ne najavljuje kao dugmad.
     */
    interactive: Boolean = true,
    onTap: (Position) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hapticManager = remember { HapticManager(context.applicationContext) }

    // Identify king in check position
    val checkKingPosition = remember(gameStatus, board) {
        val inCheckColor = when (gameStatus) {
            is GameStatus.Check -> gameStatus.color
            is GameStatus.Checkmate -> gameStatus.color
            else -> null
        }
        if (inCheckColor != null) {
            var found: Position? = null
            for (r in 0..7) {
                for (c in 0..7) {
                    val p = board[r][c]
                    if (p?.type == PieceType.KING && p.color == inCheckColor) {
                        found = Position(r, c)
                        break
                    }
                }
            }
            found
        } else null
    }

    var draggedPiece by remember { mutableStateOf<ChessPiece?>(null) }
    var dragStartPos by remember { mutableStateOf<Position?>(null) }
    var dragTouchOffset by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            // Od ivice do ivice linije a i h leze u zoni sistemskog gesta „nazad", pa
            // bi prevlacenje figure sa ivice vratilo ekran. Sistem po ivici postuje
            // najvise 200 dp visine, pa visa tabla nije pokrivena celom visinom.
            .then(if (fullBleed) Modifier.systemGestureExclusion() else Modifier)
            .clip(if (fullBleed) RectangleShape else RoundedCornerShape(6.dp))
            .background(Color(0xFF17234F))
            // spec § 5/§ 11 (P3): okvir table 1 dp u boji tamnog polja aktivne teme
            // (svetlo polje i `ground` su 1,09 : 1 — uglovi bi se gubili). `border`
            // crta posle sadrzaja, pa ide preko ivicnih polja kao na iOS-u.
            .then(
                if (fullBleed) Modifier else Modifier.border(
                    1.dp, boardTheme.darkColor(LocalChesskoColors.current.isDark), RoundedCornerShape(6.dp)
                )
            )
    ) {
        val squareSize = maxWidth / 8
        val squareSizePx = with(LocalDensity.current) { squareSize.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                // NE koristi `detectDragGestures`. Taj detektor troši pokazivač
                // ČIM se pređe touch slop, bez obzira na to da li gest uopšte
                // ima šta da radi — pa tabla proguta vertikalni skrol roditelja
                // i lekcija sa dve table prestane da se skroluje (zatečeno pre
                // Faze 6c; ta faza ga je samo učinila vidljivim).
                //
                // Ovde se pokazivač troši u TAČNO dva slučaja: kad gest počinje
                // na polju sa figurom (jedini koji stvarno vuče figuru), i kad
                // je prečica naoružana dugim pritiskom (v. Fazu 1 ispod). Inače
                // se nijedan `change` ne troši, pa gest propada roditeljskom
                // `scroll`-u; prečica prevlačenjem (tema table / stil figura) se
                // i dalje prati, ali se odustaje čim skrol preuzme pokret — vidi
                // `PointerEventPass.Final` u petlji ispod za to ZAŠTO se
                // odustajanje mora čitati na drugom prolazu.
                .pointerInput(board, isFlipped, squareSizePx, interactive) {
                    if (!interactive) return@pointerInput
                    awaitEachGesture {
                        // `requireUnconsumed = false`: `clickable` na samom polju
                        // troši `down` (tako Compose radi tap), a taj tap i dalje
                        // mora da radi — isto kao sa `detectDragGestures`.
                        val down = awaitFirstDown(requireUnconsumed = false)

                        val startDisplayCol = (down.position.x / squareSizePx).toInt().coerceIn(0, 7)
                        val startDisplayRow = (down.position.y / squareSizePx).toInt().coerceIn(0, 7)
                        val startRow = if (isFlipped) 7 - startDisplayRow else startDisplayRow
                        val startCol = if (isFlipped) 7 - startDisplayCol else startDisplayCol
                        val startPos = Position(startRow, startCol)
                        val pieceOnSquare = board[startRow][startCol]

                        if (pieceOnSquare == null) {
                            // --- Nema figure: ne troši ništa (dok se prečica ne naoruža). ---
                            if (!allowsStyleSwipe) return@awaitEachGesture

                            val settings = SettingsManager.getInstance(context)
                            if (!settings.swipeToChangeBoardTheme && !settings.swipeToChangePieceStyle) {
                                return@awaitEachGesture
                            }

                            var swipeX = 0f
                            var swipeY = 0f

                            // FAZA 1 — dug pritisak BEZ pokreta naoružava prečicu.
                            //
                            // Zašto uopšte postoji: obično prevlačenje po praznom
                            // polju ĆUTI svuda gde je tabla u `verticalScroll`-u
                            // (roditelj potroši pokret na svom touch slop-u ~20 px,
                            // a prečici treba 100 px). Izmereno na emulatoru, ne
                            // izvedeno: ekran Igra u portretu — uspravno prevlačenje
                            // ne menja `pieceStyle`, vodoravno menja `boardTheme`.
                            // Dok čekamo hold ne trošimo NIŠTA, pa skrol radi
                            // normalno; čim se prst pomeri preko touch slop-a
                            // odustaje se od naoružavanja i ide zatečena putanja.
                            //
                            // Gejtovano na `swipeToChangePieceStyle`, ne na „bilo
                            // koji od dva prekidača": naoružavanje postoji ISKLJUČIVO
                            // zbog uspravne ose — vodoravnu nijedan roditelj ne traži,
                            // pa joj hold ne donosi ništa. Sa uključenom samo temom
                            // gejt na „bilo koji" bi na uspravan pokret vibrirao,
                            // ukrao skrol i ne bi uradio ništa.
                            val slop = viewConfiguration.touchSlop
                            var armed = false
                            if (settings.swipeToChangePieceStyle) {
                                // `null` = isteklo (naoružano); `true` = prst podignut
                                // pre isteka (gest je GOTOV); `false` = krenuo pokret
                                // (nastavlja se zatečenom putanjom).
                                val liftedBeforeHold =
                                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val ch = ev.changes.firstOrNull { it.id == down.id }
                                                ?: return@withTimeoutOrNull true
                                            if (!ch.pressed) return@withTimeoutOrNull true
                                            // Potrošeno na `Initial` prolazu. Roditeljski
                                            // skrol se ovde NE vidi (na `Main` prolazu dete
                                            // ide pre roditelja) — zato zatečena petlja
                                            // ispod isti događaj čita još jednom na
                                            // `Final`. Faza 1 to ne mora: odustaje na prvi
                                            // pokret preko touch slop-a, a roditelj ne može
                                            // da potroši pre nego što i sam pređe isti slop.
                                            if (ch.isConsumed) return@withTimeoutOrNull false
                                            val d = ch.positionChange()
                                            swipeX += d.x
                                            swipeY += d.y
                                            if (kotlin.math.abs(swipeX) > slop ||
                                                kotlin.math.abs(swipeY) > slop
                                            ) {
                                                return@withTimeoutOrNull false
                                            }
                                        }
                                    }

                                // Prst podignut pre nego što se navršio dug pritisak:
                                // gest je gotov i MORA se izaći iz `awaitEachGesture`.
                                // Pad u zatečenu petlju ispod bi značio čekanje novog
                                // događaja za pokazivač koji više ne postoji, pa bi
                                // `block()` ostao u toku; `awaitEachGesture` posle
                                // `block()` čeka da SVI pokazivači budu gore
                                // (`awaitAllPointersUp`), pa bi SLEDEĆI gest ovaj čvor
                                // preskočio u celosti. Izmereno pre popravke: tap na
                                // prazno polje pa prevlačenje figure — potez se ne
                                // odigra (brojač ostane isti), a prevlačenje procuri
                                // roditeljskom skrolu i strana se pomeri.
                                if (liftedBeforeHold == true) return@awaitEachGesture
                                armed = liftedBeforeHold == null
                            }

                            if (armed) {
                                // Naoružano: od sada se troši SVAKI pokret, pa
                                // roditeljski skrol više ne može da preuzme gest —
                                // zato prečica radi i tamo gde obično prevlačenje ćuti.
                                hapticManager.lightImpact()
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    // REDOSLED JE BITAN, isto kao u grani prevlačenja
                                    // figure ispod: `positionChange()` vraća
                                    // `Offset.Zero` za već potrošen `change`.
                                    val d = ch.positionChange()
                                    ch.consume()
                                    swipeX += d.x
                                    swipeY += d.y
                                }
                                applyBoardSwipe(settings, hapticManager, swipeX, swipeY)
                                return@awaitEachGesture
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: return@awaitEachGesture
                                // Prst podignut — proveri PRE `isConsumed`, jer
                                // `clickable` troši baš taj `up` kad je gest bio tap.
                                if (!change.pressed) break
                                // Neko je potrošio još na `Initial` prolazu.
                                if (change.isConsumed) return@awaitEachGesture
                                val delta = change.positionChange()
                                swipeX += delta.x
                                swipeY += delta.y

                                // ISTI dogadjaj jos jednom, na `Final` prolazu.
                                // Na `Main` prolazu dete UVEK ide PRE roditelja, pa
                                // roditeljski `verticalScroll` jos nije ni stigao da
                                // potrosi — provera `isConsumed` gore ga zato nikad ne
                                // vidi. Bez ovog drugog citanja jedan isti pokret i
                                // skroluje ekran I menja stil figura: izmereno na
                                // emulatoru (lekcija „Tabla, figure i kretanje",
                                // prevlacenje po praznom polju: `pieceStyle` metal →
                                // flat, a lekcija se u istom potezu odskrolovala).
                                // `Final` prolaz ide OBRNUTIM redom (roditelj pa dete),
                                // pa je tu potrosnja skrola vidljiva.
                                val finalChange = awaitPointerEvent(PointerEventPass.Final)
                                    .changes.firstOrNull { it.id == down.id }
                                    ?: return@awaitEachGesture
                                if (finalChange.isConsumed) return@awaitEachGesture
                            }

                            applyBoardSwipe(settings, hapticManager, swipeX, swipeY)
                            return@awaitEachGesture
                        }

                        // --- Figura postoji: ponašanje kao i pre. ---
                        // Slop se čeka da običan TAP ne bi startovao prevlačenje
                        // (tap obrađuje `clickable` na polju; bez ovoga bi se
                        // `onTap` okinuo dvaput i figura bi se odmah odselektovala).
                        var overSlop = Offset.Zero
                        var drag: PointerInputChange?
                        do {
                            drag = awaitTouchSlopOrCancellation(down.id) { change, over ->
                                change.consume()
                                overSlop = over
                            }
                        } while (drag != null && !drag.isConsumed)
                        if (drag == null) return@awaitEachGesture

                        draggedPiece = pieceOnSquare
                        dragStartPos = startPos
                        dragTouchOffset = down.position + overSlop
                        // `try/finally`, ne poništavanje na kraju bloka: `draggedPiece`/
                        // `dragStartPos` žive VAN ovog `pointerInput`-a, a njegov ključ je
                        // `board`. Kad se tabla promeni usred prevlačenja (igra preko
                        // interneta: stigne protivnikov potez dok igrač drži figuru),
                        // Compose OTKAZUJE ovu korutinu i pokreće novu — a otkazivanje je
                        // preskakalo poništavanje na kraju, pa je lebdeća figura ostajala
                        // zauvek na poslednjem mestu prsta, a polazno polje bez figure
                        // (izdanje 2.4, snimci testera). `finally` se izvršava na SVAKOM
                        // izlazu, uključujući otkazivanje; upis u stanje u njemu nije
                        // `suspend`, pa radi i u otkazanoj korutini. Čuva ga
                        // `BoardDragSurvivesBoardChangeTest`.
                        try {
                            onTap(startPos)

                            val completed = drag(drag.id) { change ->
                                // REDOSLED JE BITAN: `positionChange()` vraca
                                // `Offset.Zero` za vec potrosen `change`, pa se
                                // pomeraj mora procitati PRE `consume()`. Obrnuto
                                // figura ostaje zalepljena za polazno polje i potez
                                // se nikad ne odigra (izmereno na emulatoru).
                                // `detectDragGestures` je interno radio isti
                                // redosled.
                                val delta = change.positionChange()
                                change.consume()
                                dragTouchOffset += delta
                            }

                            if (completed) {
                                val endDisplayCol = (dragTouchOffset.x / squareSizePx).toInt().coerceIn(0, 7)
                                val endDisplayRow = (dragTouchOffset.y / squareSizePx).toInt().coerceIn(0, 7)
                                val endRow = if (isFlipped) 7 - endDisplayRow else endDisplayRow
                                val endCol = if (isFlipped) 7 - endDisplayCol else endDisplayCol
                                val targetPos = Position(endRow, endCol)
                                if (targetPos != startPos) {
                                    onTap(targetPos)
                                }
                            }
                        } finally {
                            draggedPiece = null
                            dragStartPos = null
                        }
                    }
                }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            for (displayRow in 0..7) {
                // If board is flipped, we reverse the row index
                val boardRow = if (isFlipped) 7 - displayRow else displayRow
                Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    for (displayCol in 0..7) {
                        val boardCol = if (isFlipped) 7 - displayCol else displayCol
                        val pos = Position(boardRow, boardCol)
                        val piece = board[boardRow][boardCol]
                        val isSelected = selectedPosition == pos
                        val isLegal = legalMoves.any { it.to == pos }
                        val isLast = lastMove != null && (lastMove.from == pos || lastMove.to == pos)
                        val isInCheck = (pos == checkKingPosition)
                        val isBeingDragged = (dragStartPos == pos && draggedPiece != null)

                        SquareView(
                            position = pos,
                            piece = piece,
                            isSelected = isSelected,
                            isLegalMove = isLegal,
                            isLastMove = isLast,
                            isInCheck = isInCheck,
                            hidePiece = isBeingDragged,
                            isLight = (boardRow + boardCol) % 2 == 0,
                            // Ne iOS formula: Android ne rotira tablu nego obilazi
                            // obrnutim redom — vidi `BoardCoordinates`.
                            isBottomEdge = BoardCoordinates.isBottomEdge(pos, isFlipped),
                            isLeftEdge = BoardCoordinates.isLeftEdge(pos, isFlipped),
                            isFlipped = isFlipped,
                            boardTheme = boardTheme,
                            pieceStyle = pieceStyle,
                            showCoordinates = showCoordinates,
                            showLastMoveHighlight = showLastMoveHighlight,
                            showLegalMoves = showLegalMoves,
                            lastMove = lastMove,
                            squareSize = squareSize,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(if (interactive) Modifier.clickable { onTap(pos) } else Modifier)
                        )
                    }
                }
            }
        }

        if (arrows.isNotEmpty()) BoardArrowsLayer(arrows, isFlipped)

        // Floating Piece Overlay during Drag & Drop
        if (draggedPiece != null) {
            val p = draggedPiece!!
            val assetName = getAssetName(p, pieceStyle)

            AsyncImage(
                model = "file:///android_asset/pieces/$assetName.svg",
                contentDescription = null,
                modifier = Modifier
                    .size(squareSize)
                    .offset {
                        IntOffset(
                            (dragTouchOffset.x - squareSizePx / 2).roundToInt(),
                            (dragTouchOffset.y - squareSizePx / 2).roundToInt()
                        )
                    }
                    .scale(1.18f)
                    .graphicsLayer {
                        shadowElevation = 8.dp.toPx()
                    }
                    // Za `BoardDragSurvivesBoardChangeTest` (izdanje 2.4).
                    .testTag("board.dragOverlay")
            )
        }

        // Victory Confetti Overlay on Checkmate
        // Analiza (`interactive = false`) prikazuje i mat koji je igrac izgubio, pa se tu ne slavi.
        ConfettiOverlay(isTriggered = interactive && gameStatus is GameStatus.Checkmate)
        }
    }
}

/** Strelica na tabli, u koordinatama table. iOS: `BoardArrow` (`Views/BoardArrows.swift`). */
data class BoardArrow(val from: Position, val to: Position, val color: Color)

/** Iste mere kao iOS `BoardArrowShape`, u udelima polja. Android tablu obilazi obrnuto, pa se okrece ovde. */
@Composable
private fun BoardArrowsLayer(arrows: List<BoardArrow>, isFlipped: Boolean) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val square = size.width / 8
        fun center(p: Position): Offset {
            val row = if (isFlipped) 7 - p.row else p.row
            val col = if (isFlipped) 7 - p.col else p.col
            return Offset((col + 0.5f) * square, (row + 0.5f) * square)
        }
        for (arrow in arrows) {
            val a = center(arrow.from)
            val b = center(arrow.to)
            val direction = (b - a) / (b - a).getDistance().coerceAtLeast(1f)
            val side = Offset(-direction.y, direction.x)
            // Krece van sredine figure, vrh staje malo pre sredine polja.
            val start = a + direction * (square * 0.3f)
            val tip = b - direction * (square * 0.06f)
            val neck = tip - direction * (square * 0.36f)
            val half = side * (square * 0.075f)
            val head = side * (square * 0.21f)
            val path = Path().apply {
                moveTo((start + half).x, (start + half).y)
                for (p in listOf(neck + half, neck + head, tip, neck - head, neck - half, start - half)) lineTo(p.x, p.y)
                close()
            }
            drawPath(path, arrow.color.copy(alpha = 0.92f))
            drawPath(path, Color.Black.copy(alpha = 0.55f), style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}

@Composable
fun SquareView(
    position: Position,
    piece: ChessPiece?,
    isSelected: Boolean,
    isLegalMove: Boolean,
    isLastMove: Boolean,
    isInCheck: Boolean = false,
    hidePiece: Boolean = false,
    isLight: Boolean,
    isBottomEdge: Boolean,
    isLeftEdge: Boolean,
    isFlipped: Boolean,
    boardTheme: BoardTheme,
    pieceStyle: PieceStyle,
    showCoordinates: Boolean,
    showLastMoveHighlight: Boolean,
    showLegalMoves: Boolean,
    lastMove: ChessMove?,
    squareSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    // Determine square base background
    val isDark = LocalChesskoColors.current.isDark
    val baseModifier = Modifier.background(if (isLight) boardTheme.lightColor(isDark) else boardTheme.darkColor(isDark))

    val animPercent = remember { Animatable(0f) }
    LaunchedEffect(lastMove) {
        if (lastMove != null && lastMove.to == position) {
            animPercent.snapTo(0f)
            animPercent.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
            )
        } else {
            animPercent.snapTo(1f)
        }
    }

    // Selection pulse animation
    val selectionTransition = rememberInfiniteTransition(label = "selectionPulse")
    val selectionScale by selectionTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "selectionScale"
    )

    // Check pulse animation
    val checkTransition = rememberInfiniteTransition(label = "checkPulse")
    val checkAlpha by checkTransition.animateFloat(
        initialValue = 0.40f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "checkAlpha"
    )

    Box(
        modifier = modifier
            .then(baseModifier)
            .aspectRatio(1f)
    ) {
        // King in Check Red Aura
        if (isInCheck) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFEF4444).copy(alpha = checkAlpha),
                                Color(0xFFDC2626).copy(alpha = checkAlpha * 0.5f),
                                Color.Transparent
                            )
                        )
                    )
                    .border(2.dp, Color(0xFFEF4444).copy(alpha = checkAlpha))
            )
        }

        // Last-move highlight
        if (isLastMove && showLastMoveHighlight && !isInCheck) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFE0B252).copy(alpha = 0.55f))
            )
        }

        // Selection highlight
        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF00D2FF).copy(alpha = 0.28f))
                    .border(1.5.dp, Color(0xFF00D2FF).copy(alpha = 0.75f))
            )
        }

        // Animated Legal Move Indicators
        val dotAlpha by animateFloatAsState(
            targetValue = if (isLegalMove && showLegalMoves) 1f else 0f,
            animationSpec = tween(180),
            label = "dotAlpha"
        )
        val dotScale by animateFloatAsState(
            targetValue = if (isLegalMove && showLegalMoves) 1f else 0.4f,
            animationSpec = tween(180),
            label = "dotScale"
        )

        if (dotAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = dotAlpha
                        scaleX = dotScale
                        scaleY = dotScale
                    }
            ) {
                if (piece != null) {
                    // Capture ring
                    Canvas(modifier = Modifier.fillMaxSize().padding(1.dp)) {
                        val strokeWidth = size.width * 0.08f
                        drawRect(
                            color = Color(0xFF00D2FF).copy(alpha = 0.65f),
                            style = Stroke(width = strokeWidth)
                        )
                    }
                } else {
                    // Empty-square dot
                    // 0,55 je iOS vrednost (`SquareView.swift:182`). Android je nosio 0,45 —
                    // isti pomak od -0,10 koji je imao i prsten iznad. Plan faze 6d-2 je oba
                    // broja zamenio mestima i zato je trazio popravku samo jednog; drugi je
                    // ispravljen posto je izvrsilac razliku prijavio umesto da je precuti.
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.28f)
                            .clip(CircleShape)
                            .background(Color(0xFF00D2FF).copy(alpha = 0.55f))
                            .align(Alignment.Center)
                    )
                }
            }
        }

        // Render piece
        if (piece != null && !hidePiece) {
            val assetName = getAssetName(piece, pieceStyle)

            val translationX: androidx.compose.ui.unit.Dp
            val translationY: androidx.compose.ui.unit.Dp

            if (lastMove != null && lastMove.to == position && animPercent.value < 1f) {
                val dx = if (isFlipped) {
                    (lastMove.to.col - lastMove.from.col) * squareSize.value
                } else {
                    (lastMove.from.col - lastMove.to.col) * squareSize.value
                }
                val dy = if (isFlipped) {
                    (lastMove.to.row - lastMove.from.row) * squareSize.value
                } else {
                    (lastMove.from.row - lastMove.to.row) * squareSize.value
                }
                translationX = (dx * (1f - animPercent.value)).dp
                translationY = (dy * (1f - animPercent.value)).dp
            } else {
                translationX = 0.dp
                translationY = 0.dp
            }

            // Razmak oko figure je deo polja, ne fiksan broj: iOS `SquareView.swift` crta
            // figuru sa `.padding(geo.size.width * 0.05)`, dakle na 90 % polja. Raniji fiksni
            // `6.dp` je na telefonu (polje ~51 dp) davao ~76 % i figure su bile vidljivo manje.
            val imageModifier = Modifier
                .fillMaxSize()
                .padding(squareSize * PIECE_INSET_FRACTION)
                .offset(x = translationX, y = translationY)
                .scale(if (isSelected) selectionScale else 1.0f)
                // Za `BoardDragSurvivesBoardChangeTest`: polazno polje mora ponovo da
                // crta figuru kad prevlačenje prekine promena table.
                .testTag("board.piece.${position.row}.${position.col}")

            AsyncImage(
                model = "file:///android_asset/pieces/$assetName.svg",
                contentDescription = null,
                modifier = imageModifier
            )
        }

        // Coordinates
        if (showCoordinates) {
            val labelColor = if (isLight) boardTheme.darkColor(isDark) else boardTheme.lightColor(isDark)
            
            // File letter (a-h)
            if (isBottomEdge) {
                val fileChar = ('a' + position.col)
                Text(
                    text = fileChar.toString(),
                    color = labelColor,
                    fontSize = BoardCoordinateSize,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                )
            }

            // Rank number (1-8)
            if (isLeftEdge) {
                val rankNum = (8 - position.row)
                Text(
                    text = rankNum.toString(),
                    color = labelColor,
                    fontSize = BoardCoordinateSize,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(2.dp)
                )
            }
        }
    }
}

fun getAssetName(piece: ChessPiece, style: PieceStyle): String {
    val color = if (piece.color == PieceColor.WHITE) "white" else "black"
    val type = piece.type.name.lowercase()
    return style.assetSuffix?.let { "piece_${color}_${type}_$it" } ?: "piece_${color}_${type}"
}

@Composable
fun ConfettiOverlay(isTriggered: Boolean) {
    if (!isTriggered) return

    val particles = remember {
        List(50) {
            ConfettiParticle(
                x = (0..1000).random() / 1000f,
                y = -(0..500).random() / 1000f,
                size = (10..22).random().toFloat(),
                speedY = (0.005f + (0..100).random() / 10000f),
                speedX = (-0.004f + (0..80).random() / 10000f),
                rotation = (0..360).random().toFloat(),
                rotationSpeed = (-6f + (0..120).random() / 10f),
                color = listOf(
                    Color(0xFFFFD700), // Gold
                    Color(0xFF00D2FF), // Cyan
                    Color(0xFFFF4081), // Pink
                    Color(0xFF10B981), // Emerald
                    Color(0xFFA855F7), // Purple
                    Color.White
                ).random()
            )
        }
    }

    var frameTime by remember { mutableStateOf(0L) }
    LaunchedEffect(isTriggered) {
        while (isTriggered) {
            withFrameNanos { frameTime = it }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val w = size.width
        val h = size.height

        for (p in particles) {
            p.y += p.speedY
            p.x += p.speedX
            p.rotation += p.rotationSpeed

            if (p.y > 1.1f) {
                p.y = -0.1f
                p.x = (0..1000).random() / 1000f
            }

            val px = p.x * w
            val py = p.y * h

            withTransform({
                translate(left = px, top = py)
                rotate(degrees = p.rotation)
            }) {
                drawRect(
                    color = p.color,
                    topLeft = Offset(-p.size / 2, -p.size / 2),
                    size = Size(p.size, p.size * 0.55f)
                )
            }
        }
    }
}

private class ConfettiParticle(
    var x: Float,
    var y: Float,
    val size: Float,
    val speedY: Float,
    val speedX: Float,
    var rotation: Float,
    val rotationSpeed: Float,
    val color: Color
)

