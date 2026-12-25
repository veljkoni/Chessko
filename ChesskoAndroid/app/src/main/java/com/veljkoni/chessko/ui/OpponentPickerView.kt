package com.veljkoni.chessko.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.veljkoni.chessko.logic.*
import com.veljkoni.chessko.models.*
import com.veljkoni.chessko.ui.theme.*
import com.veljkoni.chessko.viewmodels.GameMode
import com.veljkoni.chessko.viewmodels.GameViewModel
import kotlin.math.roundToInt

// MARK: - Izbor protivnika
//
// Kartice umesto spiska: sest likova (`HumanOpponent`) i Chessko sa klizacem jacine, pa strana
// i „Igraj". Isti ekran otvaraju kartica protivnika, „Nova igra" i Podesavanja.
// iOS: `Views/OpponentPickerView.swift`, isti redosled i tekst.

/** Izbor koji se primenjuje tek na „Igraj". `side == null` je nasumicna strana. */
data class OpponentChoice(val person: HumanOpponent?, val strength: Int, val side: PieceColor?)

@Composable
fun OpponentPickerView(viewModel: GameViewModel, onStart: (OpponentChoice) -> Unit, onClose: () -> Unit) {
    var choice by remember {
        mutableStateOf(
            OpponentChoice(
                viewModel.opponent,
                ComputerStrength.index(viewModel.difficulty, viewModel.stockfishLevel),
                if (viewModel.gameMode == GameMode.VS_COMPUTER) viewModel.playerColor else PieceColor.WHITE
            )
        )
    }
    val isWide = isTabletWindow()
    val columns = when {
        isWide -> 3
        LocalDensity.current.fontScale > 1.4f -> 1
        else -> 2
    }
    val spacing = if (isWide) DS.Space.l else 10.dp

    Column(
        modifier = Modifier.fillMaxSize().background(DS.ground),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnalysisTitleBar(loc("Izaberi protivnika"), onClose)
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val area = maxHeight
            // Kartice rastu da popune prostor, da na visem ekranu ne ostane prazno dno.
            val rows = (HumanOpponent.entries.size + columns - 1) / columns
            val cardHeight = if (columns == 1) 0.dp
                else ((area - CHESSKO_CARD_HEIGHT - spacing * (rows + 1)) / rows).coerceIn(112.dp, if (isWide) 200.dp else 160.dp)
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(min = area)
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(horizontal = if (isWide) DS.Space.xl else DS.Space.l),
                    verticalArrangement = Arrangement.spacedBy(spacing, if (isWide) Alignment.CenterVertically else Alignment.Top)
                ) {
                    HumanOpponent.entries.chunked(columns).forEach { row ->
                        Row(
                            modifier = Modifier.height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(spacing)
                        ) {
                            row.forEach { person ->
                                PersonCard(
                                    person, choice.person == person, isWide,
                                    pieceSize = if (isWide) 84.dp else if (cardHeight > 134.dp) 60.dp else 46.dp,
                                    modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = cardHeight)
                                ) { choice = choice.copy(person = person) }
                            }
                        }
                    }
                    ChesskoCard(choice, isWide) { choice = it }
                }
            }
        }
        PickerFooter(choice, onSide = { choice = choice.copy(side = it) }, onStart = { onStart(choice) })
    }
}

private val CHESSKO_CARD_HEIGHT = 124.dp

@Composable
private fun PersonCard(
    person: HumanOpponent,
    isSelected: Boolean,
    isWide: Boolean,
    pieceSize: Dp,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .choiceCard(isSelected)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = isSelected }
            .padding(if (isWide) DS.Space.l else 13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(person.displayName, color = DS.ink, style = Type.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(person.ratingText, color = DS.warning, style = Type.footnote)
            }
            CardPiece(person.piece, pieceSize)
        }
        Text(person.about, color = DS.inkMuted, style = Type.footnote)
    }
}

/** Klizac i bira jacinu i prebacuje na Chesska. */
@Composable
private fun ChesskoCard(choice: OpponentChoice, isWide: Boolean, onChange: (OpponentChoice) -> Unit) {
    val isSelected = choice.person == null
    val current = ComputerStrength.all[choice.strength]
    val sliderLabel = loc("Jačina")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .choiceCard(isSelected)
            .clickable(role = Role.RadioButton) { onChange(choice.copy(person = null)) }
            .semantics { selected = isSelected }
            .padding(if (isWide) DS.Space.l else 13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DS.Space.m)) {
            Box(
                modifier = Modifier.size(46.dp).clip(CircleShape).background(DS.accent),
                contentAlignment = Alignment.Center
            ) { DSIcon("igra_fill", size = 32.dp, tint = DS.onAccent) }
            Column(modifier = Modifier.weight(1f)) {
                Text(HumanOpponent.COMPUTER_NAME, color = DS.ink, style = Type.section)
                Text(loc("Ti biraš jačinu"), color = DS.inkMuted, style = Type.footnote)
            }
            Text(current.text, color = DS.warning, style = Type.body, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = choice.strength.toFloat(),
            onValueChange = { onChange(choice.copy(person = null, strength = it.roundToInt())) },
            valueRange = 0f..ComputerStrength.all.lastIndex.toFloat(),
            steps = ComputerStrength.all.size - 2,
            colors = SliderDefaults.colors(
                thumbColor = DS.accent,
                activeTrackColor = DS.accent,
                activeTickColor = DS.onAccent,
                inactiveTrackColor = DS.fill,
                inactiveTickColor = DS.inkMuted
            ),
            modifier = Modifier.semantics {
                contentDescription = sliderLabel
                stateDescription = current.text
            }
        )
    }
}

