package com.veljkoni.chessko.ui

import com.veljkoni.chessko.ui.theme.LocalChesskoColors
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.veljkoni.chessko.logic.BoardCoordinateStyle
import com.veljkoni.chessko.logic.BoardCoordinates
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.HapticManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.util.lerp
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ErrorResult
import coil.request.ImageRequest
import com.veljkoni.chessko.logic.BoardSlide
import kotlinx.coroutines.launch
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

    // Klizanje se racuna iz razlike dve table, u istoj kompoziciji u kojoj stigne nova: da se
    // ceka `LaunchedEffect`, figura bi jedan kadar stajala na cilju pa skocila nazad.
    val slideMemory = remember { SlideMemory(board) }
    val slide = remember(board) {
        val dropped = slideMemory.dropped
        BoardSlide.between(slideMemory.board, board, lastMove)
            // Prevucena figura je vec stigla prstom.
            ?.takeUnless { dropped != null && it.from == dropped.first && it.to == dropped.second }
            .also { slideMemory.board = board; slideMemory.dropped = null }
    }
    val slideProgress = remember(slide) { Animatable(if (slide == null) 1f else 0f) }
    LaunchedEffect(slideProgress) {
        if (slide != null) slideProgress.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
    }
    // Kompozicija sazna samo pocetak i kraj; vrednost po kadru cita iskljucivo crtanje.
    val sliding by remember(slideProgress) { derivedStateOf { slideProgress.value < 1f } }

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
        val images = rememberPieceImages(pieceStyle, (squareSizePx * (1 - 2 * PIECE_INSET_FRACTION)).roundToInt())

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
                        slideMemory.dropped = null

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
                                    slideMemory.dropped = startPos to targetPos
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
                        val isSlideTarget = sliding && slide?.to == pos
                        val piece = if (isSlideTarget) slide?.captured else board[boardRow][boardCol]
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
                            isMated = isInCheck && gameStatus is GameStatus.Checkmate,
                            hidePiece = isBeingDragged,
                            isLight = (boardRow + boardCol) % 2 == 0,
                            // Ne iOS formula: Android ne rotira tablu nego obilazi
                            // obrnutim redom — vidi `BoardCoordinates`.
                            isBottomEdge = BoardCoordinates.isBottomEdge(pos, isFlipped),
                            isLeftEdge = BoardCoordinates.isLeftEdge(pos, isFlipped),
                            isFlipped = isFlipped,
                            boardTheme = boardTheme,
                            pieceStyle = pieceStyle,
                            images = images,
                            showCoordinates = showCoordinates,
                            showLastMoveHighlight = showLastMoveHighlight,
                            showLegalMoves = showLegalMoves,
                            squareSize = squareSize,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(
                                    // Bez talasa pod prstom: dodir vec potvrdjuje boja izabranog polja,
                                    // a talas je ostajao kao siva mrlja preko oznake poteza (iOS ga nema).
                                    if (interactive) Modifier.clickable(interactionSource = null, indication = null) { onTap(pos) }
                                    else Modifier
                                )
                        )
                    }
                }
            }
        }

        // Figura u pokretu je iznad cele table. U svom polju bi je prekrila polja koja se crtaju
        // kasnije, pa je potez navise izgledao kao da figura nestane i iskoci na cilju.
        if (sliding && slide != null) {
            Box(
                modifier = Modifier
                    .size(squareSize)
                    .graphicsLayer {
                        val col = lerp(slide.from.col.toFloat(), slide.to.col.toFloat(), slideProgress.value)
                        val row = lerp(slide.from.row.toFloat(), slide.to.row.toFloat(), slideProgress.value)
                        translationX = (if (isFlipped) 7 - col else col) * squareSizePx
                        translationY = (if (isFlipped) 7 - row else row) * squareSizePx
                    }
                    .drawBehind { drawPiece(images[getAssetName(slide.piece, pieceStyle)]) }
                    .testTag("board.slide")
            )
        }

        if (arrows.isNotEmpty()) BoardArrowsLayer(arrows, isFlipped)

        // Floating Piece Overlay during Drag & Drop
        draggedPiece?.let { dragged ->
            Box(
                modifier = Modifier
                    .size(squareSize)
                    .graphicsLayer {
                        translationX = dragTouchOffset.x - squareSizePx / 2
                        translationY = dragTouchOffset.y - squareSizePx / 2
                        scaleX = 1.3f
                        scaleY = 1.3f
                    }
                    .drawBehind { drawPiece(images[getAssetName(dragged, pieceStyle)]) }
                    // Za `BoardDragSurvivesBoardChangeTest` (izdanje 2.4).
                    .testTag("board.dragOverlay")
            )
        }
        }
    }
}

