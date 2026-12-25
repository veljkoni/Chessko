package com.veljkoni.chessko.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.style.TextAlign
import com.veljkoni.chessko.logic.Loc
import com.veljkoni.chessko.logic.locF
import com.veljkoni.chessko.logic.puzzleTitleTheme
import com.veljkoni.chessko.ui.theme.ButtonShape
import com.veljkoni.chessko.ui.theme.dsPrimaryButtonColors
import coil.compose.AsyncImage
import com.veljkoni.chessko.R
import com.veljkoni.chessko.logic.EvaluationLabel
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.models.ChessPiece
import com.veljkoni.chessko.models.MoveClass
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.models.PieceType
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.DSRowDivider
import com.veljkoni.chessko.ui.theme.DialogShape
import com.veljkoni.chessko.ui.theme.LocalChesskoColors
import com.veljkoni.chessko.ui.theme.Type
import kotlin.math.abs

// Zajednicke komponente. Koriste ih Igra, Zadaci, koraci Puta, igra preko interneta i
// Analiza. iOS ima iste u `Chessko/Views/GameComponents.swift` — ista imena, iste
// vrednosti (dodir je ovde 48, tamo 44).
//
//  - `DSIcon`           ikona iz seta aplikacije (`ic_ui_*`)
//  - `DSScreenBar`      traka na vrhu ekrana
//  - `DSPlayerRow`      red igraca / protivnika
//  - `DSTurnHeader`     ko je na potezu, ispod table
//  - `MoveRibbon`       red poteza; cela lista je `MoveHistoryView` / `MoveListSheet`
//  - `GameActionBar`    Vrati · Predaj · Vise
//  - `PuzzleHeading` / `PuzzleStats` / `PuzzleButton`  naslov, red ishoda, tezina i rejting, dugme
//  - `MoveClassBadge`   oznaka klase poteza (★ ! ✓ ?! ? ??)
//  - `selectionTint`    accent 12 % (svetla) / 16 % (tamna) — tekuca vezba u lekciji
//  - dugmad i oblik dijaloga: `ui/theme/Components.kt`, dijalog: `DSDialogCard`

// ── Ikona ─────────────────────────────────────────────────────────────────────

private val dsIcons: Map<String, Int> = mapOf(
    "analiza" to R.drawable.ic_ui_analiza,
    "desno" to R.drawable.ic_ui_desno,
    "dole" to R.drawable.ic_ui_dole,
    "igra" to R.drawable.ic_ui_igra,
    "igra_fill" to R.drawable.ic_ui_igra_fill,
    "zatvori" to R.drawable.ic_ui_zatvori,
    "oko" to R.drawable.ic_ui_oko,
    "kalendar" to R.drawable.ic_ui_kalendar,
    "info" to R.drawable.ic_ui_info,
    "katanac" to R.drawable.ic_ui_katanac,
    "kvacica" to R.drawable.ic_ui_kvacica,
    "lekcija" to R.drawable.ic_ui_lekcija,
    "levo" to R.drawable.ic_ui_levo,
    "nasumicno" to R.drawable.ic_ui_nasumicno,
    "online" to R.drawable.ic_ui_online,
    "plus" to R.drawable.ic_ui_plus,
    "podeli" to R.drawable.ic_ui_podeli,
    "podesavanja" to R.drawable.ic_ui_podesavanja,
    "ponovo" to R.drawable.ic_ui_ponovo,
    "predaj" to R.drawable.ic_ui_predaj,
    "prijatelj" to R.drawable.ic_ui_prijatelj,
    "racunar" to R.drawable.ic_ui_racunar,
    "sat" to R.drawable.ic_ui_sat,
    "vezba" to R.drawable.ic_ui_vezba,
    "vise" to R.drawable.ic_ui_vise,
    "vrati" to R.drawable.ic_ui_vrati
)

/**
 * Ikona iz seta aplikacije, isto ime kao na iOS-u. Dekorativna je dok se ne zada
 * `contentDescription` — opis dobija samo ikona koja stoji sama. Ime van spiska pada
 * odmah, ne crta se praznina.
 */
@Composable
fun DSIcon(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null
) {
    Icon(
        painter = painterResource(dsIcons.getValue(name)),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size)
    )
}

