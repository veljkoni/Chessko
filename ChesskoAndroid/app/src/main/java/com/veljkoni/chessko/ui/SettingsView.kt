package com.veljkoni.chessko.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.veljkoni.chessko.logic.Loc
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.StatsManager
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locF
import com.veljkoni.chessko.logic.locPercent
import com.veljkoni.chessko.models.ChessPiece
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.models.PieceType
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.DSRowDivider
import com.veljkoni.chessko.ui.theme.DSSectionHeader
import com.veljkoni.chessko.ui.theme.DialogShape
import com.veljkoni.chessko.ui.theme.LocalChesskoColors
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.viewmodels.GameViewModel
import kotlin.math.max

/**
 * Jezici u listi, ISTIM redom kao iOS (`AppLanguage.all` u
 * `Chessko/Logic/LocalizationManager.swift`, spec § 15): posle „Sistem" latinicni
 * endonimi abecedno, pa Русский, हिन्दी, 中文. Fiksno, ne sortirano po lokalu.
 * Kod je onaj koji se cuva u `SettingsManager.languageCode` (kineski kao „zh",
 * zatecen kljuc; `Loc.setLanguage` ga prevodi u „zh-Hans").
 */
internal val APP_LANGUAGES = listOf(
    "de" to "Deutsch",
    "en" to "English",
    "fr" to "Français",
    "it" to "Italiano",
    "sr" to "Srpski",
    "ru" to "Русский",
    "hi" to "हिन्दी",
    "zh" to "中文 (简体)"
)

/** Endonim za kod iz `Loc` („zh-Hans" ili „zh" → 中文). */
private fun endonymFor(code: String): String {
    val normalized = if (code == "zh-Hans") "zh" else code
    return APP_LANGUAGES.firstOrNull { it.first == normalized }?.second ?: normalized
}

