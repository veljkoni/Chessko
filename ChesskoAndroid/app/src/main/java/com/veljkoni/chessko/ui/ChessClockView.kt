package com.veljkoni.chessko.ui

import com.veljkoni.chessko.ui.theme.DialogShape
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locF

import java.util.Locale
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.veljkoni.chessko.logic.HapticManager
import com.veljkoni.chessko.logic.SoundManager
import com.veljkoni.chessko.ui.theme.DarkColors
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.DSCardGroup
import com.veljkoni.chessko.ui.theme.DSRowDivider
import com.veljkoni.chessko.ui.theme.DSSectionHeader
import com.veljkoni.chessko.ui.theme.Type
import kotlinx.coroutines.delay

// MARK: - Fiksne boje kontrolne trake
//
// Sat je izuzet od tokena U CELOSTI, i traka izmedju dve polovine je deo tog izuzetka:
// podloga i sadrzaj (`DarkColors.ink`) su konstante, iste u obe teme. Dijalozi sata
// lebde nad scrim-om i prate temu (`DS.*`).

/** Podloga trake. */
val ClockBarBackground = Color(0xFF1E293B)

/** Akcent na beloj polovini (svetli `accent`, fiksno — polovina ne prati temu). */
private val ClockWhiteHalfAccent = Color(0xFF2E4A8A)

/** Cifre sata: isto kao iOS; uz duze vreme se smanjuju (`autoSize`). */
private val ClockDigitSize = 112.sp
private val ClockDigitMinSize = 32.sp
private val ClockPresetSize = 25.sp

/** Onemoguceno „resetuj": `DarkColors.ink` na 45 % preko trake (3 : 1, vidi `ContrastTest`). */
const val CLOCK_DISABLED_ALPHA = 0.45f

data class TimeControlPreset(
    val name: String,
    val category: String,
    val baseMinutes: Int,
    val incrementSeconds: Int,
    val hasSecondPhase: Boolean = false,
    val secondPhaseTriggerMove: Int = 0,
    val secondPhaseAddedMinutes: Int = 0,
    val isOfficial: Boolean = false,
    val subtitle: String = ""
) {
    /** Naziv za prikaz, sa neprelomnim razmakom oko „+" (spec § 14). */
    val displayName: String get() = nonBreakingTimeControl(name)
}

/**
 * Neprelomni razmak (U+00A0) oko „+" — „90 + 30 + 30" se ne lomi u dva reda
 * (spec § 14). U podacima ostaje obican razmak; iOS isto (`TimeControlPreset.nonBreaking`).
 */
fun nonBreakingTimeControl(value: String): String = value.replace(" + ", "\u00A0+\u00A0")

