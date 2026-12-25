package com.veljkoni.chessko.ui

import com.veljkoni.chessko.logic.locPercent
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locMove
import com.veljkoni.chessko.logic.locPlural
import com.veljkoni.chessko.models.BeginnerExplanation
import androidx.compose.ui.text.style.TextAlign

import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.veljkoni.chessko.logic.AnalysisInput
import com.veljkoni.chessko.logic.GameArchive
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.locF
import com.veljkoni.chessko.models.ChessMove
import com.veljkoni.chessko.models.GameState
import com.veljkoni.chessko.models.MistakeDetail
import com.veljkoni.chessko.models.MistakeReason
import com.veljkoni.chessko.models.MoveClass
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.models.Position
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.veljkoni.chessko.ui.theme.DSRowDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.models.AnalyzedMove
import com.veljkoni.chessko.models.GameAnalysis
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.viewmodels.AnalysisError
import com.veljkoni.chessko.viewmodels.AnalysisViewModel

// MARK: - Ekran analize partije (Faza 6e, Task 5)
//
// Prenosi `Chessko/Views/AnalysisView.swift`. Cist prikaz gotovog
// `GameAnalysis`-a — ovaj fajl ne racuna nista, sve brojke stizu vec gotove
// iz `AnalysisViewModel`/`GameAnalysis` (Task 1 i 4, oba testirana bez
// ijednog `android.*` uvoza). Kako klasa poteza izgleda (simbol + ispuna)
// zna `MoveClassBadge` (`GameComponents.kt`); ovaj fajl samo slaze ekran.
//
// **Sopstveni `AnalysisViewModel`, ne deljen.** Pravi se preko `remember`,
// NE preko `viewModel()`/`ViewModelStoreOwner` — ovaj ekran se otvara kao
// celoekransko odrediste (`FullScreenDestination`, `FullScreen.kt`; nema
// NavHost-a u projektu), pa bi `viewModel()` vezao zivotni vek za Activity, a
// ne za sam ekran:
// `onCleared()` se tada ne bi izvrsio dok korisnik ne zatvori CELU
// aplikaciju. `DisposableEffect` ispod zove `cancel()` eksplicitno pri
// zatvaranju ekrana — isti razlog zasto `AnalysisViewModel`-ova doc-komentar
// eksplicitno kaze da se `onCleared()` NE sme koristiti kao jedina zastita.
// Bez ovoga bi korisnik koji zatvori analizu i odmah zapocne novu partiju
// cekao da se svih ~N pretraga zavrsi pre nego sto AI odigra prvi potez —
// `StockfishEngine` je `object` sa JEDNIM `searchMutex`-om.
//
// **Izgled „Vece".** Tacnost oba igraca kao veliki serif brojevi, pa tabla sa izabranim
// potezom, objasnjenje i tabela poteza u istom skrolu. Strelice ‹ › idu kroz greske igraca;
// dodir na potez u tabeli bira taj potez na tabli. Klasa poteza je simbol u boji porodice
// iza poteza; `DS.accent` se za klasu NE koristi. Tacnost ispod
// `GameAnalysis.MIN_MOVES_FOR_ACCURACY` sopstvenih poteza je „—" uz napomenu.