/**
 * Tekuca vezba u lekciji (izabran potez u listi je `warning`, bez podloge): `accent`
 * 12 % (svetla) / 16 % (tamna) preko `surface` (spec § 2 „Izvedene boje" — nije nov
 * token). Tekst na njoj je `accent`.
 */
val selectionTint: Color
    @Composable get() = DS.accent.copy(alpha = if (LocalChesskoColors.current.isDark) 0.16f else 0.12f)

// ── Traka na vrhu ekrana ──────────────────────────────────────────────────────

/**
 * Traka na vrhu ekrana, 48: radnja levo, naslov, radnja desno. Dodir je 48, a ikona
 * stoji uz ivicu sadrzaja (`horizontalPadding`), pa se dugmad pomera za svoj prazan rub.
 */
@Composable
fun DSScreenBar(
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    horizontalPadding: Dp = 18.dp,
    leading: @Composable () -> Unit = {},
    title: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.offset(x = -DSBarIconInset).sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            contentAlignment = Alignment.Center
        ) { leading() }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { title() }
        Box(
            modifier = Modifier.offset(x = DSBarIconInset).sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            contentAlignment = Alignment.Center
        ) { trailing() }
    }
}

/** Prazan rub oko ikone 24 u dodiru 48. */
private val DSBarIconInset = 12.dp

/** Dugme u `DSScreenBar`: ikona stoji sama, pa ima opis. */
@Composable
fun DSBarButton(icon: String, contentDescription: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        DSIcon(icon, tint = DS.ink, contentDescription = contentDescription)
    }
}

// ── Red igraca ────────────────────────────────────────────────────────────────

/**
 * Status u redu igraca — koriste ga ekrani bez `DSTurnHeader`-a (korak Puta, igra
 * preko interneta).
 */
sealed interface PlayerCardStatus {
    /**
     * „Na potezu" i tacka `success`. `inCheck`: strana na potezu je u sahu →
     * „Na potezu · Šah" (sah u `danger`), deo labele reda za citac ekrana.
     */
    data class ToMove(val inCheck: Boolean = false) : PlayerCardStatus
    /** Racunar razmislja — tri tacke. */
    data object Thinking : PlayerCardStatus
    /** Kraj partije (mat, predaja, remi). */
    data class Result(val text: String) : PlayerCardStatus
}

/** Procena pozicije — logika i testovi: `EvaluationLabel` (`logic/LocalFormat.kt`). */
typealias Evaluation = EvaluationLabel

fun evaluationOf(score: Double, mateIn: Int?): Evaluation = EvaluationLabel.of(score, mateIn)