@Composable
fun ChessClockView(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val soundManager = remember { SoundManager(context) }
    val hapticManager = remember { HapticManager(context) }

    // Presets
    val presets = remember {
        listOf(
            TimeControlPreset("3 + 2", loc("Blic"), 3, 2, isOfficial = true, subtitle = loc("Zvanični svetski blic")),
            TimeControlPreset("5 + 0", loc("Blic"), 5, 0, subtitle = loc("Stara škola blica")),
            TimeControlPreset("5 + 3", loc("Blic"), 5, 3, subtitle = loc("Turnirski blic")),
            
            TimeControlPreset("15 + 10", loc("Ubrzani šah"), 15, 10, isOfficial = true, subtitle = loc("Zvanični svetski rapid")),
            TimeControlPreset("10 + 5", loc("Ubrzani šah"), 10, 5, subtitle = loc("Popularni online rapid")),
            TimeControlPreset("25 + 10", loc("Ubrzani šah"), 25, 10, subtitle = loc("Lokalni turniri")),
            
            TimeControlPreset("90 + 30 + 30", loc("Klasični šah"), 90, 30, hasSecondPhase = true, secondPhaseTriggerMove = 40, secondPhaseAddedMinutes = 30, isOfficial = true, subtitle = loc("Turniri kandidata / FIDE")),
            TimeControlPreset("90 + 30", loc("Klasični šah"), 90, 30, subtitle = loc("Domaća liga"))
        )
    }

    var selectedPreset by remember { mutableStateOf(presets[0]) }

    // Timer states
    var p1Time by remember { mutableStateOf(180.0) } // Player 1 (White, bottom)
    var p2Time by remember { mutableStateOf(180.0) } // Player 2 (Black, top)
    var p1Moves by remember { mutableStateOf(0) }
    var p2Moves by remember { mutableStateOf(0) }

    // Game state
    var activePlayer by remember { mutableStateOf<Int?>(null) } // null = paused or not started
    var isPaused by remember { mutableStateOf(false) }
    var hasStarted by remember { mutableStateOf(false) }

    var showPresetDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    // Reset clock action
    fun resetClock() {
        p1Time = selectedPreset.baseMinutes * 60.0
        p2Time = selectedPreset.baseMinutes * 60.0
        p1Moves = 0
        p2Moves = 0
        activePlayer = null
        isPaused = false
        hasStarted = false
    }

    // Effect for reset clock on preset change
    LaunchedEffect(selectedPreset) {
        resetClock()
    }

    // Timer ticking
    LaunchedEffect(activePlayer, isPaused, hasStarted) {
        if (hasStarted && !isPaused && activePlayer != null) {
            while (true) {
                delay(100)
                if (activePlayer == 1) {
                    p1Time = (p1Time - 0.1).coerceAtLeast(0.0)
                    if (p1Time <= 0.0) {
                        activePlayer = null
                        hapticManager.warning()
                        break
                    }
                } else if (activePlayer == 2) {
                    p2Time = (p2Time - 0.1).coerceAtLeast(0.0)
                    if (p2Time <= 0.0) {
                        activePlayer = null
                        hapticManager.warning()
                        break
                    }
                }
            }
        }
    }

    // Clean up sound pool
    DisposableEffect(Unit) {
        onDispose {
            soundManager.release()
        }
    }

    // Tap Handling
    val handleTap: (Int) -> Unit = { playerNumber ->
        if (p1Time > 0 && p2Time > 0) {
            if (!hasStarted) {
                hasStarted = true
                isPaused = false
                activePlayer = if (playerNumber == 1) 2 else 1
                soundManager.playMove()
                hapticManager.mediumImpact()
            } else if (!isPaused) {
                if (playerNumber == 1 && activePlayer == 1) {
                    p1Moves++
                    p1Time += selectedPreset.incrementSeconds
                    if (selectedPreset.hasSecondPhase && p1Moves == selectedPreset.secondPhaseTriggerMove) {
                        p1Time += selectedPreset.secondPhaseAddedMinutes * 60.0
                    }
                    activePlayer = 2
                    soundManager.playMove()
                    hapticManager.mediumImpact()
                } else if (playerNumber == 2 && activePlayer == 2) {
                    p2Moves++
                    p2Time += selectedPreset.incrementSeconds
                    if (selectedPreset.hasSecondPhase && p2Moves == selectedPreset.secondPhaseTriggerMove) {
                        p2Time += selectedPreset.secondPhaseAddedMinutes * 60.0
                    }
                    activePlayer = 1
                    soundManager.playMove()
                    hapticManager.mediumImpact()
                }
            }
        }
    }

    // Donja polovina je svetla u svim stanjima, pa dugmad navigacione trake moraju biti tamna.
    SystemBarAppearance(lightBackground = true, navigationBarOnly = true)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Player 2 (Black, top half, rotated 180 degrees)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable { handleTap(2) }
        ) {
            PlayerArea(
                playerNumber = 2,
                timeLeft = p2Time,
                moves = p2Moves,
                isActive = activePlayer == 2,
                hasStarted = hasStarted,
                subtitle = selectedPreset.subtitle,
                isRotated = true,
                insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
        }

        // Center Control Bar
        ControlBar(
            hasStarted = hasStarted,
            isPaused = isPaused,
            canReset = hasStarted || p1Time != selectedPreset.baseMinutes * 60.0,
            presetName = selectedPreset.name,
            // Nizak ekran (telefon u pejzazu): niza traka, vise mesta za cifre.
            height = if (LocalConfiguration.current.screenHeightDp < 480) 56.dp else 76.dp,
            onClose = onDismiss,
            onPresetClick = { showPresetDialog = true },
            onPlayPauseClick = {
                hapticManager.mediumImpact()
                if (isPaused) {
                    isPaused = false
                    if (activePlayer == null) activePlayer = 1
                } else {
                    isPaused = true
                }
            },
            onResetClick = {
                hapticManager.mediumImpact()
                resetClock()
            },
            onInfoClick = { showInfoDialog = true }
        )

        // Player 1 (White, bottom half)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable { handleTap(1) }
        ) {
            PlayerArea(
                playerNumber = 1,
                timeLeft = p1Time,
                moves = p1Moves,
                isActive = activePlayer == 1,
                hasStarted = hasStarted,
                subtitle = selectedPreset.subtitle,
                isRotated = false,
                insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            )
        }
    }

    // 1. Preset Choice Dialog
    if (showPresetDialog) {
        PresetChooserDialog(
            presets = presets,
            currentPreset = selectedPreset,
            onPresetSelected = {
                selectedPreset = it
                showPresetDialog = false
            },
            onDismiss = { showPresetDialog = false }
        )
    }

    // 2. Info Dialog
    if (showInfoDialog) {
        InfoDialog(onDismiss = { showInfoDialog = false })
    }
}