@Composable
fun AnalysisView(input: AnalysisInput, onClose: () -> Unit) {
    val context = LocalContext.current
    val archive = remember { GameArchive.getInstance(context) }
    val analysisViewModel = remember { AnalysisViewModel() }

    // Analiza od desetina pozicija ne sme da nastavi da melje kad ekran
    // nestane — vidi doc-komentar iznad.
    DisposableEffect(Unit) {
        onDispose { analysisViewModel.cancel() }
    }
    LaunchedEffect(Unit) { analysisViewModel.start(input, archive) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DS.ground)
    ) {
        AnalysisTitleBar(loc("Analiza partije"), onClose)
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val analysis = analysisViewModel.analysis
            val error = analysisViewModel.error
            val scroll = rememberScrollState()
            val isTablet = isTabletWindow()
            val isLandscape = maxWidth > maxHeight
            // Pejzaz na telefonu: tabla ne sme da pojede ceo ekran.
            val side = boardSide(
                maxWidth, maxHeight, isTablet, isLandscape,
                phoneHeightReserve = if (isLandscape) 40.dp else 0.dp
            ).coerceIn(minOf(220.dp, maxWidth), ReadableWidth)
            val fullBleed = side >= maxWidth - 0.5.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(bottom = DS.Space.xl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when {
                    error != null -> ReadableColumn {
                        ErrorMessage(error)
                        // Partija bez poteza i aplikacija bez motora nemaju sta da pokusaju ponovo.
                        if (input.replay.moves.isNotEmpty() && error != AnalysisError.ENGINE_UNAVAILABLE) {
                            PuzzleButton(
                                icon = "ponovo",
                                label = loc("Pokušaj ponovo"),
                                primary = true,
                                onClick = { analysisViewModel.start(input, archive) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    analysis != null -> {
                        AnalysisResult(input, analysis, analysisViewModel.details, side, fullBleed, scroll)
                    }
                    else -> ReadableColumn {
                        // Broj pozicija, ne poteza: motor trazi i pocetnu.
                        val total = input.replay.states.size
                        val done = (analysisViewModel.progress * total).roundToInt().coerceIn(0, total)
                        RunningView(progress = analysisViewModel.progress, done = done, total = total)
                    }
                }
            }
        }
    }
}

/** Naslov u sredini i „Zatvori" desno, isti na analizi, spisku gresaka i vezbi. */
@Composable
internal fun AnalysisTitleBar(title: String, onClose: () -> Unit) {
    DSScreenBar(
        title = {
            Text(
                text = title,
                color = DS.ink,
                style = Type.heading,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
        },
        trailing = { DSBarButton("zatvori", loc("Zatvori"), onClose) }
    )
}

@Composable
private fun ColumnScope.AnalysisResult(
    input: AnalysisInput,
    analysis: GameAnalysis,
    details: List<MistakeDetail>,
    side: Dp,
    fullBleed: Boolean,
    scroll: ScrollState
) {
    // Greske kroz koje idu strelice: igraceve, a u igri u dvoje obe strane.
    val mistakes = remember(analysis) {
        analysis.moves.filter {
            (it.moveClass == MoveClass.MISTAKE || it.moveClass == MoveClass.BLUNDER) &&
                (input.mine == null || it.byWhite == (input.mine == PieceColor.WHITE))
        }
    }
    // Najgora greska igraca; bez nje prelomni potez, inace poslednji potez.
    var ply by remember(analysis) {
        mutableIntStateOf(
            mistakes.maxByOrNull { it.cpLoss }?.ply ?: analysis.turningPoint?.ply ?: maxOf(0, analysis.moves.size - 1)
        )
    }
    val move = analysis.moves.getOrNull(ply) ?: return
    val detail = details.firstOrNull { it.ply == ply }
    val scope = rememberCoroutineScope()
    var boardTop by remember { mutableIntStateOf(0) }

    ReadableColumn { AccuracySection(analysis) }

    // Uz slab potez: pozicija pre njega i dve strelice. Uz ostale: pozicija posle poteza.
    val state = input.replay.states[if (detail == null) ply + 1 else ply]
    val played = DS.danger
    val better = DS.success
    AnalysisBoard(
        state = state,
        isFlipped = input.mine == PieceColor.BLACK,
        lastMove = input.replay.moves.getOrNull(if (detail == null) ply else ply - 1),
        arrows = detail?.let {
            listOf(BoardArrow(it.played.from, it.played.to, played), BoardArrow(it.better.from, it.better.to, better))
        } ?: emptyList(),
        fullBleed = fullBleed,
        modifier = Modifier
            .onGloballyPositioned { boardTop = it.positionInParent().y.roundToInt() }
            .size(side)
    )

    ReadableColumn {
        Explanation(
            move = move,
            detail = detail,
            mistakes = mistakes,
            isTurningPoint = ply == analysis.turningPoint?.ply,
            total = analysis.moves.size,
            onSelect = { ply = it }
        )
        AnalysisMoveList(
            analysis = analysis,
            selectedPly = ply,
            onSelect = {
                ply = it
                scope.launch { scroll.animateScrollTo(boardTop) }
            }
        )
    }
}

/** Tabla sa podesavanjima igraca (tema, stil, koordinate); deli je i vezba gresaka. */
@Composable
internal fun AnalysisBoard(
    state: GameState,
    isFlipped: Boolean,
    lastMove: ChessMove?,
    fullBleed: Boolean,
    modifier: Modifier = Modifier,
    selected: Position? = null,
    legalMoves: List<ChessMove> = emptyList(),
    arrows: List<BoardArrow> = emptyList(),
    onTap: ((Position) -> Unit)? = null
) {
    val context = LocalContext.current
    val settings = remember { SettingsManager.getInstance(context) }
    BoardView(
        board = state.board,
        isFlipped = isFlipped,
        selectedPosition = selected,
        legalMoves = legalMoves,
        lastMove = lastMove,
        gameStatus = state.status,
        boardTheme = BoardTheme.entries.find { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC,
        pieceStyle = PieceStyle.entries.find { it.rawValue == settings.pieceStyle } ?: PieceStyle.defaultStyle,
        showCoordinates = settings.showCoordinates,
        showLastMoveHighlight = settings.showLastMoveHighlight,
        showLegalMoves = settings.showLegalMoves,
        allowsStyleSwipe = false,
        fullBleed = fullBleed,
        arrows = arrows,
        interactive = onTap != null,
        onTap = { onTap?.invoke(it) },
        modifier = modifier
    )
}

/** Sirina citljive kolone na tabletu; tabla nije sira od nje. */
private val ReadableWidth = 600.dp

/** Citljiva kolona: margine 20, na tabletu najvise 600, u sredini. */
@Composable
private fun ReadableColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = ReadableWidth)
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        content = content
    )
}

// MARK: - Napredak

@Composable
private fun RunningView(progress: Float, done: Int, total: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp)),
            color = DS.accent,
            trackColor = DS.fill,
            // Bez Material tackice na kraju trake (iOS je nema).
            drawStopIndicator = {}
        )
        // Bez `loc()`: goli brojevi se ne prevode, isti obrazac kao iOS
        // (`Text(verbatim: "\(done) / \(total)")`).
        // iOS: `.dsCaption` i `.dsBody` (`Chessko/Views/AnalysisView.swift:66`, `:69`).
        Text(text = "$done / $total", color = DS.inkMuted, style = Type.caption)
        Text(text = loc("Analiziram…"), color = DS.ink, style = Type.body)
    }
}

