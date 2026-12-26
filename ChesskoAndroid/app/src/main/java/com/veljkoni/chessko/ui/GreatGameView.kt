package com.veljkoni.chessko.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.logic.GreatGameLibrary
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locF
import com.veljkoni.chessko.logic.locMove
import com.veljkoni.chessko.models.GreatGame
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.viewmodels.GreatGamePhase
import com.veljkoni.chessko.viewmodels.GreatGameViewModel
import kotlin.math.roundToInt

// MARK: - Jedna poznata partija
//
// Isti raspored od price do pregleda: naslov, tabla, tekst, dugmad na dnu. Tabla se ne pomera
// izmedju faza. iOS: `Views/GreatGameView.swift`.

@Composable
fun GreatGameView(
    game: GreatGame,
    onOpen: (GreatGame) -> Unit = {},
    /** Iz koraka Puta: poziva se jednom, kad je partija odigrana do kraja. */
    onFinished: (() -> Unit)? = null,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val library = remember { GreatGameLibrary.getInstance(context) }
    val viewModel = remember {
        GreatGameViewModel(context.applicationContext as Application, game, library.text(game))
    }
    DisposableEffect(Unit) { onDispose { viewModel.close() } }
    LaunchedEffect(viewModel.phase) { if (viewModel.phase == GreatGamePhase.FINISHED) onFinished?.invoke() }
    val isStep = onFinished != null

    Column(modifier = Modifier.fillMaxSize().background(DS.ground)) {
        AnalysisTitleBar(
            if (viewModel.phase == GreatGamePhase.INTRO) loc("Poznate partije") else viewModel.text.title, onClose
        )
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
                    GameBoard(viewModel, fullBleed = false, Modifier.padding(vertical = DS.Space.l).size(side))
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .widthIn(max = TabletPanelWidth)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = DS.Space.l),
                        verticalArrangement = Arrangement.spacedBy(DS.Space.l)
                    ) {
                        Heading(viewModel)
                        Message(viewModel)
                        Actions(viewModel, library, isStep, onOpen, onClose)
                    }
                }
            } else {
                // Iznad table naslov, ispod tekst u nekoliko redova i dugmad; ostatak uzima tabla.
                val width = maxWidth
                val height = maxHeight
                val reserve = if (isTablet) 330.dp else 296.dp
                val fit = minOf(boardSide(maxWidth, height, isTablet, isLandscape = false), height - reserve)
                    .coerceAtLeast(200.dp)
                // Tabla kojoj do pune sirine fali malo ide do ivica, a tekst se po potrebi skroluje.
                val side = if (!isTablet && width - fit < 40.dp) width else fit
                val fullBleed = side >= maxWidth - 0.5.dp
                val margin = if (isTablet) 0.dp else 20.dp
                val actions: @Composable () -> Unit = { Actions(viewModel, library, isStep, onOpen, onClose) }
                Column(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier.width(if (isTablet) side else width).padding(bottom = DS.Space.m),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Heading(viewModel, Modifier.padding(horizontal = margin))
                            GameBoard(viewModel, fullBleed, Modifier.padding(vertical = 14.dp).size(side))
                            Message(viewModel, Modifier.padding(horizontal = margin))
                            if (isTablet) Box(Modifier.padding(top = DS.Space.xl)) { actions() }
                        }
                    }
                    // Telefon: dugmad su van skrola, pa se „Pocni" vidi i uz dug ili uvecan tekst.
                    if (!isTablet) Box(Modifier.padding(horizontal = margin, vertical = DS.Space.s)) { actions() }
                }
            }
        }
    }
}