@Composable
fun PlayerArea(
    playerNumber: Int,
    timeLeft: Double,
    moves: Int,
    isActive: Boolean,
    hasStarted: Boolean,
    subtitle: String,
    isRotated: Boolean,
    /** Sistemske trake i izrez na strani ove polovine: podloga ide ispod njih, sadrzaj ne. */
    insets: WindowInsets,
    modifier: Modifier = Modifier
) {
    val isTimeOut = timeLeft <= 0
    val black = playerNumber == 2

    val bgColor by animateColorAsState(
        targetValue = when {
            isTimeOut -> if (black) Color(0xFF8C2525) else Color(0xFFFADAD8)
            isActive -> if (black) Color(0xFF121212) else Color(0xFFFFFFFF)
            else -> if (black) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
        },
        animationSpec = tween(durationMillis = 200),
        label = "bgColorAnimation"
    )

    val textColor = when {
        isTimeOut -> if (black) Color.White else Color(0xFFEF4444)
        isActive -> if (black) Color.White else Color.Black
        else -> if (black) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.5f)
    }

    val subtextColor = when {
        isTimeOut -> if (black) Color.White.copy(alpha = 0.7f) else Color(0xFFEF4444).copy(alpha = 0.7f)
        isActive -> if (black) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.6f)
        else -> if (black) Color.White.copy(alpha = 0.3f) else Color.Black.copy(alpha = 0.3f)
    }

    // Aktivna bela polovina: „na potezu" u akcentu, kao na slici.
    val labelColor = if (isActive && !black && !isTimeOut) ClockWhiteHalfAccent else textColor
    val side = if (isActive) {
        loc(if (black) "Crni je na potezu" else "Beli je na potezu")
    } else {
        loc(if (black) "crni" else "beli").replaceFirstChar { it.uppercase() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            modifier = Modifier
                .windowInsetsPadding(insets)
                .rotate(if (isRotated) 180f else 0f)
                .padding(horizontal = DS.Space.l, vertical = DS.Space.s)
        ) {
            // Cifre jednake sirine (Fraunces), pa se pri otkucavanju ne pomeraju; duze
            // vreme (H:MM:SS, desetinke) i nizak ekran ih smanje.
            BasicText(
                text = formatTime(timeLeft),
                style = Type.clock(ClockDigitSize).copy(color = textColor, textAlign = TextAlign.Center),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = ClockDigitMinSize, maxFontSize = ClockDigitSize, stepSize = 2.sp),
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
            )
            if (isTimeOut) {
                Box(
                    modifier = Modifier
                        .clip(CapsuleShape)
                        .background(textColor.copy(alpha = 0.1f))
                        .padding(horizontal = DS.Space.l, vertical = 6.dp)
                ) {
                    Text(
                        text = loc("Vreme je isteklo!"),
                        color = textColor,
                        style = Type.heading,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Text(
                    text = side,
                    color = labelColor,
                    style = Type.body,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center
                )
                Text(
                    // Oznaka + broj („Poteza: 12"), ne broj + imenica — mnozina ne treba.
                    text = if (!hasStarted) subtitle else locF("Poteza: %d", moves),
                    color = subtextColor,
                    style = Type.footnote,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Zatvori · vremenska kontrola · objasnjenje (pre starta) ili pusti/pauziraj · reset.
 * Ikone bez podloga. Traka izmedju dve fiksne polovine je i sama fiksna (podloga
 * `ClockBarBackground`, sadrzaj `DarkColors.ink`, u obe teme): dodiruje crnu polovinu
 * odozgo i belu odozdo, pa prati STRANU sata, ne temu
 * (`ContrastTest.clockControlBarIsReadableOverFixedHalves`).
 */
@Composable
fun ControlBar(
    hasStarted: Boolean,
    isPaused: Boolean,
    canReset: Boolean,
    presetName: String,
    height: Dp,
    onClose: () -> Unit,
    onPresetClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onResetClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ClockBarBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .heightIn(min = height)
            .padding(horizontal = DS.Space.m),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BarButton("zatvori", loc("Zatvori"), onClose)

        val presetDescription = loc("Vremenska kontrola") + ", " + presetName
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .then(
                    if (hasStarted) Modifier
                    else Modifier.clickable(role = Role.Button, onClick = onPresetClick)
                )
                .clearAndSetSemantics {
                    contentDescription = presetDescription
                    if (!hasStarted) role = Role.Button
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = presetName.replace(" ", "").replace("\u00A0", ""),
                color = DarkColors.ink,
                style = Type.latinSerif(ClockPresetSize),
                maxLines = 1
            )
        }

        if (hasStarted) {
            BarButton(
                if (isPaused) "pusti" else "pauza",
                loc(if (isPaused) "Pusti sat" else "Pauziraj sat"),
                onPlayPauseClick
            )
        } else {
            BarButton("info", loc("Objašnjenje pravila"), onInfoClick)
        }

        BarButton("ponovo", loc("Resetuj sat"), onResetClick, enabled = canReset)
    }
}

/** Ikona sama na traci: dodir 48, opis na ikoni. */
@Composable
private fun BarButton(icon: String, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp).alpha(if (enabled) 1f else CLOCK_DISABLED_ALPHA)
    ) {
        DSIcon(icon, tint = DarkColors.ink, contentDescription = description)
    }
}

@Composable
fun PresetChooserDialog(
    presets: List<TimeControlPreset>,
    currentPreset: TimeControlPreset,
    onPresetSelected: (TimeControlPreset) -> Unit,
    onDismiss: () -> Unit
) {
    // Pocetna kategorija = kategorija izabranog preseta. Ranije zakucano "Blic" —
    // a kategorije su `loc(...)` vrednosti, pa na svakom jeziku osim srpskog nijedan
    // segment nije bio izabran i lista je bila PRAZNA dok se ne tapne segment.
    var selectedCategory by remember { mutableStateOf(currentPreset.category) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = DialogShape,
            color = DS.surface,
            modifier = Modifier.padding(DS.Space.l)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DS.Space.l),
                verticalArrangement = Arrangement.spacedBy(DS.Space.l)
            ) {
                Text(
                    text = loc("Vremenska kontrola"),
                    color = DS.ink,
                    // Naslov dijaloga -> `heading`.
                    style = Type.heading,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().semantics { heading() },
                    textAlign = TextAlign.Center
                )

                // Segmenti (spec § 14): jednake sirine, do 2 reda, `Type.label`.
                // `LineBreak.Heading` + `Hyphens.None`: prelom samo na razmaku, nikad
                // usred reci; `IntrinsicSize.Min` + `fillMaxHeight` daje istu visinu
                // sva tri segmenta i kad se jedan prelomi u dva reda.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.xs)
                ) {
                    listOf(loc("Blic"), loc("Ubrzani šah"), loc("Klasični šah")).forEach { category ->
                        val isSelected = selectedCategory == category
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(DS.Radius.s))
                                .background(if (isSelected) DS.accent else DS.fill)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.Tab,
                                    onClick = { selectedCategory = category }
                                )
                                .padding(vertical = DS.Space.s, horizontal = DS.Space.xs),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = category,
                                color = if (isSelected) DS.onAccent else DS.ink,
                                style = Type.label.copy(
                                    lineBreak = LineBreak.Heading,
                                    hyphens = Hyphens.None
                                ),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }
                }

                // Preset List — ceo red je dugme (bez „Izaberi"); izabrano = kvacica
                // `accent` + ivica 2 dp `accent`, ostali ivica 1 dp `line` (spec § 14).
                Column(
                    verticalArrangement = Arrangement.spacedBy(DS.Space.s)
                ) {
                    presets.filter { it.category == selectedCategory }.forEach { preset ->
                        val isSelected = currentPreset == preset
                        val rowShape = RoundedCornerShape(DS.Radius.m)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .border(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) DS.accent else DS.line,
                                    rowShape
                                )
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { onPresetSelected(preset) }
                                )
                                .padding(DS.Space.m),
                            horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = preset.displayName,
                                        color = DS.ink,
                                        style = Type.body.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (preset.isOfficial) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        // Spec § 14: ★ (zvanicni FIDE format) u `inkMuted`
                                        // (5,63 / 5,47 na `surface`), sakrivena od citaca
                                        // ekrana — podnaslov ispod to vec kaze recima
                                        // („Zvanicni svetski blic", „Turniri kandidata / FIDE").
                                        Text(
                                            text = "★",
                                            color = DS.inkMuted,
                                            style = Type.caption,
                                            modifier = Modifier.clearAndSetSemantics { }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = preset.subtitle,
                                    color = DS.inkMuted,
                                    // iOS: `.dsCaption` (`ChessClockPresetSheet`).
                                    style = Type.caption
                                )
                            }
                            if (isSelected) {
                                // Stanje nosi `selectable(selected = true)`; kvacica je
                                // vizuelni par te semantike, pa bez opisa.
                                DSIcon("kvacica", size = 20.dp, tint = DS.accent)
                            }
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = loc("Zatvori"), color = DS.accent)
                }
            }
        }
    }
}