// MARK: - Greske

@Composable
private fun ErrorMessage(error: AnalysisError) {
    Text(
        text = errorText(error),
        color = DS.inkMuted,
        // iOS: `.dsBody` (`Chessko/Views/AnalysisView.swift:26`).
        style = Type.body,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 32.dp)
    )
}

private fun errorText(error: AnalysisError): String = when (error) {
    AnalysisError.NOT_ENOUGH_MOVES -> loc("Nema dovoljno poteza za analizu.")
    AnalysisError.ENGINE_UNAVAILABLE -> loc("Analiza nije dostupna — motor nije pronađen.")
    AnalysisError.ENGINE_NOT_READY -> loc("Motor se još priprema. Pokušaj ponovo za koji trenutak.")
    AnalysisError.SEARCH_FAILED -> loc("Analiza nije uspela.")
}

// MARK: - Tacnost

/** § 17: ispod praga poteza strana dobija „—" i napomenu (`inkMuted` na `ground`). */
@Composable
private fun AccuracySection(result: GameAnalysis) {
    val white = result.reliableAccuracy(white = true)
    val black = result.reliableAccuracy(white = false)
    // Lokalni format JEZIKA APLIKACIJE; ispod praga poteza „—".
    val whiteText = white?.let { locPercent(it) } ?: "\u2014"
    val blackText = black?.let { locPercent(it) } ?: "\u2014"
    val whiteTitle = loc("Tačnost belog")
    val blackTitle = loc("Tačnost crnog")

    val measurer = rememberTextMeasurer()
    val valueStyle = Type.serif(40.sp)
    val titleStyle = Type.footnote

    Column(modifier = Modifier.padding(top = DS.Space.s, bottom = DS.Space.l)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // Jedno pored drugog dok i broj i najduza rec naziva staju u polovinu;
            // inace (veliki tekst) jedno ispod drugog — nista se ne lomi usred reci.
            val half = constraints.maxWidth / 2 - with(LocalDensity.current) { DS.Space.l.roundToPx() }
            val widest = maxOf(
                listOf(whiteText, blackText).maxOf { measurer.measure(it, valueStyle, maxLines = 1, softWrap = false).size.width },
                "$whiteTitle $blackTitle".split(' ').maxOf { measurer.measure(it, titleStyle, maxLines = 1, softWrap = false).size.width }
            )
            if (widest <= half) {
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    AccuracyFigure(whiteTitle, whiteText, Modifier.weight(1f))
                    VerticalDivider(color = DS.line)
                    Spacer(modifier = Modifier.width(DS.Space.l))
                    AccuracyFigure(blackTitle, blackText, Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(DS.Space.m)) {
                    AccuracyFigure(whiteTitle, whiteText, Modifier.fillMaxWidth())
                    DSRowDivider()
                    AccuracyFigure(blackTitle, blackText, Modifier.fillMaxWidth())
                }
            }
        }
        if (white == null || black == null) {
            Text(
                text = loc("Premalo poteza za procenu tačnosti."),
                color = DS.inkMuted,
                style = Type.caption,
                modifier = Modifier.padding(top = DS.Space.s)
            )
        }
    }
}

@Composable
private fun AccuracyFigure(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(text = value, color = DS.ink, style = Type.serif(40.sp))
        Text(text = title, color = DS.inkMuted, style = Type.footnote)
    }
}

// MARK: - Objasnjenje