// Izgled „Vece": bez kartica — serif naslov grupe, redovi razdvojeni linijom `line`,
// tema i stil kao redovi plocica. Redosled grupa je isti kao na iOS-u
// (`Chessko/Views/SettingsSheet.swift`): Statistika, Protivnik, Tabla, Figure,
// Igra i pravila, Jezik (jedan red), Izgled, Ostalo, O aplikaciji.
@Composable
fun SettingsView(
    gameViewModel: GameViewModel,
    onDismiss: () -> Unit,
    onChooseOpponent: () -> Unit,
    onLanguageChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = remember { SettingsManager.getInstance(context) }
    val stats = remember { StatsManager.getInstance(context) }
    var showResetStatsConfirm by remember { mutableStateOf(false) }
    var showLanguageList by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    // Lista jezika je sledece celoekransko odrediste (iOS: `NavigationLink`); sistemsko
    // „nazad" zatvara samo nju (`FullScreenDestination` zatvara gornje odrediste).
    if (showLanguageList) {
        FullScreenDestination(onDismiss = { showLanguageList = false }) {
            LanguageListScreen(
                settings = settings,
                onBack = { showLanguageList = false },
                onLanguageChanged = onLanguageChanged
            )
        }
    }

    if (showResetStatsConfirm) {
        AlertDialog(
            onDismissRequest = { showResetStatsConfirm = false },
            title = { Text(text = loc("Potvrda"), color = DS.ink, style = Type.section) },
            text = { Text(text = loc("Da li želiš da resetuješ celu statistiku?"), color = DS.ink) },
            confirmButton = {
                TextButton(onClick = {
                    stats.resetStats()
                    showResetStatsConfirm = false
                }) {
                    Text(text = loc("Potvrdi"), color = DS.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetStatsConfirm = false }) {
                    // spec § 3: sporedna radnja u `accent`, nikad `inkMuted`.
                    Text(text = loc("Otkaži"), color = DS.accent)
                }
            },
            containerColor = DS.surface,
            shape = DialogShape
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DS.ground)
    ) {
        DSScreenBar(
            title = { ScreenTitle(loc("Podešavanja")) },
            trailing = { DSBarButton("zatvori", loc("Zatvori"), onDismiss) }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsColumn {
                // 1. Statistika
                SettingsHeading(loc("Statistika igranja"))
                DSRowDivider()
                StatGrid(
                    listOf(
                        Stat(loc("Odigrano"), "${stats.gamesPlayed}", DS.ink),
                        Stat(loc("Pobede"), "${stats.gamesWon}", DS.success),
                        Stat(loc("Porazi"), "${stats.gamesLost}", DS.danger),
                        // „Remi" nije upozorenje — `ink`.
                        Stat(loc("Remi"), "${stats.gamesDrawn}", DS.ink)
                    )
                )
                DSRowDivider()
                StatGrid(
                    listOf(
                        Stat(loc("Uspešnost"), locPercent(stats.winRate.toDouble(), fractionDigits = 0), DS.ink),
                        Stat(loc("Najbolji niz"), "${stats.bestWinStreak}", DS.warning),
                        Stat(loc("Rešeno zadataka"), "${stats.puzzlesSolved}", DS.ink),
                        // Rejting igraca BIRA zadatke (`PuzzleRating.practiceWindow`), pa mora da se vidi.
                        Stat(loc("Rejting zadataka"), "${stats.puzzleRating}", DS.ink)
                    )
                )
                if (stats.gamesPlayed > 0 || stats.puzzlesSolved > 0) {
                    SettingsRow(Modifier.clickable(role = Role.Button) { showResetStatsConfirm = true }) {
                        Text(text = loc("Resetuj statistiku"), color = DS.danger, style = Type.body)
                    }
                }

                // 2. Protivnik — jedan red kao „Jezik": svi su na istom ekranu kao kod nove igre.
                Spacer(modifier = Modifier.height(DS.Space.xl))
                SettingsRow(Modifier.clickable(role = Role.Button, onClick = onChooseOpponent)) {
                    Text(text = loc("Protivnik"), color = DS.ink, style = Type.body, modifier = Modifier.weight(1f))
                    Text(text = gameViewModel.opponentSummary, color = DS.inkMuted, style = Type.body)
                    DSIcon("desno", size = 18.dp, tint = DS.inkMuted)
                }

                // 3. Tabla
                SettingsHeading(loc("Tabla"))
                // Podaci iz `BoardTheme.values()` — brisanje/dodavanje teme je izmena enum-a.
                // Pregled Klasicne prati temu aplikacije, kao i sama tabla.
                val isDark = LocalChesskoColors.current.isDark
                SettingsTiles(
                    items = BoardTheme.values().toList(),
                    minTile = 48.dp,
                    label = { loc(it.label) },
                    isSelected = { settings.boardTheme == it.rawValue },
                    onSelect = { settings.updateBoardTheme(it.rawValue) }
                ) { theme ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f)) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(theme.lightColor(isDark)))
                            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(theme.darkColor(isDark)))
                        }
                        Row(modifier = Modifier.weight(1f)) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(theme.darkColor(isDark)))
                            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(theme.lightColor(isDark)))
                        }
                    }
                }
                ToggleRow(loc("Prikaži koordinate"), settings.showCoordinates) { settings.updateShowCoordinates(it) }
                ToggleRow(loc("Prikaži poslednji potez"), settings.showLastMoveHighlight) { settings.updateShowLastMoveHighlight(it) }
                ToggleRow(loc("Prikaži moguća polja"), settings.showLegalMoves) { settings.updateShowLegalMoves(it) }
                ToggleRow(loc("Prevlačenje levo/desno (menja temu)"), settings.swipeToChangeBoardTheme) {
                    settings.updateSwipeToChangeBoardTheme(it)
                }

                // 4. Figure
                SettingsHeading(loc("Figure"))
                // Figura stoji na tamnom polju izabrane teme (staklene bele se na svetlom ne vide).
                val boardTheme = BoardTheme.values().firstOrNull { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC
                SettingsTiles(
                    items = PieceStyle.values().toList(),
                    minTile = 56.dp,
                    label = { loc(it.label) },
                    isSelected = { settings.pieceStyle == it.rawValue },
                    onSelect = { settings.updatePieceStyle(it.rawValue) }
                ) { style ->
                    val pieceAsset = getAssetName(ChessPiece(PieceType.KNIGHT, PieceColor.WHITE), style)
                    AsyncImage(
                        model = "file:///android_asset/pieces/$pieceAsset.svg",
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().background(boardTheme.darkColor(isDark)).padding(6.dp)
                    )
                }
                ToggleRow(loc("Zadrži pa prevuci gore/dole (menja stil)"), settings.swipeToChangePieceStyle) {
                    settings.updateSwipeToChangePieceStyle(it)
                }

                // 5. Igra i pravila
                SettingsHeading(loc("Igra i pravila"))
                ToggleRow(loc("Automatska promocija u damu"), settings.autoPromoteToQueen) { settings.updateAutoPromoteToQueen(it) }
                ToggleRow(loc("Rotiraj tablu u lokalnoj igri"), settings.rotateBoardInLocalPlay) {
                    settings.updateRotateBoardInLocalPlay(it)
                }
                ToggleRow(loc("Evaluaciona traka"), settings.showEvalBar) {
                    settings.updateShowEvalBar(it)
                    gameViewModel.updateEvaluation()
                }

                // 6. Jezik — JEDAN red „Jezik · Srpski ›", bez naslova grupe (naslov „Jezik"
                // iznad reda „Jezik" bio bi dupli).
                Spacer(modifier = Modifier.height(DS.Space.xl))
                SettingsRow(Modifier.clickable(role = Role.Button) { showLanguageList = true }) {
                    Text(text = loc("Jezik"), color = DS.ink, style = Type.body, modifier = Modifier.weight(1f))
                    Text(
                        text = if (settings.languageCode == Loc.SYSTEM) loc("Sistem") else endonymFor(settings.languageCode),
                        color = DS.inkMuted,
                        style = Type.body,
                        maxLines = 1
                    )
                    DSIcon("desno", size = 18.dp, tint = DS.inkMuted)
                }

                // 7. Izgled
                SettingsHeading(loc("Izgled"))
                listOf("system" to loc("Sistem"), "light" to loc("Svetla"), "dark" to loc("Tamna")).forEach { (value, label) ->
                    ChoiceRow(
                        title = label,
                        isSelected = settings.colorScheme == value,
                        onClick = { settings.updateColorScheme(value) }
                    )
                }

                // 8. Ostalo (zvuk i vibracija)
                SettingsHeading(loc("Ostalo"))
                ToggleRow(loc("Zvučni efekti"), settings.soundEnabled) { settings.updateSoundEnabled(it) }
                ToggleRow(loc("Vibracija (Taktilni odziv)"), settings.hapticsEnabled) { settings.updateHapticsEnabled(it) }

                // 9. O aplikaciji
                SettingsHeading(loc("O aplikaciji"))
                val version = remember {
                    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                        .getOrNull().orEmpty()
                }
                DSRowDivider()
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = DS.Space.m),
                    verticalArrangement = Arrangement.spacedBy(DS.Space.xs)
                ) {
                    Text(text = loc("Chessko"), color = DS.ink, style = Type.heading, fontWeight = FontWeight.Bold)
                    Text(text = locF("Verzija %s", version), color = DS.inkMuted, style = Type.footnote)
                    Text(
                        text = loc("Ova aplikacija je otvorenog koda, koristi Stockfish šahovski pokretač pod GPLv3 licencom i preuzima šahovske zadatke iz slobodne Lichess baze."),
                        color = DS.inkMuted,
                        style = Type.footnote,
                        modifier = Modifier.padding(top = DS.Space.s)
                    )
                    // Imena i licenca se ne prevode.
                    Text(
                        text = "Fraunces, Literata: SIL Open Font License 1.1",
                        color = DS.inkMuted,
                        style = Type.footnote
                    )
                }
                LinkRow(label = loc("Stockfish"), url = "https://stockfishchess.org")
                LinkRow(label = loc("Lichess"), url = "https://lichess.org")
                LinkRow(label = "Maia-2 (CSSLab, MIT)", url = "https://github.com/CSSLab/maia2")
            }
        }
    }
}