@Composable
fun InfoDialog(onDismiss: () -> Unit) {
    val scrollState = rememberScrollState()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = DialogShape,
            color = DS.surface,
            modifier = Modifier.padding(DS.Space.l)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DS.Space.l),
                verticalArrangement = Arrangement.spacedBy(DS.Space.l)
            ) {
                Text(
                    text = loc("Objašnjenje vremenskih kontrola"),
                    color = DS.ink,
                    // Naslov dijaloga -> `heading`.
                    style = Type.heading,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().semantics { heading() },
                    textAlign = TextAlign.Center
                )

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState)
                        .padding(vertical = DS.Space.xs),
                    verticalArrangement = Arrangement.spacedBy(DS.Space.xl)
                ) {
                    InfoCategorySection(
                        title = loc("Blic"),
                        items = listOf(
                            "3 + 2" to loc("3 minuta + 2 sekunde inkrementa. Zvanični format na Svetskim prvenstvima u blicu."),
                            "5 + 0" to loc("Čistih 5 minuta bez inkrementa. Stara škola blica."),
                            "5 + 3" to loc("5 minuta + 3 sekunde inkrementa. Koristi se na jačim online turnirima.")
                        )
                    )

                    InfoCategorySection(
                        title = loc("Ubrzani šah"),
                        items = listOf(
                            "15 + 10" to loc("15 minuta + 10 sekundi inkrementa. Zvanični FIDE format za Svetska prvenstva."),
                            "10 + 5" to loc("10 minuta + 5 sekundi inkrementa. Popularan online format, ozbiljniji od blica."),
                            "25 + 10" to loc("25 minuta + 10 sekundi inkrementa. Čest format na lokalnim turnirima.")
                        )
                    )

                    InfoCategorySection(
                        title = loc("Klasični šah"),
                        items = listOf(
                            "90 + 30 + 30" to loc("90 minuta za 40 poteza, potom +30 minuta, uz 30s inkrementa. Format za svetske šampionate."),
                            "90 + 30" to loc("90 minuta za celu partiju uz dodavanje od 30 sekundi po potezu (format domaćih liga).")
                        )
                    )
                }

                // Spec § 14: „Zatvori" kao tekst-dugme `accent` (isto kao izbor vremena).
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = loc("Zatvori"), color = DS.accent)
                }
            }
        }
    }
}