/** Uzete figure i materijalna prednost („+3") uz desnu ivicu reda. */
@Composable
private fun CapturedSummary(pieces: List<ChessPiece>, pieceStyle: PieceStyle, materialAdvantage: Int) {
    if (pieces.isEmpty()) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.xs)
    ) {
        CapturedPiecesView(pieces = pieces, pieceStyle = pieceStyle, modifier = Modifier.weight(1f, fill = false))
        if (materialAdvantage > 0) {
            Text(
                text = "+$materialAdvantage",
                color = DS.inkMuted,
                style = Type.caption,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

/**
 * Red igraca / protivnika: bez kartice. Krug 44 (skakac za racunar, kralj svoje boje
 * za ljude), ime, opcioni drugi red (nivo — ako ga nema, red se NE prikazuje), uzete
 * figure u redu imena, sat (`trailing`) i strelica kad se red tapa. Onaj ko je na
 * potezu ima `accent` prsten oko kruga.
 *
 * @param subtitleDescription isti red za citac ekrana kad kaze vise nego sto se vidi.
 */
@Composable
fun DSPlayerRow(
    color: PieceColor,
    name: String,
    pieceStyle: PieceStyle,
    modifier: Modifier = Modifier,
    isComputer: Boolean = false,
    subtitle: String? = null,
    subtitleDescription: String? = null,
    status: PlayerCardStatus? = null,
    isActive: Boolean = false,
    materialAdvantage: Int = 0,
    capturedPieces: List<ChessPiece> = emptyList(),
    showsChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            // Jedna labela za citac ekrana: ime, nivo, status (ukljucujuci „Šah").
            .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(DS.surface)
                .then(if (isActive) Modifier.border(2.dp, DS.accent, CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (isComputer) {
                DSIcon("igra_fill", size = 32.dp, tint = DS.accent)
            } else {
                // UVEK kralj boje igraca — ne cita poziciju na tabli. Greska ucitavanja
                // se belezi umesto da prode tiho.
                val kingAsset = getAssetName(ChessPiece(PieceType.KING, color), pieceStyle)
                AsyncImage(
                    model = "file:///android_asset/pieces/$kingAsset.svg",
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                    onError = { state ->
                        Log.w("DSPlayerRow", "Avatar $kingAsset.svg nije ucitan", state.result.throwable)
                    }
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    color = DS.ink,
                    style = Type.section,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(DS.Space.s))
                // Ime ima prednost; figure dobijaju ostatak i stoje uz desnu ivicu.
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    CapturedSummary(capturedPieces, pieceStyle, materialAdvantage)
                }
            }
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    color = DS.inkMuted,
                    style = Type.footnote,
                    // Vrlo velik tekst sme u vise redova umesto da se sece.
                    maxLines = if (LocalDensity.current.fontScale > 1.3f) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (subtitleDescription != null) {
                        Modifier.semantics { contentDescription = subtitleDescription }
                    } else Modifier
                )
            }
            when (status) {
                is PlayerCardStatus.ToMove -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(DS.success))
                    Text(text = loc("Na potezu"), color = DS.ink, style = Type.footnote, fontWeight = FontWeight.Medium)
                    if (status.inCheck) {
                        Text(text = "· " + loc("Šah"), color = DS.danger, style = Type.footnote, fontWeight = FontWeight.SemiBold)
                    }
                }
                PlayerCardStatus.Thinking -> Box(
                    modifier = Modifier
                        .padding(vertical = 6.dp)
                        .semantics { contentDescription = loc("Računar razmišlja") }
                ) { ThinkingDots() }
                is PlayerCardStatus.Result -> Text(text = status.text, color = DS.ink, style = Type.body)
                null -> Unit
            }
        }

        trailing?.invoke()

        if (showsChevron) {
            DSIcon("dole", size = 20.dp, tint = DS.inkMuted)
        }
    }
}

// ── Ko je na potezu ───────────────────────────────────────────────────────────

/**
 * Naslov ispod table: ko je na potezu (ili ishod, ili „Potez N od M" u pregledu) i
 * ispod njega poslednji potez. Desno su podaci igraca na dnu table: procena u redu
 * naslova, uzete figure u drugom redu. Drugi red zauzima mesto i dok je prazan, da se
 * ekran ne pomera na prvom potezu.
 *
 * @param large panel na tabletu: veci naslov.
 */
@Composable
fun DSTurnHeader(
    title: String,
    pieceStyle: PieceStyle,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    inCheck: Boolean = false,
    isThinking: Boolean = false,
    large: Boolean = false,
    capturedPieces: List<ChessPiece> = emptyList(),
    materialAdvantage: Int = 0,
    evaluation: Evaluation? = null
) {
    val danger = DS.danger
    val check = loc("Šah")
    val text = buildAnnotatedString {
        append(title)
        if (inCheck) withStyle(SpanStyle(color = danger)) { append(" · $check") }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { heading() },
        verticalArrangement = Arrangement.spacedBy(if (large) 6.dp else 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
            ) {
                Text(
                    text = text,
                    color = DS.ink,
                    style = if (large) Type.screen else Type.section,
                    modifier = Modifier.weight(1f, fill = false)
                )
                // Dekorativno: naslov vec kaze da racunar razmislja.
                if (isThinking) ThinkingDots()
            }
            if (evaluation != null) {
                Spacer(modifier = Modifier.width(DS.Space.s))
                EvaluationChip(evaluation)
            }
        }
        Row(
            // Figure (20) su vise od reda teksta: bez ovoga bi prva uzeta pomerila ekran.
            modifier = Modifier.heightIn(min = CapturedPieceSize),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = subtitle,
                color = DS.inkMuted,
                style = if (large) Type.body else Type.footnote,
                maxLines = if (LocalDensity.current.fontScale > 1.3f) 3 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(DS.Space.s))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                CapturedSummary(capturedPieces, pieceStyle, materialAdvantage)
            }
        }
    }
}

// ── Red poteza ────────────────────────────────────────────────────────────────