@Composable
private fun GameBoard(viewModel: GreatGameViewModel, fullBleed: Boolean, modifier: Modifier) = Box(modifier) {
    AnalysisBoard(
        state = viewModel.state,
        isFlipped = viewModel.isFlipped,
        lastMove = viewModel.lastMove,
        selected = viewModel.selected,
        legalMoves = viewModel.legalMoves,
        fullBleed = fullBleed,
        onTap = viewModel::tap,
        modifier = Modifier.fillMaxSize()
    )
    // Pre pocetka tabla je korica: zatamnjena, sa dugmetom. Dodir bilo gde na njoj pokrece partiju.
    // Citacu ekrana isto nudi dugme „Pocni".
    if (viewModel.phase == GreatGamePhase.INTRO) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable { viewModel.begin() }
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(76.dp).clip(CircleShape).background(DS.accent), contentAlignment = Alignment.Center) {
                DSIcon("pusti", size = 34.dp, tint = DS.onAccent)
            }
        }
    }
}

// MARK: - Naslov

@Composable
private fun Heading(viewModel: GreatGameViewModel, modifier: Modifier = Modifier) {
    val text = viewModel.text
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = 66.dp),
        verticalArrangement = Arrangement.spacedBy(DS.Space.s, Alignment.Bottom)
    ) {
        when (viewModel.phase) {
            GreatGamePhase.INTRO -> {
                Title(text.title, Type.screen)
                Text(
                    text = "${text.white} – ${text.black} · ${text.place}, ${viewModel.game.year}",
                    color = DS.inkMuted, style = Type.footnote
                )
            }
            GreatGamePhase.REVIEW -> {
                Title("${text.white} – ${text.black}", Type.title)
                Text(text = "${text.place}, ${viewModel.game.year}", color = DS.inkMuted, style = Type.footnote)
            }
            GreatGamePhase.FINISHED -> {
                Progress(viewModel)
                Title(locF("Pogođeno iz prve: %d od %d", viewModel.hits, viewModel.total), Type.title)
            }
            GreatGamePhase.PLAYING -> {
                Progress(viewModel)
                Title(loc("Gledaj partiju"), Type.title)
            }
            else -> {
                Progress(viewModel)
                Title(locF("Šta bi odigrao %s?", text.master), Type.title)
            }
        }
    }
}

@Composable
private fun Title(text: String, style: TextStyle) =
    Text(text = text, color = DS.ink, style = style, modifier = Modifier.semantics { heading() })

/** Jedna crtica po pitanju: zelena iz prve, zlatna uz pomoc, plava tekuca. */
@Composable
private fun Progress(viewModel: GreatGameViewModel) {
    val label = locF("Pitanje %d od %d", minOf(viewModel.index + 1, viewModel.total), viewModel.total)
    Row(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        repeat(viewModel.total) { i ->
            val color = when (viewModel.marks.getOrNull(i)) {
                true -> DS.success
                false -> DS.warning
                null -> if (i == viewModel.index) DS.accent else DS.line
            }
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(color))
        }
    }
}

// MARK: - Tekst ispod table

@Composable
private fun Message(viewModel: GreatGameViewModel, modifier: Modifier = Modifier) {
    val phase = viewModel.phase
    val move = locMove(viewModel.notation)
    val side = if (viewModel.isFlipped) loc("Igraš crnim figurama.") else loc("Igraš belim figurama.")
    val status = when (phase) {
        GreatGamePhase.INTRO ->
            PuzzleStatus("$side ${loc("Partija se igra sama. Kad tabla stane, odigraj potez umesto majstora.")}")
        GreatGamePhase.ASKING ->
            PuzzleStatus(if (viewModel.hinted) loc("Igra označena figura.") else loc("Ti si na potezu"))
        GreatGamePhase.WRONG -> PuzzleStatus(loc("Pogrešno. Pokušaj ponovo."), InstructionTone.WRONG)
        GreatGamePhase.SOLVED -> PuzzleStatus(
            if (viewModel.foundAlternative) locF("I to je dobar potez. U partiji je odigrano %s.", move)
            else locF("Tačno: %s.", move),
            InstructionTone.SOLVED
        )
        GreatGamePhase.SHOWN -> PuzzleStatus(locF("U partiji je odigrano %s.", move))
        else -> null
    }
    val body = when (phase) {
        GreatGamePhase.INTRO -> viewModel.text.story
        GreatGamePhase.SOLVED, GreatGamePhase.SHOWN -> viewModel.note
        GreatGamePhase.FINISHED -> viewModel.text.ending
        GreatGamePhase.REVIEW -> viewModel.reviewNote
        GreatGamePhase.PLAYING -> viewModel.moveLabel
        GreatGamePhase.ASKING ->
            if (viewModel.hinted) null
            else side + (viewModel.moveLabel?.let { "\n" + locF("Poslednji potez: %s", it) } ?: "")
        else -> null
    }
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = 88.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (status != null) {
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                status.tone.icon?.let { DSIcon(it, size = 16.dp, tint = status.tone.tint) }
                Text(text = status.text, color = DS.ink, style = Type.body, fontWeight = FontWeight.SemiBold)
            }
        }
        if (body != null) {
            val waiting = phase == GreatGamePhase.PLAYING || phase == GreatGamePhase.ASKING
            Text(text = body, color = if (waiting) DS.inkMuted else DS.ink, style = Type.body)
        }
    }
}