/**
 * Spec § 14: naslov kategorije (`Type.heading` bold `ink`), redovi u `surface` grupi
 * sa `line` razdelnikom; vrednost (`Type.heading`, neprelomni razmak oko „+") IZNAD
 * opisa (`Type.body` `ink`, 17,20 / 14,88). iOS: `ChessClockInfoView.categorySection`.
 */
@Composable
fun InfoCategorySection(
    title: String,
    items: List<Pair<String, String>>
) {
    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
        DSSectionHeader(text = title)

        DSCardGroup {
            items.forEachIndexed { index, (name, description) ->
                if (index > 0) DSRowDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DS.Space.m),
                    verticalArrangement = Arrangement.spacedBy(DS.Space.xs)
                ) {
                    Text(
                        text = nonBreakingTimeControl(name),
                        color = DS.ink,
                        style = Type.heading.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = description,
                        color = DS.ink,
                        style = Type.body
                    )
                }
            }
        }
    }
}

private val CapsuleShape = RoundedCornerShape(50)

private fun formatTime(seconds: Double): String {
    if (seconds <= 0) return "0:00"
    val totalMins = seconds.toInt() / 60
    val secs = seconds.toInt() % 60
    
    return when {
        totalMins >= 60 -> {
            val hours = totalMins / 60
            val mins = totalMins % 60
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        }
        seconds < 10 -> {
            // Show tenths of a second if under 10 seconds for dramatic precision
            val tenths = ((seconds - seconds.toInt()) * 10).toInt()
            String.format(Locale.US, "%d:%02d.%d", totalMins, secs, tenths)
        }
        else -> {
            String.format(Locale.US, "%d:%02d", totalMins, secs)
        }
    }
}
