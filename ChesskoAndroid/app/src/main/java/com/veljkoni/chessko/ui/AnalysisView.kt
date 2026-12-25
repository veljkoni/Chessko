package com.veljkoni.chessko.ui

import com.veljkoni.chessko.logic.locPercent
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locMove
import com.veljkoni.chessko.logic.locPlural
import com.veljkoni.chessko.logic.EvaluationLabel
import com.veljkoni.chessko.models.BeginnerExplanation
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.models.AnalyzedMove
import com.veljkoni.chessko.models.GameAnalysis
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.viewmodels.AnalysisError
import com.veljkoni.chessko.viewmodels.AnalysisViewModel
import com.veljkoni.chessko.viewmodels.GameViewModel
import kotlin.math.max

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
// **Izgled „Vece".** Bez kartica: tacnost oba igraca kao veliki serif brojevi,
// prelomni potez u traci `surface` preko cele sirine („Pogledaj na tabli"), pa
// tabela poteza (`MoveTableRow`, `MoveHistoryView.kt`) u istom skrolu. Klasa poteza
// je simbol u boji porodice iza poteza; `DS.accent` se za klasu NE koristi.
// Tacnost ispod `GameAnalysis.MIN_MOVES_FOR_ACCURACY` sopstvenih poteza je „—" uz
// napomenu. iOS: `Chessko/Views/AnalysisView.swift`, ista pravila.

@Composable
fun AnalysisView(
    viewModel: GameViewModel,
    onClose: () -> Unit,
    // Samo ekran Igra ume da pokaze poziciju iz pregleda. Korak Puta i partija preko
    // interneta crtaju kraj partije, pa tu potezi i „Pogledaj na tabli" nisu dugmad.
    opensBoard: Boolean = true
) {
    val analysisViewModel = remember { AnalysisViewModel() }

    // Analiza od desetina pozicija ne sme da nastavi da melje kad ekran
    // nestane — vidi doc-komentar klase iznad.
    DisposableEffect(Unit) {
        onDispose { analysisViewModel.cancel() }
    }

    LaunchedEffect(Unit) {
        analysisViewModel.start(
            states = viewModel.allHistoryStates,
            notations = viewModel.gameState.moveNotations
        )
    }

    // Broj pozicija za prikaz napretka „N / M" — snimljen jednom pri otvaranju
    // ekrana (partija se ne menja dok je analiza otvorena).
    val total = remember { max(1, viewModel.allHistoryStates.size) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DS.ground)
    ) {
        DSScreenBar(
            title = {
                Text(
                    text = loc("Analiza partije"),
                    color = DS.ink,
                    style = Type.heading,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() }
                )
            },
            trailing = { DSBarButton("zatvori", loc("Zatvori"), onClose) }
        )

        val analysis = analysisViewModel.analysis
        val error = analysisViewModel.error
        val notations = viewModel.gameState.moveNotations

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = DS.Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                error != null -> ReadableColumn {
                    ErrorMessage(error)
                    // Bez motora ponovni pokusaj ne pomaze.
                    if (notations.isNotEmpty() && error != AnalysisError.ENGINE_UNAVAILABLE) {
                        PuzzleButton(
                            icon = "ponovo",
                            label = loc("Pokušaj ponovo"),
                            primary = true,
                            onClick = {
                                analysisViewModel.start(states = viewModel.allHistoryStates, notations = notations)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                analysis != null -> {
                    ReadableColumn { AccuracySection(analysis) }
                    analysis.turningPoint?.let { tp ->
                        TurningPointBand(
                            move = tp,
                            onOpen = if (opensBoard) ({ open(viewModel, tp, onClose) }) else null
                        )
                    }
                    ReadableColumn {
                        AnalysisMoveList(
                            analysis = analysis,
                            selectedMoveIndex = viewModel.viewingMoveIndex,
                            onSelectMove = if (opensBoard) ({ index -> // broj odigranih poluteza (ply + 1)
                                viewModel.goToMove(index)
                                onClose()
                            }) else null
                        )
                    }
                }
                else -> ReadableColumn {
                    val done = (analysisViewModel.progress * total).toInt().coerceIn(0, total)
                    RunningView(progress = analysisViewModel.progress, done = done, total = total)
                }
            }
        }
    }
}