// MARK: - Dugmad

@Composable
private fun Actions(
    viewModel: GreatGameViewModel,
    library: GreatGameLibrary,
    isStep: Boolean,
    onOpen: (GreatGame) -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
        when (viewModel.phase) {
            GreatGamePhase.INTRO -> {
                Wide("pusti", loc("Počni"), primary = true) { viewModel.begin() }
                if (!isStep && viewModel.game.id in library.best) ReviewButton(viewModel)
            }
            GreatGamePhase.PLAYING -> Wide("desno", loc("Preskoči")) { viewModel.skip() }
            GreatGamePhase.ASKING, GreatGamePhase.CHECKING, GreatGamePhase.WRONG -> Wide(
                if (viewModel.hinted) "oko" else "savet",
                if (viewModel.hinted) loc("Prikaži potez") else loc("Pokaži figuru"),
                enabled = viewModel.canMove
            ) { viewModel.help() }
            GreatGamePhase.SOLVED, GreatGamePhase.SHOWN -> Wide("desno", loc("Dalje"), primary = true) { viewModel.next() }
            GreatGamePhase.FINISHED -> {
                val next = library.next(viewModel.game)
                if (isStep) Wide("put", loc("Nazad na Put"), primary = true, onClick = onClose)
                else if (next != null) Wide("desno", loc("Sledeća partija"), primary = true) { onOpen(next) }
                else Wide("kvacica", loc("Zatvori"), primary = true, onClick = onClose)
                ReviewButton(viewModel)
            }
            GreatGamePhase.REVIEW -> ReviewBar(viewModel)
        }
    }
}

@Composable
private fun ReviewButton(viewModel: GreatGameViewModel) =
    Wide("oko", loc("Pregledaj partiju")) { viewModel.review() }

@Composable
private fun Wide(icon: String, label: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    PuzzleButton(
        icon = icon, label = label, onClick = onClick, primary = primary, enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    )

/** Klizac kroz celu partiju i strelice za potez po potez. */
@Composable
private fun ReviewBar(viewModel: GreatGameViewModel) {
    val label = viewModel.moveLabel ?: loc("Početna pozicija")
    val sliderLabel = loc("Potezi")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Arrow("levo", loc("Prethodni"), viewModel.ply > 0) { viewModel.show(viewModel.ply - 1) }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(text = label, color = DS.ink, style = Type.section)
        }
        Arrow("desno", loc("Sledeći"), viewModel.ply < viewModel.length) { viewModel.show(viewModel.ply + 1) }
    }
    Slider(
        value = viewModel.ply.toFloat(),
        onValueChange = { viewModel.show(it.roundToInt()) },
        valueRange = 0f..viewModel.length.toFloat(),
        colors = SliderDefaults.colors(
            thumbColor = DS.accent, activeTrackColor = DS.accent, inactiveTrackColor = DS.fill
        ),
        modifier = Modifier.semantics {
            contentDescription = sliderLabel
            stateDescription = label
        }
    )
}

@Composable
private fun Arrow(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(CircleShape)
            .background(DS.surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { DSIcon(icon, tint = DS.accent) }
}