/** Citljiva kolona: margine 20, na tabletu najvise 600, u sredini. */
@Composable
private fun SettingsColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = DS.Space.xl),
        content = content
    )
}

@Composable
private fun ScreenTitle(text: String) {
    Text(
        text = text,
        color = DS.ink,
        style = Type.heading,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() }
    )
}

/** Naslov grupe: serif, zaglavlje za citac ekrana. */
@Composable
private fun SettingsHeading(text: String) {
    val modifier = Modifier
        .padding(top = DS.Space.xl, bottom = DS.Space.m)
        .semantics { heading() }
    if (' ' in text) {
        DSSectionHeader(text = text, modifier = modifier)
    } else {
        // Naslov od jedne reci se smanjuje umesto da se prelomi usred reci.
        BasicText(
            text = text,
            style = Type.section.copy(color = DS.ink),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = Type.label.fontSize,
                maxFontSize = Type.section.fontSize
            ),
            modifier = modifier.fillMaxWidth()
        )
    }
}

/** Red podesavanja: linija iznad, najmanje 53. */
@Composable
private fun SettingsRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        DSRowDivider()
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 53.dp)
                .padding(vertical = DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
            content = content
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    // Ceo red je prekidac: jedna meta dodira i jedan cvor za citac ekrana.
    SettingsRow(Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)) {
        Text(text = label, color = DS.ink, style = Type.body, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            // ISKLJUCENO stanje se NE sme prepustiti M3 podrazumevanim vrednostima: palac i
            // ivica bi bili `DS.line`, a traka `DS.fill` — 1,07, nevidljiv prekidac. Ivica i
            // palac `inkMuted` crtaju oblik nad podlogom. UKLJUCENO ostaje `accent` + `onAccent`.
            colors = SwitchDefaults.colors(
                uncheckedThumbColor = DS.inkMuted,
                uncheckedTrackColor = DS.surface,
                uncheckedBorderColor = DS.inkMuted
            )
        )
    }
}