/**
 * Jedan red poteza ispod naslova: strelice za pregled i poslednja tri poteza (koliko
 * stane). Strelice prate istoriju partije, ne spisak notacija; dodir na poteze otvara
 * celu listu. iOS: `MoveRibbon` u `Chessko/Views/GameComponents.swift`.
 *
 * @param selectedMoveIndex broj odigranih poluteza u pregledu; `null` = ziva partija.
 */
@Composable
fun MoveRibbon(
    notations: List<String>,
    selectedMoveIndex: Int?,
    canStepBackward: Boolean,
    canStepForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onOpenList: () -> Unit,
    modifier: Modifier = Modifier
) {
    val current = selectedMoveIndex ?: notations.size
    val listName = loc("Potezi")
    // `null`: pozicija nije pocetna, a njen potez nije na spisku (delimicne notacije).
    val currentLabel = when {
        notations.isEmpty() -> loc("Potezi će se pojaviti ovde")
        !canStepBackward -> loc("Početna pozicija")
        current !in 1..notations.size -> null
        else -> {
            val ply = current - 1
            "${ply / 2 + 1}${if (ply % 2 == 0) "." else "…"} ${notations[ply]}"
        }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        DSRowDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DS.Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepButton(loc("Prethodni"), canStepBackward, onBack) {
                DSIcon("levo", size = 20.dp, tint = DS.inkMuted)
            }
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(enabled = notations.isNotEmpty(), role = Role.Button, onClick = onOpenList)
                    .clearAndSetSemantics {
                        contentDescription = listOfNotNull(listName, currentLabel).joinToString(", ")
                        if (notations.isNotEmpty()) role = Role.Button
                    }
                    .padding(horizontal = DS.Space.s),
                contentAlignment = Alignment.Center
            ) {
                if (notations.isEmpty()) {
                    Text(
                        text = loc("Potezi će se pojaviti ovde"),
                        color = DS.inkMuted,
                        style = Type.moves,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    RibbonMoves(notations, current, maxWidth)
                }
            }
            StepButton(loc("Sledeći"), canStepForward, onForward) {
                DSIcon("desno", size = 20.dp, tint = DS.inkMuted)
            }
        }
        DSRowDivider()
    }
}

/** Najmanji razmak izmedju dva poteza u redu. */
private val RibbonGap = 14.dp

/** Najvise tri poteza do izabranog (na pocetku partije prva tri); manje ako ne staje. */
@Composable
private fun RibbonMoves(notations: List<String>, current: Int, available: Dp) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val ink = DS.ink
    val muted = DS.inkMuted
    val gold = DS.warning
    val rowCount = (notations.size + 1) / 2

    fun moveText(row: Int): AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(color = muted)) { append("${row + 1}") }
        for (ply in listOf(row * 2, row * 2 + 1).filter { it < notations.size }) {
            append(" ")
            val isCurrent = ply == current - 1
            withStyle(
                SpanStyle(
                    color = if (isCurrent) gold else ink,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                )
            ) { append(notations[ply]) }
        }
    }

    fun rows(count: Int): List<AnnotatedString> {
        val currentRow = maxOf(0, current - 1) / 2
        val last = minOf(rowCount - 1, maxOf(currentRow, count - 1))
        return (maxOf(0, last - count + 1)..last).map(::moveText)
    }

    val visible = listOf(3, 2).map(::rows).firstOrNull { texts ->
        val width = texts.sumOf { measurer.measure(it, Type.moves, maxLines = 1).size.width }
        with(density) { width.toDp() } + RibbonGap * (texts.size - 1) <= available
    } ?: rows(1)

    Row(
        // Jedan ili dva poteza stoje blizu sredine, ne razvuceni do strelica.
        modifier = Modifier.widthIn(max = 110.dp * visible.size).fillMaxWidth(),
        horizontalArrangement = if (visible.size == 1) Arrangement.Center else Arrangement.SpaceBetween
    ) {
        visible.forEach { Text(text = it, style = Type.moves, maxLines = 1) }
    }
}

/** Dugme pregleda partije: ikona stoji sama, pa opis nosi dugme. Nedostupno: 38 %. */
@Composable
internal fun StepButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .semantics { contentDescription = label }
    ) { icon() }
}

/**
 * Cetiri radnje pregleda partije za ekran sa punom listom poteza (pejzaz, tablet):
 * pocetak, prethodni, sledeci, kraj.
 */
