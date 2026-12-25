package com.veljkoni.chessko.ui

import com.veljkoni.chessko.ui.theme.ButtonShape
import com.veljkoni.chessko.ui.theme.dsPrimaryButtonColors
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.activity.compose.BackHandler
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.logic.Loc
import com.veljkoni.chessko.logic.LessonRepository
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.viewmodels.LearnViewModel

// MARK: - Detalj lekcije
//
// Izdvojeno iz `LearnView.kt` (Faza 6c, Task 5): Put mora da otvori lekciju
// BEZ spiska koji je stajao ispred nje u `LearnView`. Sadrzaj je SELJEN, ne
// prepisan — isti header, ista traka nazad, isti `LessonBlocks` poziv.
//
// `onComplete` je jedina razlika u odnosu na staro ponasanje: dugme potvrde
// na dnu koje se vidi SAMO kad je lekcija otvorena kao korak Puta. `null`
// znaci da je lekcija otvorena iz obicnog spiska (`LearnView`), gde nema sta
// da se "zavrsi".

// `accentFor(id)` (sest boja, jedna po lekciji) je OBRISANA u Fazi 6d-2, Task 2.
// iOS je tacno ovo uklonio u Fazi 1: „per-lekcijske boje svedene na jedan
// akcent, a boja zadrzana samo tamo gde nosi znacenje" — spec 5.6 trazi jedan
// uzdrzan akcent, ne sest. Jedino pozivno mesto sada cita `DS.accent` direktno.