/** Prethodna tabla i poslednje spustanje prstom. Obicna polja: promena ne sme da pokrene kompoziciju. */
private class SlideMemory(var board: List<List<ChessPiece?>>) {
    var dropped: Pair<Position, Position>? = null
}

/**
 * Svih 12 figura stila kao gotove slike, u tacnoj velicini na polju. Zajednicke su za celu tablu,
 * pa se figura na novom polju nacrta u istom kadru; `AsyncImage` po polju ju je ucitavao iznova.
 */
@Composable
private fun rememberPieceImages(style: PieceStyle, pixels: Int): Map<String, ImageBitmap> {
    val context = LocalContext.current
    fun key(asset: String) = MemoryCache.Key("board/$asset/$pixels")
    val assets = remember(style) {
        PieceColor.entries.flatMap { color -> PieceType.entries.map { getAssetName(ChessPiece(it, color), style) } }
    }
    val images = remember(style, pixels) {
        mutableStateMapOf<String, ImageBitmap>().apply {
            for (asset in assets) context.imageLoader.memoryCache?.get(key(asset))?.let { put(asset, it.bitmap.asImageBitmap()) }
        }
    }
    LaunchedEffect(images) {
        if (pixels <= 0) return@LaunchedEffect
        for (asset in assets) if (asset !in images) launch {
            val request = ImageRequest.Builder(context).data("file:///android_asset/pieces/$asset.svg")
                .size(pixels).memoryCacheKey(key(asset)).build()
            val result = context.imageLoader.execute(request)
            if (result is ErrorResult) Log.w("BoardView", "Figura $asset nije ucitana", result.throwable)
            result.drawable?.toBitmap()?.let { images[asset] = it.asImageBitmap() }
        }
    }
    return images
}