@Composable
fun MoveStepControls(
    canStepBackward: Boolean,
    canStepForward: Boolean,
    onStart: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.SpaceAround) {
        StepButton(loc("Početna pozicija"), canStepBackward, onStart) { MoveEdgeIcon(toEnd = false) }
        StepButton(loc("Prethodni"), canStepBackward, onBack) { DSIcon("levo", size = 20.dp, tint = DS.ink) }
        StepButton(loc("Sledeći"), canStepForward, onForward) { DSIcon("desno", size = 20.dp, tint = DS.ink) }
        StepButton(loc("Kraj"), canStepForward, onEnd) { MoveEdgeIcon(toEnd = true) }
    }
}

/** „Na pocetak" / „na kraj": strelica iz seta i linija uz nju (set nema taj crtez). */
@Composable
internal fun MoveEdgeIcon(toEnd: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((-3).dp)
    ) {
        val bar: @Composable () -> Unit = {
            Box(modifier = Modifier.size(width = 1.5.dp, height = 12.dp).background(DS.ink, CircleShape))
        }
        if (!toEnd) bar()
        DSIcon(if (toEnd) "desno" else "levo", size = 20.dp, tint = DS.ink)
        if (toEnd) bar()
    }
}

@Composable
private fun EvaluationChip(evaluation: Evaluation) {
    // Zlatna oznaka mata ostaje fiksna (§ 0) — i njena podloga mora biti fiksna:
    // `#FFD700` je na `DS.fill` svetle teme nevidljiv (1,16:1). Isto na iOS-u.
    val mateBadgeBackground = Color(0xFF1E293B)
    val mateBadgeBorder = Color.White.copy(alpha = 0.18f)
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (evaluation.isMate) mateBadgeBackground else DS.fill)
            .border(1.dp, if (evaluation.isMate) mateBadgeBorder else DS.line, shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = evaluation.text,
            color = if (evaluation.isMate) Color(0xFFFFD700) else DS.ink,
            style = Type.caption,
            fontWeight = FontWeight.Bold
        )
    }
}

// ── Zadaci i koraci ──────────────────────────────────────────────────────────

/** Ikona ishoda iz nacrtanog seta (uputstvo je bez nje) i njena boja. iOS `DSInstructionTone`. */
enum class InstructionTone(val icon: String?) {
    HINT(null),
    WRONG("zatvori"),
    SOLVED("kvacica"),
    SOLUTION("oko");

    val tint: Color
        @Composable get() = when (this) {
            HINT -> DS.inkMuted
            WRONG -> DS.danger
            SOLVED -> DS.success
            SOLUTION -> DS.warning
        }
}

/** Red ispod naslova zadatka: ko je na potezu, ili ishod. */
data class PuzzleStatus(val text: String, val tone: InstructionTone = InstructionTone.HINT)

/**
 * Teme koje mogu u naslov: matovi i motivi. Faza partije, duzina i ocena pozicije
 * („Kratko", „Prednost") ne kazu sta se trazi, pa ne ulaze.
 */
private val puzzleTitleThemes = setOf(
    "mateIn1", "mateIn2", "mateIn3", "mateIn4", "mateIn5", "mate", "fork", "pin", "skewer",
    "sacrifice", "discoveredAttack", "deflection", "defensiveMove", "queensideAttack", "kingsideAttack"
)

/** Naslov zadatka po njegovim temama (spec, ekran 2). */
fun puzzleTitle(themes: List<String>): String = when (puzzleTitleTheme(themes, puzzleTitleThemes)) {
    "mateIn1" -> loc("Mat u jednom potezu")
    "mateIn2" -> loc("Mat u dva poteza")
    "mateIn3" -> loc("Mat u tri poteza")
    "mateIn4" -> loc("Mat u četiri poteza")
    "mateIn5" -> loc("Mat u pet poteza")
    "mate" -> loc("Mat")
    "fork" -> loc("Viljuška")
    "pin" -> loc("Vezivanje")
    "skewer" -> loc("Probod")
    "sacrifice" -> loc("Žrtva")
    "discoveredAttack" -> loc("Otkriveni napad")
    "deflection" -> loc("Odvlačenje")
    "defensiveMove" -> loc("Odbrana")
    "queensideAttack" -> loc("Napad na damu")
    "kingsideAttack" -> loc("Napad na kralja")
    else -> loc("Pronađi najbolji potez")
}

