package com.veljkoni.chessko.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veljkoni.chessko.logic.HumanOpponent
import com.veljkoni.chessko.logic.AnalysisInput
import com.veljkoni.chessko.logic.ArchivedGame
import com.veljkoni.chessko.logic.ArchivedOpponent
import com.veljkoni.chessko.logic.ArchivedResult
import com.veljkoni.chessko.logic.GameArchive
import com.veljkoni.chessko.logic.GameReplay
import com.veljkoni.chessko.logic.Loc
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locPercent
import com.veljkoni.chessko.models.CurriculumStep
import com.veljkoni.chessko.models.MistakeTheme
import com.veljkoni.chessko.models.StepKind
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.DSRowDivider
import com.veljkoni.chessko.ui.theme.Type
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// MARK: - Moje greške
//
// Dva velika broja (za danas, nauceno), vezba, najcesci razlog gresaka i odigrane partije.
// Sve cita iz `GameArchive`. iOS: `Views/MistakesView.swift`. Vezba, analiza i zadaci na temu
// su odredista IZNAD ovog, pa sistemsko „nazad" vraca prvo ovde, pa na Zadatke.

@Composable
fun MistakesView(onClose: () -> Unit) {
    val context = LocalContext.current
    val archive = remember { GameArchive.getInstance(context) }
    var practicing by remember { mutableStateOf(false) }
    var analyzed by remember { mutableStateOf<AnalysisInput?>(null) }
    var themeStep by remember { mutableStateOf<CurriculumStep?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(DS.ground)) {
        AnalysisTitleBar(loc("Moje greške"), onClose)
        val snapshot = archive.snapshot
        if (snapshot.games.isEmpty() && snapshot.mistakes.isEmpty()) {
            Empty()
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = DS.Space.s, bottom = DS.Space.xl)
            ) {
                item { Centered { Numbers(archive) { practicing = true } } }
                archive.topTheme?.let { theme ->
                    item { ThemeBand(theme) { themeStep = theme.practiceStep } }
                }
                item {
                    Centered {
                        Text(
                            text = loc("Partije"),
                            color = DS.ink,
                            style = Type.section,
                            modifier = Modifier
                                .padding(top = 22.dp, bottom = DS.Space.xs)
                                .semantics { heading() }
                        )
                    }
                }
                items(snapshot.games, key = { it.id }) { game ->
                    GameRow(
                        game,
                        onOpen = {
                            analyzed = AnalysisInput(GameReplay.fromUci(game.moves), game.mine, game.id)
                        },
                        onDelete = { archive.delete(game.id) }
                    )
                }
            }
        }
    }

    if (practicing) {
        FullScreenDestination(onDismiss = { practicing = false }) {
            MistakePracticeView(onClose = { practicing = false })
        }
    }
    analyzed?.let { input ->
        FullScreenDestination(onDismiss = { analyzed = null }) {
            AnalysisView(input = input, onClose = { analyzed = null })
        }
    }
    themeStep?.let { step ->
        FullScreenDestination(onDismiss = { themeStep = null }) {
            StepPracticeView(step = step, onClose = { themeStep = null })
        }
    }
}

/** Citljiva kolona u sredini, margine 20. */
@Composable
private fun Centered(content: @Composable ColumnScope.() -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 20.dp),
            content = content
        )
    }
}

@Composable
private fun ColumnScope.Empty() {
    Column(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .weight(1f)
            .widthIn(max = 560.dp)
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.m)
    ) {
        Spacer(modifier = Modifier.weight(1f))
        DSIcon("analiza", size = 40.dp, tint = DS.inkMuted)
        Text(text = loc("Još nema partija"), color = DS.ink, style = Type.screen, textAlign = TextAlign.Center)
        Text(
            text = loc("Odigraj partiju i analiziraj je. Tvoje greške se zatim vraćaju kao zadaci, sve dok ih ne naučiš."),
            color = DS.inkMuted,
            style = Type.body,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.weight(2f))
    }
}

// MARK: - Brojevi i vezba

@Composable
private fun Numbers(archive: GameArchive, onPractice: () -> Unit) {
    val due = archive.due().size
    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.l)) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Number(due, loc("Za danas"), Modifier.weight(1f))
            VerticalDivider(color = DS.line)
            Number(archive.learnedCount, loc("Naučeno"), Modifier.weight(1f).padding(start = 20.dp))
        }
        if (due > 0) {
            PuzzleButton(
                icon = "vezba",
                label = loc("Vežbaj"),
                onClick = onPractice,
                primary = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                text = if (archive.snapshot.mistakes.isEmpty()) {
                    loc("Analiziraj partiju sa spiska, pa će tvoje greške doći ovde.")
                } else {
                    loc("Danas nema grešaka za vežbu.")
                },
                color = DS.inkMuted,
                style = Type.body
            )
        }
    }
}