/** Slika je vec u velicini za ekran, pa se crta bez skaliranja, na sredini. */
private fun DrawScope.drawPiece(image: ImageBitmap?) {
    if (image == null) return
    drawImage(image, topLeft = Offset(((size.width - image.width) / 2).roundToInt().toFloat(), ((size.height - image.height) / 2).roundToInt().toFloat()))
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
    /** Matiran kralj: obara se na bok, kao na pravoj tabli, a crveno se smiri. */
    isMated: Boolean = false,
    hidePiece: Boolean = false,
    isLight: Boolean,
    isBottomEdge: Boolean,
    isLeftEdge: Boolean,
    isFlipped: Boolean,
    boardTheme: BoardTheme,
    pieceStyle: PieceStyle,
    images: Map<String, ImageBitmap>,
    showCoordinates: Boolean,
    showLastMoveHighlight: Boolean,
    showLegalMoves: Boolean,
    squareSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val isDark = LocalChesskoColors.current.isDark
    val squareColor = if (isLight) boardTheme.lightColor(isDark) else boardTheme.darkColor(isDark)

    // Pulsiranje postoji SAMO na polju kome treba. Ranije je svako od 64 polja vrtelo dve
    // beskonacne animacije, i kad se na tabli nista ne desava.
    val selectionScale = if (isSelected) pulse(1f, 1.07f, 700, FastOutSlowInEasing) else null
    val checkAlpha = if (isInCheck && !isMated) pulse(0.40f, 0.85f, 650, LinearEasing) else null
    val hint = animateFloatAsState(
        targetValue = if (isLegalMove && showLegalMoves) 1f else 0f,
        animationSpec = tween(180),
        label = "hint"
    )

    // Prvo stigne potez koji matira, pa kralj pada.
    val fall = animateFloatAsState(
        targetValue = if (isMated) 1f else 0f,
        animationSpec = if (isMated) {
            keyframes { durationMillis = 1150; 0f at 400 using FastOutLinearInEasing; 1f at 800; 0.93f at 930; 1f at 1150 }
        } else snap(),
        label = "fall"
    )

    val showsLastMove = isLastMove && showLastMoveHighlight && !isInCheck
    // Vrednosti animacija se citaju u crtanju, pa kadar ne sastavlja polje iznova.
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .drawBehind {
                drawRect(squareColor)
                if (isMated) drawRect(CheckRed.copy(alpha = 0.42f * fall.value))
                checkAlpha?.value?.let { alpha ->
                    drawRect(
                        Brush.radialGradient(
                            listOf(CheckRed.copy(alpha = alpha), Color(0xFFDC2626).copy(alpha = alpha * 0.5f), Color.Transparent)
                        )
                    )
                    drawInnerBorder(CheckRed.copy(alpha = alpha), 2.dp.toPx())
                }
                if (showsLastMove) drawRect(Color(0xFFE0B252).copy(alpha = 0.55f))
                if (isSelected) {
                    drawRect(HintCyan.copy(alpha = 0.28f))
                    drawInnerBorder(HintCyan.copy(alpha = 0.75f), 1.5.dp.toPx())
                }
                if (hint.value > 0f) scale(lerp(0.4f, 1f, hint.value)) {
                    if (piece != null) {
                        // Prsten uzimanja
                        val inset = 1.dp.toPx()
                        drawRect(
                            HintCyan.copy(alpha = 0.65f * hint.value),
                            topLeft = Offset(inset, inset), size = Size(size.width - 2 * inset, size.height - 2 * inset),
                            style = Stroke((size.width - 2 * inset) * 0.08f)
                        )
                    } else {
                        // Tacka na praznom polju; 0,55 je iOS vrednost (`SquareView.swift`).
                        drawCircle(HintCyan.copy(alpha = 0.55f * hint.value), radius = size.width * 0.14f)
                    }
                }
            }
    ) {
        if (piece != null && !hidePiece) {
            // Razmak oko figure je deo polja, ne fiksan broj: iOS `SquareView.swift` crta
            // figuru sa `.padding(geo.size.width * 0.05)`, dakle na 90 % polja.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(squareSize * PIECE_INSET_FRACTION)
                    .graphicsLayer {
                        rotationZ = 84f * fall.value
                        translationY = size.height * 0.12f * fall.value
                        val scale = selectionScale?.value ?: 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .drawBehind { drawPiece(images[getAssetName(piece, pieceStyle)]) }
                    // Za `BoardDragSurvivesBoardChangeTest`: polazno polje mora ponovo da
                    // crta figuru kad prevlačenje prekine promena table.
                    .testTag("board.piece.${position.row}.${position.col}")
            )
        }

        // Coordinates
        if (showCoordinates) {
            // Zlatno polje poslednjeg poteza je svetlije od tamnog polja ispod njega.
            val square = squareColor
            val highlighted = showsLastMove
            val labelColor = if (!highlighted && BoardCoordinateStyle.prefersWhite(square.luminance())) Color.White
                else Color(BoardCoordinateStyle.DARK_INK)
            // Prati polje, ne velicinu teksta u sistemu: oznaka je deo table.
            val labelSize = with(LocalDensity.current) { BoardCoordinateStyle.fontSize(squareSize.value).dp.toSp() }
            val labelInset = maxOf(1.5.dp, squareSize * 0.03f)
            // Obrub u boji polja: slovo se cita i uz postolje tamne figure.
            val labelStyle = TextStyle(
                shadow = Shadow(if (highlighted) Color.Transparent else square, blurRadius = with(LocalDensity.current) { 2.dp.toPx() }),
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            )
            
            // File letter (a-h)
            if (isBottomEdge) {
                val fileChar = ('a' + position.col)
                Text(
                    text = fileChar.toString(),
                    color = labelColor,
                    fontSize = labelSize,
                    lineHeight = labelSize,
                    fontWeight = FontWeight.Bold,
                    style = labelStyle,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = labelInset)
                )
            }

            // Rank number (1-8)
            if (isLeftEdge) {
                val rankNum = (8 - position.row)
                Text(
                    text = rankNum.toString(),
                    color = labelColor,
                    fontSize = labelSize,
                    lineHeight = labelSize,
                    fontWeight = FontWeight.Bold,
                    style = labelStyle,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = labelInset, vertical = 2.dp)
                )
            }
        }
    }
}

private val CheckRed = Color(0xFFEF4444)
private val HintCyan = Color(0xFF00D2FF)

@Composable
private fun pulse(from: Float, to: Float, millis: Int, easing: Easing): State<Float> =
    rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = from,
        targetValue = to,
        animationSpec = infiniteRepeatable(tween(millis, easing = easing), RepeatMode.Reverse),
        label = "pulse"
    )

/** Ivica cela unutar polja, kao `Modifier.border`. */
private fun DrawScope.drawInnerBorder(color: Color, width: Float) = drawRect(
    color, topLeft = Offset(width / 2, width / 2), size = Size(size.width - width, size.height - width), style = Stroke(width)
)

fun getAssetName(piece: ChessPiece, style: PieceStyle): String {
    val color = if (piece.color == PieceColor.WHITE) "white" else "black"
    val type = piece.type.name.lowercase()
    return style.assetSuffix?.let { "piece_${color}_${type}_$it" } ?: "piece_${color}_${type}"
}