/**
 * Naslov (serif 33) i red ispod njega. `reserved` su svi redovi koje ekran moze da
 * pokaze: crtaju se nevidljivo, pa visina (i tabla) ostaje ista kad se ishod promeni.
 */
@Composable
fun PuzzleHeading(
    title: String,
    status: PuzzleStatus,
    reserved: List<PuzzleStatus>,
    modifier: Modifier = Modifier,
    /** Uska kolona (pejzaz na telefonu) daje naslovu dva reda. */
    titleLines: Int = 1
) {
    val enlarged = LocalDensity.current.fontScale > 1f
    val titleStyle = Type.screen
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        BasicText(
            text = title,
            style = titleStyle.copy(color = DS.ink),
            // Duzi naslov se pri obicnoj velicini sabija, da tabla ne skace od zadatka do zadatka.
            maxLines = if (enlarged) Int.MAX_VALUE else titleLines,
            overflow = TextOverflow.Ellipsis,
            autoSize = if (enlarged) null else TextAutoSize.StepBased(
                minFontSize = titleStyle.fontSize * 0.7f, maxFontSize = titleStyle.fontSize
            ),
            modifier = Modifier.semantics { heading() }
        )
        Box {
            for (line in reserved) {
                PuzzleStatusLine(line, Modifier.alpha(0f).clearAndSetSemantics {})
            }
            PuzzleStatusLine(status)
        }
    }
}

@Composable
private fun PuzzleStatusLine(status: PuzzleStatus, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        status.tone.icon?.let { DSIcon(it, size = 16.dp, tint = status.tone.tint) }
        Text(
            text = status.text,
            color = if (status.tone == InstructionTone.HINT) DS.inkMuted else DS.ink,
            style = Type.footnote
        )
    }
}

/** Tezina zadatka i rejting igraca: dva velika broja sa natpisom. */
@Composable
fun PuzzleStats(rating: Int, difficulty: String, playerRating: Int, modifier: Modifier = Modifier) {
    val locale = localeForDateFormatting(Loc.getLanguage())
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DS.Space.m)) {
        PuzzleStat(rating, locF("Težina, %s", difficulty.lowercase(locale)), Modifier.weight(1f))
        PuzzleStat(playerRating, loc("Tvoj rejting"), Modifier.weight(1f))
    }
}

@Composable
private fun PuzzleStat(number: Int, label: String, modifier: Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        // `toString()`, ne lokalni format: „1503", ne „1.503".
        Text(text = number.toString(), color = DS.ink, style = Type.number)
        Text(text = label, color = DS.inkMuted, style = Type.footnote)
    }
}

