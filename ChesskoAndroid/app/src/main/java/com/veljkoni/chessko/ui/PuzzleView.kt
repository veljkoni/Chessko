package com.veljkoni.chessko.ui

import com.veljkoni.chessko.logic.BoardSizing
import com.veljkoni.chessko.logic.GameArchive
import com.veljkoni.chessko.logic.Loc
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.StatsManager
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.ui.theme.dsCard
import com.veljkoni.chessko.viewmodels.PuzzlePhase
import com.veljkoni.chessko.viewmodels.PuzzleViewModel
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.veljkoni.chessko.logic.showsNextDayButton
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Izgled „Vece" (spec, ekran 2): datum sa strelicama, naslov je tema zadatka, ko je
// na potezu, tabla od ivice do ivice, tezina i rejting, jedna radnja. „Pokušaj ponovo"
// je samo na ekranu greske pri ucitavanju (jedini izlaz iz tog stanja). iOS: isti
// raspored u `PuzzleView.swift` (tamo datum otvara i kalendar).
@Composable
fun PuzzleView(
    viewModel: PuzzleViewModel,
    modifier: Modifier = Modifier
) {
    // Ekran se ponovo prikazuje (povratak na tab, zatvaranje podesavanja), a
    // `PuzzleViewModel` prezivljava kroz `remember` u `MainActivity` — pa kes
    // napretka moze biti zastareo ako je u medjuvremenu pritisnuto „Resetuj
    // statistiku". Osvezava se SAMO kes, ne i zadatak: `loadDailyPuzzle()` bi
    // restartovao zadatak u toku, sto je vec jednom bio bug.
    LaunchedEffect(Unit) { viewModel.refreshPersistedProgress() }

    var showMistakes by remember { mutableStateOf(false) }
    if (showMistakes) {
        FullScreenDestination(onDismiss = { showMistakes = false }) {
            MistakesView(onClose = { showMistakes = false })
        }
    }
    var showGreatGames by remember { mutableStateOf(false) }
    if (showGreatGames) {
        FullScreenDestination(onDismiss = { showGreatGames = false }) {
            GreatGamesView(onClose = { showGreatGames = false })
        }
    }

    val busy = viewModel.phase == PuzzlePhase.LOADING || viewModel.phase == PuzzlePhase.NETWORK_ERROR

    val isTablet = isTabletWindow()
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight
        val screenWidth = maxWidth

        if (isLandscape) {
            // Tablet (spec § 13): tabla + panel 400 centrirani kao par, vrhovi
            // poravnati, umetak `Space.xl`; telefon: tabla po visini, panel do kraja.
            val side = puzzleBoardSide(maxWidth, maxHeight, isTablet, isLandscape = true)
            val inset = if (isTablet) DS.Space.xl else DS.Space.l
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = inset),
                horizontalArrangement = Arrangement.spacedBy(DS.Space.xl, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(vertical = inset)
                        .size(side),
                    contentAlignment = Alignment.Center
                ) {
                    if (busy) PuzzleLoadState(viewModel) else PuzzleBoard(viewModel, Modifier.fillMaxSize(), fullBleed = false)
                }
                Column(
                    modifier = (if (isTablet) Modifier.width(TabletPanelWidth) else Modifier.weight(1f))
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = inset),
                    verticalArrangement = Arrangement.spacedBy(DS.Space.l)
                ) {
                    PuzzleDateRow(viewModel)
                    if (!busy) {
                        PuzzleTitle(viewModel)
                        PuzzleNumbers(viewModel)
                        PuzzleActionsRow(viewModel)
                        LibraryRow({ showMistakes = true }, { showGreatGames = true })
                    }
                }
            }
        } else {
            // Od vrha: datum, naslov, tabla, tezina i rejting, dugme. Tabla se smanjuje
            // samo koliko mora da dugme stane bez skrolovanja (`BoardSizing.portrait`).
            val blockHeights = remember { mutableStateMapOf<String, Int>() }
            val measuredBlocks = with(LocalDensity.current) { blockHeights.values.sum().toDp() }
            fun Modifier.measured(block: String) = onSizeChanged { blockHeights[block] = it.height }

            val layout = BoardSizing.portrait(
                maxWidth.value, maxHeight.value, isTablet,
                regular = BoardSizing.PuzzleChrome.PUZZLE,
                tight = BoardSizing.PuzzleChrome.PUZZLE_TIGHT,
                measuredBlocks = measuredBlocks.value,
                enlargedText = LocalDensity.current.fontScale > 1f
            )
            val side = layout.side.dp
            val chrome = layout.chrome
            // Tablet: kolona siroka kao tabla (spec § 13).
            val columnWidth = if (isTablet) side else screenWidth
            val margin = if (isTablet) 0.dp else 20.dp
            val dateRow: @Composable () -> Unit = {
                Box(modifier = Modifier.padding(top = chrome.barTop.dp)) {
                    PuzzleDateRow(viewModel, Modifier.heightIn(min = chrome.bar.dp))
                }
            }

            if (busy) {
                // Stanje celog ekrana (ucitavanje / greska) — tu centriranje jeste
                // namera: nema sadrzaja koji bi se citao od vrha.
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(modifier = Modifier.width(columnWidth)) { dateRow() }
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) { PuzzleLoadState(viewModel) }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.width(columnWidth),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        dateRow()
                        Box(
                            modifier = Modifier
                                .padding(top = chrome.titleTop.dp, bottom = chrome.titleBottom.dp)
                                .padding(horizontal = margin)
                                .measured("title")
                        ) { PuzzleTitle(viewModel) }
                        PuzzleBoard(viewModel, Modifier.size(side), fullBleed = side >= screenWidth - 0.5.dp)
                        Box(
                            modifier = Modifier
                                .padding(top = chrome.statsTop.dp, bottom = chrome.statsBottom.dp)
                                .padding(horizontal = margin)
                                .measured("stats")
                        ) { PuzzleNumbers(viewModel) }
                        Box(
                            modifier = Modifier
                                .padding(top = chrome.actionsTop.dp)
                                .padding(horizontal = margin)
                                .measured("actions")
                        ) { PuzzleActionsRow(viewModel) }
                        Box(
                            modifier = Modifier
                                .padding(bottom = chrome.actionsBottom.dp)
                                .padding(horizontal = margin)
                                .measured("library")
                        ) { LibraryRow({ showMistakes = true }, { showGreatGames = true }) }
                    }
                }
            }
        }
    }
}