@Composable
private fun PickerFooter(choice: OpponentChoice, onSide: (PieceColor?) -> Unit, onStart: () -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(horizontal = DS.Space.l)
            .padding(top = DS.Space.s, bottom = DS.Space.m)
    ) {
        Text(
            text = loc("Igraš kao"),
            color = DS.inkMuted,
            style = Type.footnote,
            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp).semantics { heading() }
        )
        Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DS.fill).padding(3.dp)) {
            listOf(PieceColor.WHITE, null, PieceColor.BLACK).forEach { side ->
                SideButton(side, choice.side == side, Modifier.weight(1f)) { onSide(side) }
            }
        }
        PuzzleButton(
            icon = "igra_fill",
            label = loc("Igraj"),
            onClick = onStart,
            primary = true,
            modifier = Modifier.fillMaxWidth().padding(top = DS.Space.m)
        )
    }
}

@Composable
private fun SideButton(side: PieceColor?, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = when (side) {
        PieceColor.WHITE -> loc("Beli")
        PieceColor.BLACK -> loc("Crni")
        null -> loc("Nasumično")
    }
    val label = loc("Izaberi stranu") + ", " + name
    val tint = if (isSelected) DS.ink else DS.inkMuted
    val shape = RoundedCornerShape(11.dp)
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .then(if (isSelected) Modifier.background(DS.ground).border(1.5.dp, DS.accent, shape) else Modifier)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label; selected = isSelected }
            .padding(horizontal = DS.Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
    ) {
        // Uz veci tekst na uzem ekranu ostaje samo rec, da se ne skracuje.
        if (LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale >= 330f) {
            if (side != null) PieceImage(PieceType.KING, side, Modifier.size(26.dp))
            else DSIcon("nasumicno", size = 20.dp, tint = tint)
        }
        Text(
            text = name,
            color = tint,
            style = Type.body,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// MARK: - Delovi (dele se sa `NewGameSheet`)

/** Kartica za izbor: izabrana ima ivicu i tintu u `accent`. */
@Composable
fun Modifier.choiceCard(isSelected: Boolean): Modifier {
    val shape = RoundedCornerShape(18.dp)
    return this
        .clip(shape)
        .background(DS.surface)
        .background(if (isSelected) DS.accent.copy(alpha = 0.12f) else Color.Transparent)
        .border(if (isSelected) 2.dp else 1.dp, if (isSelected) DS.accent else DS.line, shape)
}

/** Figura slobodno na kartici: bela na tamnoj, crna na svetloj, da se uvek vidi. */
@Composable
fun CardPiece(piece: PieceType, size: Dp) =
    PieceImage(
        piece, if (LocalChesskoColors.current.isDark) PieceColor.WHITE else PieceColor.BLACK, Modifier.size(size)
    )

@Composable
internal fun PieceImage(piece: PieceType, color: PieceColor, modifier: Modifier) {
    val settings = SettingsManager.getInstance(LocalContext.current)
    val style = PieceStyle.entries.find { it.rawValue == settings.pieceStyle } ?: PieceStyle.defaultStyle
    AsyncImage(
        model = "file:///android_asset/pieces/${getAssetName(ChessPiece(piece, color), style)}.svg",
        contentDescription = null,
        modifier = modifier
    )
}

/** Lik je figura u krugu. Boja je stalna: ranije je pratila temu table, pa je uz Ugalj bila siva. */
@Composable
fun OpponentAvatar(piece: PieceType, color: PieceColor = PieceColor.WHITE, size: Dp = 44.dp) =
    PieceImage(
        piece, color,
        Modifier.size(size).clip(CircleShape).background(Color(0xFF5A6C9A)).padding(size * 0.13f)
    )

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

/** „oko 1300" za lika ili Chesska, „Najjače" na kraju klizaca. */
val GameViewModel.opponentStrengthText: String
    get() = opponent?.ratingText
        ?: ComputerStrength.all[ComputerStrength.index(difficulty, stockfishLevel)].text

/** Ime i jacina u jednom redu, za Podesavanja: „Vera, oko 1300". */
val GameViewModel.opponentSummary: String
    get() = (opponent?.displayName ?: HumanOpponent.COMPUTER_NAME) + ", " + opponentStrengthText