/** Kapsula sa ikonom i tekstom ispod table: primarna `accent`, sporedna `surface`. */
@Composable
fun PuzzleButton(
    icon: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        colors = if (primary) dsPrimaryButtonColors() else ButtonDefaults.buttonColors(
            containerColor = DS.surface,
            contentColor = DS.ink,
            disabledContainerColor = DS.surface,
            disabledContentColor = DS.ink
        ),
        modifier = modifier.heightIn(min = 48.dp).alpha(if (enabled) 1f else 0.38f)
    ) {
        // Dekorativna — tekst pored kaze isto.
        DSIcon(icon, size = 20.dp)
        Spacer(modifier = Modifier.width(DS.Space.s))
        Text(text = label, style = Type.body, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

// ── Akciona traka ─────────────────────────────────────────────────────────────

/**
 * Dugme sa podlogom (`fill`) i ikonom ispred teksta — ekrani igre preko interneta.
 * Nedostupno dugme ostaje na mestu sa 38 % providnosti.
 */
@Composable
fun ActionBarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = DS.ink,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.38f)
            // Najmanja visina, ne fiksna (veci font / hindi ne sme da se sece).
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(DS.Radius.m))
            .background(DS.fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // Dekorativna: labela odmah pored nosi ime radnje.
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                color = tint,
                style = Type.body,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Stavka menija „Više"; `icon` je ime iz `DSIcon`. */
data class MoreMenuItem(
    val label: String,
    val icon: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/**
 * Akcije ispod table: Vrati · Predaj · Više, bez podloga, ikona 24 iznad natpisa.
 * Nedostupna radnja ostaje na mestu sa 38 % providnosti. Sadrzaj menija „Više" daje
 * ekran (Igra: Podeli, Nova partija, Analiza).
 */
@Composable
fun GameActionBar(
    canUndo: Boolean,
    canResign: Boolean,
    onUndo: () -> Unit,
    onResign: () -> Unit,
    moreItems: List<MoreMenuItem>,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        GameAction("vrati", loc("Vrati"), onUndo, Modifier.weight(1f), enabled = canUndo)
        GameAction("predaj", loc("Predaj"), onResign, Modifier.weight(1f), enabled = canResign)
        Box(modifier = Modifier.weight(1f)) {
            GameAction("vise", loc("Više"), { menuOpen = true }, Modifier.fillMaxWidth())
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = DS.surface,
                shape = DialogShape
            ) {
                moreItems.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(text = item.label, style = Type.body) },
                        leadingIcon = { DSIcon(item.icon) },
                        enabled = item.enabled,
                        onClick = {
                            menuOpen = false
                            item.onClick()
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = DS.ink,
                            leadingIconColor = DS.ink,
                            disabledTextColor = DS.ink.copy(alpha = 0.38f),
                            disabledLeadingIconColor = DS.ink.copy(alpha = 0.38f)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun GameAction(
    icon: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Column(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.38f)
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.xs, Alignment.CenterVertically)
    ) {
        // Dekorativna: natpis odmah ispod nosi ime radnje.
        DSIcon(icon, tint = DS.ink)
        Text(
            text = label,
            color = DS.ink,
            style = Type.caption,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ── Oznaka klase poteza ───────────────────────────────────────────────────────

/** Simbol klase (spec § 6): ★ ! ✓ ?! ? ?? */
val MoveClass.symbol: String
    get() = when (this) {
        MoveClass.BEST -> "★"
        MoveClass.EXCELLENT -> "!"
        MoveClass.GOOD -> "✓"
        MoveClass.INACCURACY -> "?!"
        MoveClass.MISTAKE -> "?"
        MoveClass.BLUNDER -> "??"
    }

/** Puna oznaka (najbolji, greska, promasaj) ili obris. */
val MoveClass.badgeFilled: Boolean
    get() = this == MoveClass.BEST || this == MoveClass.MISTAKE || this == MoveClass.BLUNDER

/**
 * Boja = porodica. `accent` se NE koristi za klasu: on znaci radnju, ne ocenu.
 * Izabran potez u istoj listi je podebljan i `warning`.
 */
val MoveClass.badgeColor: Color
    @Composable get() = when (this) {
        MoveClass.BEST, MoveClass.EXCELLENT -> DS.success
        MoveClass.GOOD -> DS.inkMuted
        MoveClass.INACCURACY, MoveClass.MISTAKE -> DS.warning
        MoveClass.BLUNDER -> DS.danger
    }

/** Naziv klase za citac ekrana („Promašaj, 2. g4"). */
val MoveClass.accessibilityName: String
    get() {
        val raw = when (this) {
            MoveClass.BEST -> loc("najbolji")
            MoveClass.EXCELLENT -> loc("odličan")
            MoveClass.GOOD -> loc("dobar")
            MoveClass.INACCURACY -> loc("netačnost")
            MoveClass.MISTAKE -> loc("greška")
            MoveClass.BLUNDER -> loc("promašaj")
        }
        return raw.replaceFirstChar { it.uppercase() }
    }

/**
 * Oznaka klase poteza (spec § 6): `Radius.s`, visina 22, `Type.caption` bold.
 * Puna: `surface` na boji klase (5,04 / 8,78 za `success`); obris: boja klase na
 * providnom. Upotreba u Analizi je Task 6.
 */
@Composable
fun MoveClassBadge(moveClass: MoveClass, modifier: Modifier = Modifier) {
    val color = moveClass.badgeColor
    val shape = RoundedCornerShape(DS.Radius.s)
    val name = moveClass.accessibilityName
    Box(
        modifier = modifier
            .heightIn(min = 22.dp)
            .widthIn(min = 22.dp)
            .clip(shape)
            .background(if (moveClass.badgeFilled) color else Color.Transparent)
            .then(if (moveClass.badgeFilled) Modifier else Modifier.border(1.dp, color, shape))
            .padding(horizontal = 5.dp)
            .clearAndSetSemantics { contentDescription = name },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = moveClass.symbol,
            color = if (moveClass.badgeFilled) DS.surface else color,
            style = Type.caption,
            fontWeight = FontWeight.Bold
        )
    }
}