/** Dva ulaza jedan pored drugog: moje greske i poznate partije. Uz mnogo veci tekst jedan ispod drugog. */
@Composable
private fun LibraryRow(onMistakes: () -> Unit, onGreatGames: () -> Unit) {
    val context = LocalContext.current
    val due = remember { GameArchive.getInstance(context) }.due().size
    val mistakes: @Composable (Modifier) -> Unit = {
        LibraryButton(
            "vezba", loc("Moje greške"), if (due > 0) "$due" else null,
            if (due > 0) "${loc("Za danas")}: $due" else "", onMistakes, it
        )
    }
    val games: @Composable (Modifier) -> Unit = {
        LibraryButton("lekcija", loc("Poznate partije"), null, "", onGreatGames, it)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(top = DS.Space.s)) {
        if (maxWidth / LocalDensity.current.fontScale < 300.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                mistakes(Modifier.fillMaxWidth())
                games(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                mistakes(Modifier.weight(1f))
                games(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LibraryButton(
    icon: String, title: String, badge: String?, state: String, onClick: () -> Unit, modifier: Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .dsCard()
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = title
                stateDescription = state
                role = Role.Button
                onClick { onClick(); true }
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
    ) {
        DSIcon(icon, size = 20.dp, tint = DS.accent)
        Text(
            text = title,
            color = DS.ink,
            style = Type.body,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (badge != null) {
            Text(text = badge, color = DS.warning, style = Type.body, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Strana table — zajednicka funkcija `boardSide` (spec § 13). Telefon: portret
 * sirina, pejzaz visina − 2·`Space.l` (zateceno), do 560; tablet do 800.
 */
internal fun puzzleBoardSide(width: Dp, height: Dp, isTablet: Boolean, isLandscape: Boolean): Dp =
    boardSide(width, height, isTablet, isLandscape,
        phoneHeightReserve = if (isLandscape) DS.Space.l * 2 else 0.dp)

@Composable
private fun PuzzleBoard(viewModel: PuzzleViewModel, modifier: Modifier, fullBleed: Boolean) {
    val context = LocalContext.current
    val settings = remember { SettingsManager.getInstance(context) }
    val activeTheme = remember(settings.boardTheme) {
        BoardTheme.values().find { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC
    }
    val activeStyle = remember(settings.pieceStyle) {
        PieceStyle.values().find { it.rawValue == settings.pieceStyle } ?: PieceStyle.defaultStyle
    }
    BoardView(
        board = viewModel.gameState.board,
        isFlipped = viewModel.isFlipped,
        selectedPosition = viewModel.selectedPosition,
        legalMoves = viewModel.legalMovesForSelected,
        lastMove = viewModel.lastMove,
        gameStatus = viewModel.gameState.status,
        boardTheme = activeTheme,
        pieceStyle = activeStyle,
        showCoordinates = settings.showCoordinates,
        showLastMoveHighlight = settings.showLastMoveHighlight,
        showLegalMoves = settings.showLegalMoves,
        fullBleed = fullBleed,
        onTap = { pos -> viewModel.tap(pos) },
        modifier = modifier
    )
}

/** Ucitavanje ili greska pri ucitavanju — jedino mesto gde ostaje „Pokušaj ponovo". */
@Composable
private fun PuzzleLoadState(viewModel: PuzzleViewModel) {
    if (viewModel.phase == PuzzlePhase.LOADING) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = DS.accent)
            Spacer(modifier = Modifier.height(DS.Space.m))
            Text(text = loc("Učitavam zadatak..."), color = DS.inkMuted, style = Type.body)
        }
        return
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(DS.Space.xl)
    ) {
        // Dekorativna: naslov greske stoji odmah ispod ikone.
        DSIcon("info", size = 48.dp, tint = DS.warning)
        Spacer(modifier = Modifier.height(DS.Space.s))
        Text(
            text = loc("Greška pri učitavanju zadatka"),
            color = DS.ink,
            style = Type.heading,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = viewModel.networkErrorMessage,
            color = DS.inkMuted,
            style = Type.body,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(DS.Space.l))
        PuzzleButton(
            icon = "ponovo",
            label = loc("Pokušaj ponovo"),
            onClick = { viewModel.loadDailyPuzzle() },
            primary = true
        )
    }
}

/// `Locale` za naziv meseca u traci datuma — MORA pratiti jezik IZABRAN u
/// aplikaciji (`Loc.getLanguage()`), ne sistemski jezik uredjaja. `ofPattern`
/// bez `Locale`-a uzima sistemski, pa je korisnik sa srpskim u aplikaciji i
/// engleskim sistemom video „September" umesto „septembar".
///
/// `Loc.getLanguage()` (ne `Loc.fileLanguageCode()`) je namerno: potonji vraca
/// kod FAJLA lekcija ("zh-Hans"), a ovde treba goli jezicki kod za `Locale`
/// (vidi CLAUDE.md, „Poznata ogranicenja" — ta dva se ne smeju pomesati).
/// `Locale.forLanguageTag(code)` je za sve jezike osim srpskog dovoljan.
///
/// Za "sr" NIJE dovoljan: bez skripte, i Java i Android ICU podrazumevaju
/// CIRILICU za srpski (`sr` == `sr-Cyrl` po CLDR-u), a ceo srpski sadrzaj
/// aplikacije je LATINICA (vidi recnik u `Loc.kt`). Bez ovog izuzetka bi naziv
/// meseca bio jedini cirilicni tekst na celom ekranu, na srpskom UI-ju.
/// Izmereno (JVM, `DateTimeFormatter`): `Locale.forLanguageTag("sr")` daje
/// "септембар" (Cyrl); `Locale.forLanguageTag("sr-Latn")` daje "septembar" (Latn).
internal fun localeForDateFormatting(languageCode: String): Locale =
    when (languageCode) {
        "sr" -> Locale.forLanguageTag("sr-Latn")
        else -> Locale.forLanguageTag(languageCode)
    }

/** Naslov u traci datuma: „Danas, 25. decembar"; za starije dane samo datum (kao iOS `dateTitle`). */
private fun puzzleDateTitle(date: LocalDate): String {
    val today = LocalDate.now()
    val locale = localeForDateFormatting(Loc.getLanguage())
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMMM")
    val text = date.format(DateTimeFormatter.ofPattern(pattern, locale))
    return when (date) {
        today -> loc("Danas") + ", " + text
        today.minusDays(1) -> loc("Juče") + ", " + text
        else -> text
    }
}

/**
 * „‹ Danas, 25. decembar ›": strelice i kalendar u `accent`; nedostupna strelica
 * (danas → desno) ostaje na mestu sa 38 %. U vezbovnom rezimu red ostaje prazan —
 * tvrdio bi neistinu (zadatak nije zadatak dana za prikazani datum).
 */
@Composable
fun PuzzleDateRow(viewModel: PuzzleViewModel, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            // Ikona 22 u polju 48: ivica ikone je na 18, kao na slici.
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (viewModel.mode != PuzzleViewModel.PuzzleMode.DAILY) return@Row
        val loading = viewModel.phase == PuzzlePhase.LOADING
        DateArrow("levo", loc("Prethodni dan"), viewModel.canGoPrevious && !loading) { viewModel.goToPrevious() }
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s, Alignment.CenterHorizontally)
        ) {
            DSIcon("kalendar", size = 20.dp, tint = DS.accent)
            Text(
                text = puzzleDateTitle(viewModel.selectedDate),
                color = DS.ink,
                style = Type.body,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // Bez `fill`: kvacica iza datuma uvek dobija svoje mesto.
                modifier = Modifier.weight(1f, fill = false)
            )
            // Nije dekorativna: datum levo od nje ne kaze „reseno".
            if (viewModel.isSolved(viewModel.selectedDate)) {
                DSIcon("kvacica", size = 16.dp, tint = DS.success, contentDescription = loc("Rešeno"))
            }
        }
        DateArrow("desno", loc("Sledeći dan"), viewModel.canGoNext && !loading) { viewModel.goToNext() }
    }
}

@Composable
private fun DateArrow(icon: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp).alpha(if (enabled) 1f else 0.38f)
    ) {
        // Strelica stoji SAMA, pa joj treba opis. Ista boja u oba stanja.
        DSIcon(icon, size = 22.dp, tint = DS.accent, contentDescription = description)
    }
}

/** Faza zadatka → ton reda ispod naslova (deli se sa `StepPracticeView`). */
internal fun PuzzlePhase.instructionTone(): InstructionTone = when (this) {
    PuzzlePhase.WRONG_MOVE -> InstructionTone.WRONG
    PuzzlePhase.SOLVED -> InstructionTone.SOLVED
    PuzzlePhase.SHOWING_SOLUTION -> InstructionTone.SOLUTION
    else -> InstructionTone.HINT
}

/** Ko je na potezu, ispod naslova dok zadatak traje. */
internal fun sideToMoveText(color: PieceColor): String =
    if (color == PieceColor.WHITE) loc("Beli je na potezu") else loc("Crni je na potezu")

@Composable
private fun PuzzleTitle(viewModel: PuzzleViewModel) {
    val puzzle = viewModel.currentPuzzle ?: return
    val side = PuzzleStatus(sideToMoveText(viewModel.playerColor))
    val done = PuzzleStatus(loc("Zadatak za danas je rešen!"), InstructionTone.SOLVED)
    val daily = viewModel.mode == PuzzleViewModel.PuzzleMode.DAILY
    val status = when {
        viewModel.phase == PuzzlePhase.PLAYING -> side
        // Samo za DNEVNI zadatak: resen vezbovni ne oznacava dan resenim.
        viewModel.phase == PuzzlePhase.SOLVED && daily && !viewModel.canGoNext -> done
        else -> PuzzleStatus(viewModel.statusMessage, viewModel.phase.instructionTone())
    }
    PuzzleHeading(
        title = puzzleTitle(puzzle.themeList),
        status = status,
        reserved = listOf(
            side,
            PuzzleStatus(loc("Pogrešno. Pokušaj ponovo."), InstructionTone.WRONG),
            PuzzleStatus(loc("Odlično! Zadatak rešen!"), InstructionTone.SOLVED),
            done
        )
    )
}

@Composable
private fun PuzzleNumbers(viewModel: PuzzleViewModel) {
    val puzzle = viewModel.currentPuzzle ?: return
    val context = LocalContext.current
    // Rejting se menja kad se zadatak resi; faza je okidac za ponovno citanje.
    val playerRating = remember(viewModel.phase, puzzle) { StatsManager.getInstance(context).puzzleRating }
    PuzzleStats(puzzle.rating, puzzle.difficultyLabel, playerRating)
}

/**
 * Jedan red: tokom resavanja „Prikaži rešenje", posle resenog „Sledeći zadatak"
 * (primarno), uz okruglo „Sledeći dan" kod proslog dnevnog. Visina je stalna, da tabla ne skace.
 */
@Composable
fun PuzzleActionsRow(viewModel: PuzzleViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (viewModel.phase) {
            PuzzlePhase.PLAYING, PuzzlePhase.WRONG_MOVE -> PuzzleButton(
                icon = "oko",
                label = loc("Prikaži rešenje"),
                onClick = { viewModel.showSolution() },
                // `isPlayerTurn` je NUZAN: `showSolution()` je iznutra gejtovan na
                // `!awaitingOpponent`, pa bi dugme izgledalo pritisno a ne bi radilo nista.
                enabled = viewModel.isPlayerTurn,
                modifier = Modifier.weight(1f)
            )
            PuzzlePhase.SOLVED -> {
                if (showsNextDayButton(viewModel.mode == PuzzleViewModel.PuzzleMode.DAILY, viewModel.canGoNext)) {
                    // Okruglo dugme iste visine: dve kapsule sa tekstom ne staju u jedan red.
                    IconButton(
                        onClick = { viewModel.goToNext() },
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(DS.surface)
                    ) {
                        DSIcon("kalendar", size = 20.dp, tint = DS.ink, contentDescription = loc("Sledeći dan"))
                    }
                }
                PuzzleButton(
                    icon = "desno",
                    label = loc("Sledeći zadatak"),
                    onClick = { viewModel.nextPuzzle() },
                    primary = true,
                    modifier = Modifier.weight(1f)
                )
            }
            else -> Unit
        }
    }
}