@Composable
fun LessonDetailView(
    lessonId: String,
    onClose: () -> Unit,
    onComplete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val repo = remember { LessonRepository(context) }
    // Sopstveni model po ekranu, NE isti obrazac kao iOS: tamo jedan
    // `LearnViewModel` zivi u `ContentView`-u i ubacuje se kroz `@Environment`
    // (`Chessko/Views/PathView.swift:20-23`, `Chessko/Views/LessonRenderer.swift:222-228`).
    // Lokalna instanca je ovde svesno drugaciji izbor (jednostavnije, bez
    // ekvivalenta @Environment-u u ovom Compose kodu) — ostaje kako jeste, ali
    // komentar ne sme da tvrdi paritet koji ne postoji.
    val explorerViewModel = remember { LearnViewModel() }

    // NIJE `Loc.getLanguage()`: on za kineski vraca „zh", a fajl se zove
    // `.zh-Hans.json`. Sa pogresnim kodom bi kineski korisnik tiho dobio
    // engleski — bez pada i bez poruke.
    val lang = Loc.fileLanguageCode()

    val doc = remember(lessonId, lang) { repo.lesson(lessonId, lang) }
    val scrollState = rememberScrollState()
    val contentScrolled by remember { derivedStateOf { scrollState.value > 0 } }
    // Sistemsko „nazad" vodi na Put, isto kao dugme u app baru (ranije je
    // izlazilo iz aplikacije, jer ruta Puta nije imala `BackHandler`).
    BackHandler(onBack = onClose)

    Column(modifier = Modifier.fillMaxSize()) {
        // Traka lekcije: samo „nazad" (naslov je u sadrzaju), `navBar` podloga i
        // `line` ispod tek kad sadrzaj klizi.
        val navBar = DS.navBar
        val line = DS.line
        val statusBarTop = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
        DSScreenBar(
            modifier = Modifier.drawBehind {
                // Traka statusa je u `navBar` boji: ekran je unutar `Scaffold`-ovog
                // paddinga, pa se ona crta IZNAD sopstvenih granica.
                drawRect(navBar, topLeft = Offset(0f, -statusBarTop), size = Size(size.width, size.height + statusBarTop))
                // Linija se CRTA, ne slaze kao element, pa skrol ne poskoci.
                if (contentScrolled) {
                    val stroke = 1.dp.toPx()
                    drawRect(line, topLeft = Offset(0f, size.height - stroke), size = Size(size.width, stroke))
                }
            },
            leading = { DSBarButton("levo", loc("Put"), onClose) }
        )

        val isTablet = isTabletWindow()
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Spec § 13: tablet = prozor >= 600 x 480 dp (`isTabletWindow`, isto kao
            // Igra/Zadaci). Dve kolone (spec § 9) samo u pejzazu I uz dovoljno visine:
            // telefon u pejzazu je >= 600 sirok, ali nizak — tu vazi jedna kolona.
            val twoColumn = doc != null && isTablet && maxWidth > maxHeight &&
                maxHeight >= 480.dp && doc.blocks.any { it.carriesBoard() }

            if (!twoColumn) {
                // Lekcija je dokument koji se cita uspravno, pa se tabla racuna po
                // portretnom pravilu (telefon do 560, tablet do 800); kolona teksta
                // (640) je na tabletu ionako uza.
                val boardCap = boardSide(maxWidth, maxHeight, isTablet, isLandscape = false)
                // Telefon u portretu: table izlaze iz umetka kolone i idu do ivica.
                val bleed = !isTablet && maxHeight > maxWidth
                CompositionLocalProvider(
                    LocalLessonBoardMaxSide provides boardCap,
                    LocalLessonBoardBleed provides if (bleed) LessonInset else 0.dp
                ) {
                // Jedna kolona: tekst do 640 (spec § 9 „Tablet: tekst u koloni do
                // 640"), centrirana; na telefonu granica nije dostizna.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = LessonInset),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = LessonTextMaxWidth).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(DS.Space.l)
                    ) {
                        LessonContent(doc, explorerViewModel, LessonBoardMode.Inline, onComplete)
                    }
                }
                }
            } else {
                // Tablet pejzaz (spec § 9): tekst 480–520 levo, tabla desno i
                // lepljiva dok tekst skroluje. Desno stoji tabla bloka do kog je
                // citalac stigao — poslednja oznaka iznad sredine vidnog polja.
                // Kolona table: zajednicka funkcija `boardSide` (tablet, pejzaz), uz
                // granice ovog rasporeda — tekst bar 480, prostor za dugmad ispod.
                val gutter = DS.Space.xl
                val shared = boardSide(maxWidth, maxHeight, isTablet = true, isLandscape = true)
                val boardCol = minOf(maxHeight - 160.dp, maxWidth - 480.dp - gutter * 3, shared)
                    .coerceAtLeast(280.dp)
                val textCol = (maxWidth - boardCol - gutter * 3).coerceIn(480.dp, 520.dp)
                val boardIndices = doc!!.blocks.indices.filter { doc.blocks[it].carriesBoard() }
                val markerY = remember(doc) { mutableStateMapOf<Int, Float>() }
                var viewportTop by remember { mutableFloatStateOf(0f) }
                var viewportHeight by remember { mutableFloatStateOf(0f) }
                val activeIndex = boardIndices
                    .filter { (markerY[it] ?: Float.MAX_VALUE) <= viewportTop + viewportHeight / 2 }
                    .maxOrNull() ?: boardIndices.first()

                // Desna kolona je sa strane sira za `edge`, da okvir ishoda ne bude odsecen.
                val edge = DS.Space.m
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = gutter, end = gutter - edge),
                    horizontalArrangement = Arrangement.spacedBy(gutter - edge, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .width(textCol)
                            .fillMaxHeight()
                            .onGloballyPositioned {
                                viewportTop = it.positionInRoot().y
                                viewportHeight = it.size.height.toFloat()
                            }
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(DS.Space.l)
                    ) {
                        LessonContent(
                            doc, explorerViewModel,
                            LessonBoardMode.Markers(activeIndex) { i, y -> markerY[i] = y },
                            onComplete
                        )
                    }
                    Column(
                        modifier = Modifier
                            .width(boardCol + edge * 2)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = edge, vertical = DS.Space.l)
                    ) {
                        // Sve table ostaju u kompoziciji (napredak u vezbi ne sme da
                        // nestane kad citalac skroluje dalje i vrati se); neaktivne
                        // se mere na 0 i ne postavljaju — ne crtaju se i ne primaju
                        // dodir.
                        for (i in boardIndices) {
                            val active = i == activeIndex
                            Box(
                                modifier = if (active) Modifier.fillMaxWidth() else Modifier
                                    .clearAndSetSemantics {}
                                    .layout { measurable, _ ->
                                        measurable.measure(Constraints.fixed(0, 0))
                                        layout(0, 0) {}
                                    }
                            ) {
                                CompositionLocalProvider(LocalLessonBoardMaxSide provides boardCol) {
                                    LessonBoardBlock(doc.blocks[i], explorerViewModel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Spec § 9: tekst lekcije na tabletu u koloni do 640. */
private val LessonTextMaxWidth = 640.dp

/** Zaglavlje + blokovi + dugme koraka — isto u jednoj i u dve kolone. */
@Composable
private fun LessonContent(
    doc: com.veljkoni.chessko.models.LessonDocument?,
    explorerViewModel: LearnViewModel,
    boardMode: LessonBoardMode,
    onComplete: (() -> Unit)?
) {
    if (doc == null) {
        // Kartica postoji samo ako se lekcija vec jednom ucitala, pa je ovo
        // prakticno nedostizno — ali tiha praznina bi bila gora od recenice.
        Text(text = loc("Lekcija nije dostupna."), color = DS.inkMuted, style = Type.body)
        return
    }
    // Zaglavlje lekcije: naslov serif 33, podnaslov `inkMuted`.
    Column(modifier = Modifier.fillMaxWidth().padding(top = DS.Space.xs)) {
        val glyph = lessonGlyph(doc.icon)
        if (glyph is LessonGlyph.Unknown) LessonGlyphView(glyph, fontSize = Type.body.fontSize, tint = DS.danger)
        Text(text = doc.title, color = DS.ink, style = Type.screen, modifier = Modifier.semantics { heading() })
        Text(text = doc.subtitle, color = DS.inkMuted, style = Type.reading)
    }

    LessonBlocks(doc.blocks, explorerViewModel, boardMode)

    // Vidi se SAMO kad je lekcija otvorena kao korak Puta: korak se zavrsava tek
    // kad korisnik dodje do kraja lekcije i POTVRDI (spec 5.1).
    if (onComplete != null) {
        Column(
            modifier = Modifier.padding(top = DS.Space.s, bottom = DS.Space.xl),
            verticalArrangement = Arrangement.spacedBy(DS.Space.l)
        ) {
            HorizontalDivider(color = DS.line)
            Button(
                shape = ButtonShape,
                onClick = onComplete,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = dsPrimaryButtonColors()
            ) {
                // Tekst NA `accent` podlozi -> `DS.onAccent` (u `dsPrimaryButtonColors`).
                Text(text = loc("Završi korak"), style = Type.body, fontWeight = FontWeight.SemiBold)
            }
        }
    } else {
        Spacer(Modifier.height(DS.Space.l))
    }
}