@Composable
private fun Number(value: Int, label: String, modifier: Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(text = "$value", color = DS.ink, style = Type.serif(40.sp))
        Text(text = label, color = DS.inkMuted, style = Type.footnote)
    }
}

// MARK: - Najcesca greska

@Composable
private fun ThemeBand(theme: MistakeTheme, onOpen: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(top = 22.dp).background(DS.surface)) {
        Centered {
            Column(
                modifier = Modifier.padding(top = 18.dp, bottom = DS.Space.s),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(text = loc("Najčešća greška"), color = DS.inkMuted, style = Type.footnote)
                Text(text = theme.title, color = DS.ink, style = Type.screen)
                Row(
                    modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onOpen),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.xs)
                ) {
                    Text(
                        text = loc("Zadaci na tu temu"),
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

// MARK: - Partije

@Composable
private fun LazyItemScope.GameRow(game: ArchivedGame, onOpen: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val delete = loc("Obriši partiju")
    Box(modifier = Modifier.animateItem()) {
        Centered {
            // Meni je uz red, ne uz ivicu ekrana.
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .combinedClickable(
                            role = Role.Button,
                            onLongClickLabel = delete,
                            onLongClick = { menu = true },
                            onClick = onOpen
                        )
                        .semantics { customActions = listOf(CustomAccessibilityAction(delete) { onDelete(); true }) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.m)
                ) {
                    when (game.opponent) {
                        ArchivedOpponent.COMPUTER -> DSIcon("racunar", size = 22.dp, tint = DS.inkMuted)
                        ArchivedOpponent.FRIEND -> DSIcon("prijatelj", size = 22.dp, tint = DS.inkMuted)
                        ArchivedOpponent.ONLINE -> DSIcon("online", size = 22.dp, tint = DS.inkMuted)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = game.result.text, color = DS.ink, style = Type.body, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${game.person?.displayName ?: game.opponent.text} · ${gameDate(game.day)}",
                            color = DS.inkMuted,
                            style = Type.footnote
                        )
                    }
                    Text(
                        text = if (game.analyzed) game.accuracy?.let { locPercent(it) } ?: "" else loc("Analiziraj"),
                        color = if (game.analyzed) DS.ink else DS.accent,
                        style = Type.footnote,
                        textAlign = TextAlign.End
                    )
                    DSIcon("desno", size = 18.dp, tint = DS.inkMuted)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = DS.surface) {
                    DropdownMenuItem(
                        text = { Text(text = delete, color = DS.danger, style = Type.body) },
                        onClick = {
                            menu = false
                            onDelete()
                        }
                    )
                }
            }
            DSRowDivider()
        }
    }
}

private fun gameDate(day: String): String = runCatching {
    val locale = localeForDateFormatting(Loc.getLanguage())
    LocalDate.parse(day).format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale))
}.getOrDefault(day)

// MARK: - Tekstovi

private val MistakeTheme.title: String
    get() = when (this) {
        MistakeTheme.HANGING -> loc("Figure bez odbrane")
        MistakeTheme.FORK -> loc("Viljuške")
        MistakeTheme.CAPTURE -> loc("Propuštena figura")
        MistakeTheme.MATE -> loc("Mat")
        MistakeTheme.OTHER -> ""
    }

/** Pet zadataka iz baze na istu temu, po rejtingu igraca. */
private val MistakeTheme.practiceStep: CurriculumStep
    get() = CurriculumStep(
        id = CurriculumStep.THEME_PREFIX + rawValue,
        kind = StepKind.Practice(
            themes = when (this) {
                MistakeTheme.FORK -> listOf("fork")
                MistakeTheme.MATE -> listOf("mateIn1", "mateIn2")
                else -> listOf("hangingPiece")
            },
            count = 5,
            ratingRange = 600..2200
        )
    )

private val ArchivedOpponent.text: String
    get() = when (this) {
        ArchivedOpponent.COMPUTER -> HumanOpponent.COMPUTER_NAME
        ArchivedOpponent.FRIEND -> loc("Igra u dvoje")
        ArchivedOpponent.ONLINE -> loc("Prijatelj")
    }

private val ArchivedResult.text: String
    get() = when (this) {
        ArchivedResult.WIN -> loc("Pobeda")
        ArchivedResult.LOSS -> loc("Poraz")
        ArchivedResult.DRAW -> loc("Nerešeno")
        ArchivedResult.WHITE_WON -> loc("Pobeda belog")
        ArchivedResult.BLACK_WON -> loc("Pobeda crnog")
    }