/** Red sa jednim od vise izbora: izabran je `accent`, sa kvacicom. */
@Composable
private fun ChoiceRow(title: String, isSelected: Boolean, detail: String? = null, onClick: () -> Unit) {
    SettingsRow(Modifier.selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (isSelected) DS.accent else DS.ink,
                style = Type.body,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            )
            if (detail != null) {
                Text(text = detail, color = DS.inkMuted, style = Type.footnote)
            }
        }
        if (isSelected) {
            // Dekorativna — izbor vec nosi `selected`.
            DSIcon("kvacica", size = 20.dp, tint = DS.accent)
        }
    }
}

@Composable
private fun LinkRow(label: String, url: String) {
    val context = LocalContext.current
    SettingsRow(Modifier.clickable(role = Role.Button) { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) {
        Text(text = label, color = DS.accent, style = Type.body, modifier = Modifier.weight(1f))
        DSIcon("desno", size = 18.dp, tint = DS.inkMuted)
    }
}

/** Sirina najduze reci iz `texts` — kolona ne sme biti uza, da se nijedna rec ne lomi. */
@Composable
private fun longestWordWidth(texts: List<String>, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val px = texts.flatMap { it.split(' ', ' ') }
        .filter { it.isNotEmpty() }
        .maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0
    return with(LocalDensity.current) { px.toDp() } + 2.dp
}

/**
 * Mreza: kolona nikad uza od [minColumn]; kad ne staju svi u jedan red, redovi su
 * ujednaceni (3+3, a ne 5+1). Ne lenja: stoji u `verticalScroll` koloni.
 */
@Composable
private fun <T> WrappingGrid(
    items: List<T>,
    minColumn: Dp,
    spacing: Dp,
    modifier: Modifier = Modifier,
    cell: @Composable (T) -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fitting = ((maxWidth + spacing) / (minColumn + spacing)).toInt()
        val columns = max(1, if (fitting >= items.size) items.size else minOf(fitting, (items.size + 1) / 2))
        Column(verticalArrangement = Arrangement.spacedBy(DS.Space.m)) {
            items.chunked(columns).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    rowItems.forEach { item ->
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.TopStart) { cell(item) }
                    }
                    repeat(columns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Red plocica (tema, stil): uzorak i ime ispod; izabrana ima okvir `accent` 2,5. */
@Composable
private fun <T> SettingsTiles(
    items: List<T>,
    minTile: Dp,
    label: @Composable (T) -> String,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    preview: @Composable (T) -> Unit
) {
    val labelStyle = Type.label.copy(
        textAlign = TextAlign.Center,
        hyphens = Hyphens.None,
        lineBreak = LineBreak.Heading
    )
    val labels = items.map { label(it) }
    val longest = longestWordWidth(labels, labelStyle.copy(fontWeight = FontWeight.SemiBold))
    WrappingGrid(
        items = items.zip(labels),
        minColumn = maxOf(minTile, longest),
        spacing = 8.dp,
        modifier = Modifier.padding(top = DS.Space.xs, bottom = DS.Space.l)
    ) { (item, name) ->
        val selected = isSelected(item)
        val accent = DS.accent
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(item) }),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 72.dp)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .drawBehind {
                        // Okvir 2,5 oko plocice; crta se preko sopstvenog odmaka.
                        if (selected) {
                            val width = 2.5.dp.toPx()
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(width / 2, width / 2),
                                size = Size(size.width - width, size.height - width),
                                cornerRadius = CornerRadius(13.dp.toPx()),
                                style = Stroke(width)
                            )
                        }
                    }
                    .padding(DS.Space.xs)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                preview(item)
            }
            Text(
                text = name,
                color = if (selected) DS.accent else DS.inkMuted,
                style = labelStyle,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.fillMaxWidth().padding(top = DS.Space.xs)
            )
        }
    }
}