/** Citljiva kolona: margine 20, na tabletu najvise 600, u sredini. */
@Composable
private fun ReadableColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        content = content
    )
}

/// Otvara poziciju POSLE odigranog poteza u zatecenom review modu.
/// `allHistoryStates` indeks je `ply + 1` jer je na indeksu 0 pocetna
/// pozicija, pre ijednog poteza — isti obrazac kao iOS `open(_:)`.
private fun open(viewModel: GameViewModel, move: AnalyzedMove, onClose: () -> Unit) {
    viewModel.goToMove(move.ply + 1)
    onClose()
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

// MARK: - Prelomni potez

/** Recenica za pocetnika (§ 6). Strana je ona koja je odigrala potez. */
private fun explanation(move: AnalyzedMove): String = when (val e = move.beginnerExplanation) {
    is BeginnerExplanation.PawnsLost ->
        if (move.byWhite) locPlural("Beli gubi oko %d piona prednosti.", e.pawns)
        else locPlural("Crni gubi oko %d piona prednosti.", e.pawns)
    BeginnerExplanation.MissedMate -> if (move.byWhite) loc("Beli propušta mat.") else loc("Crni propušta mat.")
    BeginnerExplanation.AllowedMate -> if (move.byWhite) loc("Beli dozvoljava mat.") else loc("Crni dozvoljava mat.")
}

/**
 * Traka `surface` preko cele sirine: „Prelomni potez", potez sa oznakom, recenica za
 * pocetnika i „Pogledaj na tabli". Gubitak u pionima cuje samo citac ekrana.
 */
@Composable
private fun TurningPointBand(move: AnalyzedMove, onOpen: (() -> Unit)?) {
    val loss = EvaluationLabel.loss(move.cpLoss)
    val sentence = explanation(move)
    val description = "${loc("Prelomni potez")}, ${move.moveClass.accessibilityName}, " +
        "${locMove(move.displayNotation)}, $loss. $sentence" + if (onOpen != null) " ${loc("Pogledaj na tabli")}" else ""
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DS.surface)
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                if (onOpen != null) {
                    role = Role.Button
                    onClick { onOpen(); true }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ReadableColumn {
            Column(
                modifier = Modifier.padding(vertical = DS.Space.l),
                verticalArrangement = Arrangement.spacedBy(DS.Space.xs)
            ) {
                Text(text = loc("Prelomni potez"), color = DS.inkMuted, style = Type.footnote)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
                ) {
                    Text(text = locMove(move.displayNotation), color = DS.ink, style = Type.screen)
                    MoveClassBadge(move.moveClass, style = Type.heading)
                }
                Text(text = sentence, color = DS.ink, style = Type.body)
                if (onOpen != null) Row(
                    modifier = Modifier.padding(top = DS.Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
                ) {
                    Text(
                        text = loc("Pogledaj na tabli"),
                        color = DS.accent,
                        style = Type.body,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    DSIcon("desno", size = 18.dp, tint = DS.accent)
                }
            }
        }
    }
}

// MARK: - Lista poteza
//
// Ista tabela kao u Igri (broj · beli · crni), ali u skrolu ekrana — svi redovi, bez
// unutrasnjeg skrola. Izabran je potez koji je korisnik vec otvorio u pregledu partije
// (isti `viewingMoveIndex` kao u Igri); tap otvara potez na tabli.

@Composable
private fun AnalysisMoveList(
    analysis: GameAnalysis,
    selectedMoveIndex: Int?,
    onSelectMove: ((Int) -> Unit)?
) {
    val classes = remember(analysis) { analysis.moves.associate { it.ply to it.moveClass } }
    val notations = remember(analysis) { analysis.moves.map { it.notation } }
    Column(modifier = Modifier.fillMaxWidth().padding(top = DS.Space.s)) {
        repeat((notations.size + 1) / 2) { row ->
            MoveTableRow(
                row = row,
                notations = notations,
                isSelected = { selectedMoveIndex == it + 1 },
                onSelectMove = onSelectMove,
                moveClass = { classes[it] },
                emphasizedPly = analysis.turningPoint?.ply
            )
        }
    }
}