@Composable
private fun Explanation(
    move: AnalyzedMove,
    detail: MistakeDetail?,
    mistakes: List<AnalyzedMove>,
    isTurningPoint: Boolean,
    total: Int,
    onSelect: (Int) -> Unit
) {
    val index = mistakes.indexOfFirst { it.ply == move.ply }
    val label = when {
        index >= 0 -> locF("Greška %d od %d", index + 1, mistakes.size)
        isTurningPoint -> loc("Prelomni potez")
        mistakes.isEmpty() -> loc("Bez većih grešaka")
        else -> locF("Potez %d od %d", move.ply + 1, total)
    }
    // Najmanja visina: da tabela ne skace dok se ide kroz greske.
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = DS.Space.l).heightIn(min = 112.dp),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
    ) {
        Column(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(text = label, color = DS.inkMuted, style = Type.footnote)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
            ) {
                Text(text = locMove(move.displayNotation), color = DS.ink, style = Type.screen)
                MoveClassBadge(move.moveClass, style = Type.heading)
            }
            Text(text = sentence(move, detail), color = DS.ink, style = Type.body)
            if (detail != null) {
                Text(
                    text = locF("Bolje: %s", locMove(detail.betterNotation)),
                    color = DS.success,
                    style = Type.body,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (mistakes.size > 1 || (mistakes.size == 1 && index < 0)) {
            Row(modifier = Modifier.offset(x = 12.dp)) {
                StepArrow("levo", loc("Prethodna greška"), mistakes.lastOrNull { it.ply < move.ply }, onSelect)
                StepArrow("desno", loc("Sledeća greška"), mistakes.firstOrNull { it.ply > move.ply }, onSelect)
            }
        }
    }
}

@Composable
private fun StepArrow(icon: String, description: String, target: AnalyzedMove?, onSelect: (Int) -> Unit) {
    IconButton(
        onClick = { target?.let { onSelect(it.ply) } },
        enabled = target != null,
        modifier = Modifier.size(48.dp).alpha(if (target != null) 1f else 0.38f)
    ) {
        DSIcon(icon, tint = DS.accent, contentDescription = description)
    }
}

/** Razlog ako je siguran; inace recenica za pocetnika, a dobar potez samo ime klase. */
private fun sentence(move: AnalyzedMove, detail: MistakeDetail?): String {
    detail?.reason?.let { return it.text }
    when (move.moveClass) {
        MoveClass.BEST, MoveClass.EXCELLENT, MoveClass.GOOD -> return move.moveClass.accessibilityName
        MoveClass.INACCURACY, MoveClass.MISTAKE, MoveClass.BLUNDER -> Unit
    }
    return when (val e = move.beginnerExplanation) {
        is BeginnerExplanation.PawnsLost ->
            if (move.byWhite) locPlural("Beli gubi oko %d piona prednosti.", e.pawns)
            else locPlural("Crni gubi oko %d piona prednosti.", e.pawns)
        BeginnerExplanation.MissedMate -> if (move.byWhite) loc("Beli propušta mat.") else loc("Crni propušta mat.")
        BeginnerExplanation.AllowedMate -> if (move.byWhite) loc("Beli dozvoljava mat.") else loc("Crni dozvoljava mat.")
    }
}

/** Razlog recima. Ime figure stoji u nominativu, pa recenica radi za sve rodove i jezike. */
private val MistakeReason.text: String
    get() = when (this) {
        is MistakeReason.AllowedMate -> locF("Protivnik sada matira u %d.", n)
        is MistakeReason.MissedMate -> locF("Propušten mat u %d.", n)
        is MistakeReason.Undefended -> locF("%s na %s ostaje bez odbrane.", loc(piece.srbName), square)
        is MistakeReason.Underdefended -> locF("%s na %s nema dovoljno odbrane.", loc(piece.srbName), square)
        is MistakeReason.AllowedFork -> locF("Dozvoljava viljušku: %s.", locMove(reply))
        is MistakeReason.MissedCapture -> locF("Mogla je da se osvoji figura: %s na %s.", loc(piece.srbName), square)
        MistakeReason.MissedFork -> loc("Propuštena je viljuška.")
    }

// MARK: - Lista poteza
//
// Ista tabela kao u Igri (broj · beli · crni), ali u skrolu ekrana — svi redovi, bez
// unutrasnjeg skrola. Dodir bira potez na tabli iznad i vraca ekran na nju.

@Composable
private fun AnalysisMoveList(analysis: GameAnalysis, selectedPly: Int, onSelect: (Int) -> Unit) {
    val classes = remember(analysis) { analysis.moves.associate { it.ply to it.moveClass } }
    val notations = remember(analysis) { analysis.moves.map { it.notation } }
    Column(modifier = Modifier.fillMaxWidth().padding(top = DS.Space.l)) {
        repeat((notations.size + 1) / 2) { row ->
            MoveTableRow(
                row = row,
                notations = notations,
                isSelected = { selectedPly == it },
                onSelectMove = { index -> onSelect(index - 1) }, // broj odigranih poluteza (ply + 1)
                moveClass = { classes[it] }
            )
        }
    }
}