private class Stat(val label: String, val value: String, val color: Color)

/** Brojevi statistike: veliki serif broj i ime ispod. */
@Composable
private fun StatGrid(items: List<Stat>) {
    val longest = longestWordWidth(items.map { it.label }, Type.caption)
    WrappingGrid(
        items = items,
        minColumn = maxOf(64.dp, longest),
        spacing = 8.dp,
        modifier = Modifier.padding(vertical = DS.Space.m)
    ) { stat ->
        Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
            // Jedan red: uz veliki tekst se smanjuje (kao na iOS-u), broj se ne lomi.
            val style = Type.number
            BasicText(
                text = stat.value,
                style = style.copy(color = stat.color),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.6f, maxFontSize = style.fontSize)
            )
            Text(text = stat.label, color = DS.inkMuted, style = Type.caption)
        }
    }
}

/**
 * Lista jezika: Sistem, pa `APP_LANGUAGES` istim redom kao iOS. Ispod „Sistem" sitno
 * (`inkMuted`) jezik u koji se „Sistem" na ovom uredjaju razresava
 * (`Loc.resolveSystemLanguage`, isto pravilo kao iOS `systemFallback`).
 */
@Composable
private fun LanguageListScreen(
    settings: SettingsManager,
    onBack: () -> Unit,
    onLanguageChanged: (String) -> Unit
) {
    fun select(code: String) {
        settings.updateLanguageCode(code)
        onLanguageChanged(code)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DS.ground)
    ) {
        DSScreenBar(
            // Android nema kljuc „Nazad" — opis kaze kuda dugme vraca.
            leading = { DSBarButton("levo", loc("Podešavanja"), onBack) },
            title = { ScreenTitle(loc("Jezik")) }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsColumn {
                ChoiceRow(
                    title = loc("Sistem"),
                    detail = endonymFor(Loc.resolveSystemLanguage(Loc.systemLanguageTags())),
                    isSelected = settings.languageCode == Loc.SYSTEM,
                    onClick = { select(Loc.SYSTEM) }
                )
                APP_LANGUAGES.forEach { (code, endonym) ->
                    ChoiceRow(
                        title = endonym,
                        // „zh-Hans" je mogao biti sacuvan i u tom obliku (Loc ga prima).
                        isSelected = settings.languageCode == code ||
                            (code == "zh" && settings.languageCode == "zh-Hans"),
                        onClick = { select(code) }
                    )
                }
            }
        }
    }
}
