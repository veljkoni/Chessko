package com.veljkoni.chessko.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.veljkoni.chessko.logic.HumanOpponent
import com.veljkoni.chessko.logic.*
import com.veljkoni.chessko.models.*
import com.veljkoni.chessko.ui.theme.*
import com.veljkoni.chessko.viewmodels.GameMode
import com.veljkoni.chessko.viewmodels.GameViewModel

// MARK: - Izbor protivnika
//
// Jedan ekran za sve partije protiv telefona: sest likova (`HumanOpponent`), racunar po
// nivoima, strana i „Igraj". iOS: `Views/OpponentPickerView.swift`, isti redosled i tekst.

/** Izbor koji se primenjuje tek na „Igraj". `side == null` je nasumicna strana. */
data class OpponentChoice(
    val person: HumanOpponent?,
    val difficulty: GameDifficulty,
    val level: StockfishLevel,
    val side: PieceColor?
)

@Composable
fun OpponentPickerView(viewModel: GameViewModel, onStart: (OpponentChoice) -> Unit, onClose: () -> Unit) {
    var choice by remember {
        mutableStateOf(
            OpponentChoice(
                viewModel.opponent, viewModel.difficulty, viewModel.stockfishLevel,
                if (viewModel.gameMode == GameMode.VS_COMPUTER) viewModel.playerColor else PieceColor.WHITE
            )
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(DS.ground)) {
        AnalysisTitleBar(loc("Izaberi protivnika"), onClose)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = DS.Space.l)
            ) {
                Text(
                    text = loc("Igraju kao ljudi: razmišljaju i greše u skladu sa svojim rejtingom."),
                    color = DS.inkMuted,
                    style = Type.body,
                    modifier = Modifier.padding(bottom = DS.Space.s)
                )
                HumanOpponent.entries.forEach { person ->
                    PickerRow(choice.person == person, onClick = { choice = choice.copy(person = person) }) {
                        OpponentAvatar(person.piece)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(text = person.displayName, color = DS.ink, style = Type.section)
                            Text(text = "${person.ratingText} · ${person.about}", color = DS.inkMuted, style = Type.footnote)
                        }
                    }
                }
                Text(
                    text = HumanOpponent.COMPUTER_NAME,
                    color = DS.ink,
                    style = Type.section,
                    modifier = Modifier.padding(top = DS.Space.xl, bottom = DS.Space.xs).semantics { heading() }
                )
                GameDifficulty.entries.forEach { item ->
                    PickerRow(
                        choice.person == null && choice.difficulty == item,
                        onClick = { choice = choice.copy(person = null, difficulty = item) }
                    ) {
                        Text(text = item.title, color = DS.ink, style = Type.body, modifier = Modifier.weight(1f))
                    }
                }
                if (choice.person == null && choice.difficulty == GameDifficulty.STOCKFISH) {
                    Column(modifier = Modifier.padding(start = 20.dp)) {
                        StockfishLevel.entries.forEach { level ->
                            PickerRow(choice.level == level, onClick = { choice = choice.copy(level = level) }) {
                                Text(text = loc(level.label), color = DS.ink, style = Type.body, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        DSRowDivider()
        Row(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = DS.Space.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
        ) {
            listOf(PieceColor.WHITE, null, PieceColor.BLACK).forEach { side ->
                SideButton(side, choice.side == side) { choice = choice.copy(side = side) }
            }
            PuzzleButton(
                icon = "igra_fill",
                label = loc("Igraj"),
                onClick = { onStart(choice) },
                primary = true,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PickerRow(isSelected: Boolean, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.RadioButton, onClick = onClick)
                .semantics(mergeDescendants = true) { selected = isSelected }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            content()
            if (isSelected) DSIcon("kvacica", size = 22.dp, tint = DS.accent)
        }
        DSRowDivider()
    }
}

@Composable
private fun SideButton(side: PieceColor?, isSelected: Boolean, onClick: () -> Unit) {
    val name = when (side) {
        PieceColor.WHITE -> loc("Beli")
        PieceColor.BLACK -> loc("Crni")
        null -> loc("Nasumično")
    }
    val label = loc("Izaberi stranu") + ", " + name
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label; selected = isSelected },
        contentAlignment = Alignment.Center
    ) {
        if (side != null) {
            OpponentAvatar(PieceType.KING, side, size = 48.dp)
        } else {
            Box(modifier = Modifier.fillMaxSize().background(DS.fill), contentAlignment = Alignment.Center) {
                DSIcon("nasumicno", tint = DS.ink)
            }
        }
        if (isSelected) Box(modifier = Modifier.fillMaxSize().border(3.dp, DS.accent, CircleShape))
    }
}

/** Lik je figura u krugu boje tamnog polja izabrane table, kao na Putu. */
@Composable
fun OpponentAvatar(piece: PieceType, color: PieceColor = PieceColor.WHITE, size: Dp = 44.dp) {
    val settings = SettingsManager.getInstance(LocalContext.current)
    val theme = BoardTheme.entries.find { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC
    val style = PieceStyle.entries.find { it.rawValue == settings.pieceStyle } ?: PieceStyle.defaultStyle
    AsyncImage(
        model = "file:///android_asset/pieces/${getAssetName(ChessPiece(piece, color), style)}.svg",
        contentDescription = null,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(theme.darkColor(LocalChesskoColors.current.isDark))
            .padding(size * 0.13f)
    )
}

// MARK: - Tekstovi likova

val HumanOpponent.displayName: String
    get() = when (this) {
        HumanOpponent.MILA -> loc("Mila")
        HumanOpponent.STOJAN -> loc("Stojan")
        HumanOpponent.VERA -> loc("Vera")
        HumanOpponent.LUKA -> loc("Luka")
        HumanOpponent.NINA -> loc("Nina")
        HumanOpponent.VIKTOR -> loc("Viktor")
    }

val HumanOpponent.ratingText: String
    get() = loc("oko %@").replace("%@", rating.toString())

val HumanOpponent.about: String
    get() = when (this) {
        HumanOpponent.MILA -> loc("Tek uči i često previdi figuru")
        HumanOpponent.STOJAN -> loc("Voli napad, ponekad prenagli")
        HumanOpponent.VERA -> loc("Rano rokira i čvrsto se brani")
        HumanOpponent.LUKA -> loc("Voli otvorene partije")
        HumanOpponent.NINA -> loc("Strpljiva, retko greši")
        HumanOpponent.VIKTOR -> loc("Napada i kažnjava greške")
    }

/** „Stojan razmišlja" ili „Chessko razmišlja". */
fun thinkingText(person: HumanOpponent?): String =
    loc("%@ razmišlja").replace("%@", person?.displayName ?: HumanOpponent.COMPUTER_NAME)
