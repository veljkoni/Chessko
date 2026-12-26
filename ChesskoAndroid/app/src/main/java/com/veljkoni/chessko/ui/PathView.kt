package com.veljkoni.chessko.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ErrorResult
import coil.request.ImageRequest
import com.veljkoni.chessko.logic.FigureState
import com.veljkoni.chessko.logic.GreatGameLibrary
import com.veljkoni.chessko.logic.HumanOpponent
import com.veljkoni.chessko.logic.LessonRepository
import com.veljkoni.chessko.logic.PathProgress
import com.veljkoni.chessko.logic.ProgressStore
import com.veljkoni.chessko.logic.StepState
import com.veljkoni.chessko.logic.Loc
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locPlural
import com.veljkoni.chessko.logic.locF
import com.veljkoni.chessko.models.ChessPiece
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.models.Chapter
import com.veljkoni.chessko.models.CurriculumStep
import com.veljkoni.chessko.models.PieceType
import com.veljkoni.chessko.models.StepKind
import com.veljkoni.chessko.models.loadCurriculum
import com.veljkoni.chessko.ui.theme.ButtonShape
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.LocalChesskoColors
import com.veljkoni.chessko.ui.theme.Type
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Odluka o tome gde korak vodi stoji na JEDNOM mestu. Razmazana po UI-ju, ona
 * se razilazi sa prikazom: iOS je tu imao bug u kome su vezba, test i partija
 * izgledali aktivno i vodili na PRAZAN EKRAN.
 *
 * `null` znaci da korak nije podrzan -- red tada pise „Uskoro" i NIJE
 * dodirljiv, umesto da se otvori u prazno.
 */
sealed class StepRoute {
    data class Lesson(val lessonId: String, val stepId: String) : StepRoute()
    data class Practice(val step: CurriculumStep) : StepRoute()
    data class Game(
        val difficulty: String, val startFEN: String?, val opponent: HumanOpponent?, val stepId: String
    ) : StepRoute()
    data class Great(val gameId: String, val stepId: String) : StepRoute()
}

fun routeFor(step: CurriculumStep): StepRoute? = when (val k = step.kind) {
    is StepKind.Lesson -> StepRoute.Lesson(k.lessonId, step.id)
    // `test` se od `practice`-a razlikuje SAMO po toleranciji na gresku, koju
    // `StepPracticeView`/`PuzzleViewModel` citaju direktno iz `step.kind` — ista
    // ruta za oba.
    is StepKind.Practice -> StepRoute.Practice(step)
    is StepKind.Test -> StepRoute.Practice(step)
    // `routeFor` od Task-a 7 vise ni za jedan tip koraka ne vraca `null` sa
    // isporucenim kurikulumom — poglavlja sa `game` korakom su prohodna.
    is StepKind.Game -> StepRoute.Game(k.difficulty, k.startFEN, k.opponent, step.id)
    is StepKind.GreatGame -> StepRoute.Great(k.gameId, step.id)
}

/**
 * Ekran „Put": tamna scena sa po jednom figurom za svako poglavlje, ispod nje lista
 * poglavlja, a trenutno je otvoreno sa koracima. Isti raspored kao iOS `PathView`.
 *
 * `topInset` je visina statusne trake kad scena ide ISPOD nje; ekrani koraka je
 * dobijaju kao razmak, pa stoje gde i pre. 0 = vec je ostavljena (sirok prozor).
 */
@Composable
fun PathView(modifier: Modifier = Modifier, topInset: Dp = 0.dp) {
    val context = LocalContext.current
    val store = remember { ProgressStore.getInstance(context) }
    val curriculum = remember { loadCurriculum(context) }
    // Isti repozitorijum koji `LessonDetailView` koristi da otvori lekciju --
    // ovde samo cita naslov, da red koraka ne pise golo „Lekcija".
    val lessonRepo = remember { LessonRepository(context) }
    val greatGames = remember { GreatGameLibrary.getInstance(context) }

    // Naslovi poglavlja i lekcija stizu iz JSON-a vec prevedeni -- NE kroz loc().
    // Pun kod ("zh-Hans"): skraceno "zh" bi kineskom korisniku dalo engleski naslov.
    val fileLang = Loc.fileLanguageCode()

    // Cita `store.snapshot`, pa se scena i lista same prekrste kad se korak zavrsi
    // na drugom ekranu i korisnik se vrati.
    val states = store.stepStates(curriculum)

    var route by remember { mutableStateOf<StepRoute?>(null) }
    // Iznad `when`-a: ekran koraka zamenjuje listu, a posle povratka lista mora da
    // stoji na istom mestu, sa istim otvorenim poglavljima.
    val scroll = rememberScrollState()
    var opened by rememberSaveable { mutableStateOf(emptyList<String>()) }

    // Nema NavHost-a (projekat nema androidx.navigation i nece je dobiti).
    // Ruta je obicno stanje, a ekran koraka zamenjuje listu.
    route?.let { r ->
        // Sistemsko „nazad" vraca na listu, isto kao dugme u koraku. Lekcija ima svoj.
        BackHandler { route = null }
        Box(modifier = modifier.fillMaxSize().padding(top = topInset)) {
            when (r) {
                is StepRoute.Lesson -> LessonDetailView(
                    lessonId = r.lessonId,
                    onClose = { route = null },
                    onComplete = { store.completeStep(r.stepId); route = null }
                )
                is StepRoute.Practice -> StepPracticeView(step = r.step, onClose = { route = null })
                is StepRoute.Game -> StepGameView(
                    difficulty = r.difficulty,
                    startFEN = r.startFEN,
                    stepId = r.stepId,
                    opponent = r.opponent,
                    onClose = { route = null }
                )
                is StepRoute.Great -> greatGames.games.find { it.id == r.gameId }?.let { game ->
                    GreatGameView(
                        game,
                        onFinished = { store.completeStep(r.stepId) },
                        onClose = { route = null }
                    )
                }
            }
        }
        return
    }

    fun done(chapter: Chapter) = chapter.steps.count { states[it.id] == StepState.COMPLETED }

    // Prvi korak koji nije zavrsen (isti izbor kao iOS `nextStep`); `null` = put je predjen.
    val nextId = curriculum.allStepIds.firstOrNull { states[it] == StepState.AVAILABLE }

    val topInsetPx = with(LocalDensity.current) { topInset.toPx() }
    var sceneHeight by remember { mutableIntStateOf(0) }
    val sceneScrolledAway by remember(topInsetPx) {
        derivedStateOf { sceneHeight > 0 && scroll.value >= sceneHeight - topInsetPx }
    }
    // Svetle ikone statusne trake samo dok je iza njih scena. Kad ode (skrol, korak,
    // drugi tab), prate temu.
    if (topInset > 0.dp) {
        SystemBarAppearance(
            lightBackground = sceneScrolledAway && !LocalChesskoColors.current.isDark,
            statusBarOnly = true
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(scroll)) {
            // Poglavlje bez svoje figure se izostavlja — ostala zadrzavaju svoje.
            val figures = PathProgress.figures(curriculum.chapters.map { done(it) }, curriculum.chapters.map { it.steps.size })
            fun shelf(part: Int) = curriculum.chapters.zip(figures).mapNotNull { (chapter, state) ->
                if (chapter.part != part) null else PathProgress.figureFor(chapter.id)?.let {
                    PathFigure(ChessPiece(it, if (part == 1) PieceColor.WHITE else PieceColor.BLACK), state)
                }
            }
            // Druga polica se pojavi tek kad je prva puna.
            val first = shelf(1)
            val second = shelf(2)
            val showsSecond = second.isNotEmpty() && first.all { it.state == FigureState.EARNED }
            val visible = if (showsSecond) first + second else first
            val goal = store.dailyGoal
            PathScene(
                title = loc("Tvoj put"),
                subtitle = locPlural(
                    "%d od %d figura", visible.size,
                    visible.count { it.state == FigureState.EARNED }, visible.size
                ) + ", " + locPlural("%d dana zaredom", store.currentStreak),
                goalText = if (goal.countsPuzzles) locPlural("Danas: %d / %d zadatak", goal.goal, goal.done, goal.goal)
                else locPlural("Danas: %d / %d korak", goal.goal, goal.done, goal.goal),
                goalMet = store.goalMetToday,
                figures = if (showsSecond) second else first,
                finished = if (showsSecond) first else emptyList(),
                topInset = topInset,
                modifier = Modifier.onSizeChanged { sceneHeight = it.height }
            )

            Column(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = PathMaxColumnWidth)
                    .fillMaxWidth()
                    .padding(horizontal = PathSidePadding, vertical = DS.Space.s)
            ) {
                if (nextId == null) PathComplete()
                // Predjen prvi deo je jedan red, da se tekuce poglavlje vidi bez skrolovanja.
                val firstPartDone = curriculum.chapters.any { it.part > 1 } &&
                    curriculum.chapters.all { it.part > 1 || done(it) == it.steps.size }
                val showsPartOne = PartOneKey in opened
                if (firstPartDone) {
                    ChapterHeader(
                        title = loc("Prvi deo"),
                        trailing = loc("Završeno"),
                        chevronOpen = showsPartOne,
                        modifier = Modifier.clickable(
                            onClickLabel = if (showsPartOne) loc("Sakrij korake") else loc("Prikaži korake"),
                            onClick = { opened = if (showsPartOne) opened - PartOneKey else opened + PartOneKey }
                        )
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(DS.line))
                }
                curriculum.chapters.forEachIndexed { index, chapter ->
                    if (index > 0 && curriculum.chapters[index - 1].part != chapter.part) {
                        Text(
                            text = loc("Drugi deo"), color = DS.ink, style = Type.title,
                            modifier = Modifier.padding(top = DS.Space.xl, bottom = DS.Space.xs).semantics { heading() }
                        )
                    }
                    if (!firstPartDone || chapter.part > 1 || showsPartOne) ChapterSection(
                        title = chapterTitle(chapter, fileLang),
                        steps = chapter.steps,
                        states = states,
                        done = done(chapter),
                        nextId = nextId,
                        nextNumber = curriculum.allStepIds.indexOf(nextId) + 1,
                        isOpened = chapter.id in opened,
                        isLast = index == curriculum.chapters.lastIndex,
                        stepTitle = { stepTitle(it, lessonRepo, greatGames, fileLang) },
                        onToggle = { opened = if (chapter.id in opened) opened - chapter.id else opened + chapter.id },
                        onOpen = { step -> routeFor(step)?.let { route = it } }
                    )
                }
            }
        }
        // Kad scena ode, lista ne prolazi kroz sat i bateriju.
        if (sceneScrolledAway && topInset > 0.dp) {
            Box(Modifier.fillMaxWidth().height(topInset).background(DS.ground))
        }
    }
}

/** Pun kod jezika, pa osnovni, pa engleski (iOS: `PathView.title(of:)`). */
private fun chapterTitle(chapter: Chapter, language: String): String =
    listOf(language, language.substringBefore('-'), "en")
        .firstNotNullOfOrNull { chapter.title[it]?.ifEmpty { null } } ?: chapter.id

/** Najveca sirina kolone Puta (tablet, kolona do 720, centrirana). */
private val PathMaxColumnWidth = 720.dp
private val PathSidePadding = 20.dp

/** PRIVREMENO, za probu: u debug verziji drugi deo moze da se otvori i pre reda. Ukloniti pre spajanja. */
@Composable
private fun isOpenForTrial(steps: List<CurriculumStep>): Boolean {
    val context = LocalContext.current
    val debug = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
    val part2 = remember { loadCurriculum(context).chapters.filter { it.part > 1 }.flatMap { it.steps }.map { it.id }.toSet() }
    return debug && steps.any { it.id in part2 }
}
/** Kljuc reda „Prvi deo" medju otvorenim poglavljima. */
private const val PartOneKey = "part-1"

/** Uz vrlo velik tekst stanje i dugme idu ispod naslova, inace se reci lome. */
private val stackedRows: Boolean
    @Composable @ReadOnlyComposable get() = LocalDensity.current.fontScale >= 1.5f

// ── Scena sa figurama ─────────────────────────────────────────────────────────

private class PathFigure(val piece: ChessPiece, val state: FigureState)

/**
 * Boje scene su fiksne: podloga je ista tamna u obe teme, pa i sve na njoj. Cuva ih
 * `ContrastTest.pathSceneTextMeetsAA`. iOS: `PathScene` u `PathView.swift`.
 */
internal object PathSceneColors {
    val ink = Color(0xFFEEF1F7)
    val inkSoft = Color(0xFFC3C9D6)
    val success = Color(0xFF6FCF97)
    val glow = Color(0xFFE0B252)
    val silhouette = Color(0xFF45516F)
    val wallInner = Color(0xFF2B4078)
    val wallMiddle = Color(0xFF131B38)
    val wallOuter = Color(0xFF0B1022)
    val floorTop = Color(0xFF0A0F20)
    val floorBottom = Color(0xFF070A17)
}

/** Velicina figure na slici (telefon). */
private val SceneFigureSize = 62.dp
private val SceneFloorHeight = 64.dp
/** Visina scene ispod statusne trake (slika: 276 sa trakom od 54). Raste sa tekstom. */
private val SceneMinHeight = 222.dp

@Composable
private fun PathScene(
    title: String,
    subtitle: String,
    goalText: String,
    goalMet: Boolean,
    figures: List<PathFigure>,
    /** Osvojene figure prvog dela, na polici iza; prazno dok se prvi deo igra. */
    finished: List<PathFigure>,
    topInset: Dp,
    modifier: Modifier = Modifier
) {
    val goalState = if (goalMet) loc("Cilj za danas je ispunjen") else loc("Cilj za danas nije ispunjen")
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = "$title. $subtitle. $goalText"
                stateDescription = goalState
                heading()
            }
    ) {
        // Na telefonu kao na slici; smanjuju se samo kad sest kolona ne staje, a
        // rastu na tabletu (telefon u pejzazu nema visine za to).
        val column = (maxWidth.coerceAtMost(PathMaxColumnWidth) - DS.Space.m * 2) / maxOf(figures.size, finished.size, 1)
        val largest = if (isTabletWindow()) (column * 0.75f).coerceIn(SceneFigureSize, 88.dp) else SceneFigureSize
        val figureSize = largest.coerceAtMost(column + 2.dp)
        val floorHeight = maxOf(SceneFloorHeight, SceneFloorHeight * (figureSize / SceneFigureSize))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind { drawSceneBackdrop(floorHeight.toPx()) }
                .padding(top = topInset)
                .heightIn(min = SceneMinHeight)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = PathMaxColumnWidth)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.padding(start = PathSidePadding, end = PathSidePadding, top = 6.dp, bottom = if (finished.isEmpty()) DS.Space.m else DS.Space.xl),
                verticalArrangement = Arrangement.spacedBy(DS.Space.xs)
            ) {
                Text(text = title, color = PathSceneColors.ink, style = Type.serif(37.sp))
                Text(text = subtitle, color = PathSceneColors.inkSoft, style = Type.body)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = goalText, color = PathSceneColors.inkSoft, style = Type.body,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (goalMet) DSIcon("kvacica", size = 16.dp, tint = PathSceneColors.success)
                }
            }
            Column {
                if (finished.isNotEmpty()) BackShelf(finished, figureSize * 0.74f)
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = DS.Space.m)) {
                    figures.forEach { figure ->
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            SceneFigure(figure, figureSize, floorHeight)
                        }
                    }
                }
            }
        }
    }
}

/** Polica iza: manje figure na tankoj dasci koja se gubi ka krajevima. */
@Composable
private fun BackShelf(figures: List<PathFigure>, size: Dp) {
    Column(modifier = Modifier.fillMaxWidth().padding(start = DS.Space.m, end = DS.Space.m, bottom = DS.Space.l)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            figures.forEach { figure ->
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                    SceneFigure(figure, size, floorHeight = null)
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(2.dp).background(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, PathSceneColors.silhouette, PathSceneColors.silhouette, Color.Transparent)
                )
            )
        )
    }
}

/** Zid sa svetlom iza figura i tamniji pod ispod njih. */
private fun DrawScope.drawSceneBackdrop(floorHeight: Float) {
    val floorTop = size.height - floorHeight
    // Elipsa 70 % × 90 % scene sa centrom na 38 % / 78 %: krug razvucen po visini.
    val center = Offset(size.width * 0.38f, size.height * 0.78f)
    val radius = size.width * 0.7f
    val stretch = size.height * 0.9f / radius
    clipRect(bottom = floorTop) {
        scale(scaleX = 1f, scaleY = stretch, pivot = center) {
            drawRect(
                brush = Brush.radialGradient(
                    0f to PathSceneColors.wallInner,
                    0.58f to PathSceneColors.wallMiddle,
                    1f to PathSceneColors.wallOuter,
                    center = center,
                    radius = radius
                ),
                topLeft = Offset(0f, center.y - center.y / stretch),
                size = Size(size.width, size.height / stretch)
            )
        }
    }
    drawRect(
        brush = Brush.verticalGradient(
            listOf(PathSceneColors.floorTop, PathSceneColors.floorBottom),
            startY = floorTop, endY = size.height
        ),
        topLeft = Offset(0f, floorTop),
        size = Size(size.width, floorHeight)
    )
}

/**
 * Figura i njen odraz. Uvek staklene figure iz aplikacije, bez obzira na izabran
 * stil: osvojena je svetlija, trenutna ima topao sjaj, ostale su siluete. Nista se ne
 * animira; sjaj se zamuti jednom, pri ucitavanju, i dalje je obicna slika.
 */
@Composable
private fun SceneFigure(figure: PathFigure, size: Dp, floorHeight: Dp?) {
    val file = getAssetName(figure.piece, PieceStyle.GLASS) + ".svg"
    // Bitmapa, a ne `AsyncImage`: ista slika daje figuru, sjaj i odraz.
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val state = figure.state
    val glowRadius = with(LocalDensity.current) { 9.dp.toPx() }
    var glow by remember { mutableStateOf<SceneGlow?>(null) }
    val image by produceState<ImageBitmap?>(null, file, pixels, state) {
        val request = ImageRequest.Builder(context).data("file:///android_asset/pieces/$file").size(pixels)
            .allowHardware(false).build()   // hardverska bitmapa ne da svoju siluetu za sjaj
        val result = context.imageLoader.execute(request)
        if (result is ErrorResult) Log.w("PathScene", "Figura $file nije ucitana", result.throwable)
        val bitmap = result.drawable?.toBitmap()
        glow = if (state == FigureState.CURRENT && bitmap != null) {
            withContext(Dispatchers.Default) { sceneGlow(bitmap, glowRadius) }
        } else null
        value = bitmap?.asImageBitmap()
    }
    Column {
        // `required`: na uskom telefonu je figura za 2 dp sira od svoje kolone, pa bi je
        // `size` stisnuo i odvojio od poda, a sjaj je crtan za punu velicinu.
        Canvas(modifier = Modifier.requiredSize(size)) {
            val bitmap = image ?: return@Canvas
            when (state) {
                FigureState.EARNED -> drawFigure(bitmap, colorFilter = EarnedLight)
                FigureState.CURRENT -> {
                    glow?.let { drawImage(it.image, topLeft = it.topLeft) }
                    drawFigure(bitmap)
                }
                FigureState.LOCKED -> drawFigure(bitmap, alpha = 0.75f, colorFilter = SilhouetteTint)
            }
        }
        if (floorHeight != null) Canvas(   // polica iza nema odraz
            modifier = Modifier
                .requiredSize(width = size, height = floorHeight)
                .graphicsLayer {
                    alpha = if (state == FigureState.LOCKED) 0.05f else 0.28f
                    // Bez zasebnog sloja bi `DstIn` izbrisao i pod ispod odraza.
                    compositingStrategy = CompositingStrategy.Offscreen
                }
        ) {
            val bitmap = image ?: return@Canvas
            val side = this.size.width
            scale(scaleX = 1f, scaleY = -1f, pivot = Offset(side / 2, side / 2)) {
                drawFigure(bitmap)
            }
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Black, 0.55f to Color.Transparent,
                    startY = 0f, endY = side
                ),
                blendMode = BlendMode.DstIn
            )
        }
    }
}

/** Zamucena silueta u zlatnoj boji; `topLeft` je negativan, sjaj prelazi ivice figure. */
private class SceneGlow(val image: ImageBitmap, val topLeft: Offset)

private fun sceneGlow(figure: Bitmap, radius: Float): SceneGlow {
    val offset = IntArray(2)
    val blur = Paint().apply { maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL) }
    val alpha = figure.extractAlpha(blur, offset)
    val colored = Bitmap.createBitmap(alpha.width, alpha.height, Bitmap.Config.ARGB_8888)
    AndroidCanvas(colored).drawBitmap(alpha, 0f, 0f, Paint().apply { color = PathSceneColors.glow.toArgb() })
    return SceneGlow(colored.asImageBitmap(), Offset(offset[0].toFloat(), offset[1].toFloat()))
}

/** Slika figure preko kvadrata sirine crteza, od vrha. */
private fun DrawScope.drawFigure(image: ImageBitmap, alpha: Float = 1f, colorFilter: ColorFilter? = null) {
    val side = size.width.roundToInt()
    drawImage(
        image, dstSize = IntSize(side, side), alpha = alpha, colorFilter = colorFilter,
        filterQuality = FilterQuality.Medium
    )
}

private val EarnedLight = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(1.22f, 1.22f, 1.22f, 1f) })
private val SilhouetteTint = ColorFilter.tint(PathSceneColors.silhouette)

// ── Poglavlja ─────────────────────────────────────────────────────────────────

@Composable
private fun PathComplete() {
    Row(
        modifier = Modifier.padding(vertical = DS.Space.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m)
    ) {
        DSIcon("kvacica", tint = DS.success)
        Text(text = loc("Ceo put je pređen!"), color = DS.ink, style = Type.heading)
    }
}

/**
 * Trenutno poglavlje je uvek otvoreno; poglavlje sa zavrsenim koracima se otvara
 * dodirom, da korak moze da se ponovi; ostala su samo red.
 */
@Composable
private fun ChapterSection(
    title: String,
    steps: List<CurriculumStep>,
    states: Map<String, StepState>,
    done: Int,
    nextId: String?,
    nextNumber: Int,
    isOpened: Boolean,
    isLast: Boolean,
    stepTitle: (CurriculumStep) -> String,
    onToggle: () -> Unit,
    onOpen: (CurriculumStep) -> Unit
) {
    val total = steps.size
    val isCurrent = steps.any { it.id == nextId }
    val trial = isOpenForTrial(steps)
    val isOpen = isCurrent || ((done > 0 || trial) && isOpened)

    val current = loc("Trenutno poglavlje")
    val locked = loc("Zaključano")

    when {
        isCurrent -> ChapterHeader(
            title = title,
            trailing = locF("%d od %d", done, total),
            trailingColor = DS.warning,
            trailingWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics(mergeDescendants = true) {
                heading()
                stateDescription = current
            }
        )
        done > 0 || trial -> ChapterHeader(
            title = title,
            trailing = if (done == total) loc("Završeno") else locF("%d od %d", done, total),
            chevronOpen = isOpen,
            modifier = Modifier.clickable(
                onClickLabel = if (isOpen) loc("Sakrij korake") else loc("Prikaži korake"),
                onClick = onToggle
            )
        )
        else -> ChapterHeader(
            title = title,
            titleColor = DS.inkMuted,
            trailing = locPlural("%d koraka", total),
            // Poglavlje bez koraka nije zakljucano, samo je prazno.
            modifier = Modifier.semantics(mergeDescendants = true) { if (total > 0) stateDescription = locked }
        )
    }

    if (isOpen) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .clip(RoundedCornerShape(DS.Radius.l))
                .background(DS.surface)
                .padding(vertical = DS.Space.xs)
        ) {
            steps.forEachIndexed { index, step ->
                if (index > 0) {
                    Box(Modifier.padding(horizontal = StepSidePadding).fillMaxWidth().height(1.dp).background(DS.line))
                }
                StepRow(
                    step = step,
                    title = stepTitle(step),
                    state = states[step.id] ?: StepState.LOCKED,
                    number = if (step.id == nextId) nextNumber else null,
                    onClick = { onOpen(step) }
                )
            }
        }
    } else if (!isLast) {
        // Ispod otvorenog poglavlja razdvaja sam blok, kao na slici.
        Box(Modifier.fillMaxWidth().height(1.dp).background(DS.line))
    }
}

@Composable
private fun ChapterHeader(
    title: String,
    trailing: String,
    modifier: Modifier = Modifier,
    titleColor: Color = DS.ink,
    trailingColor: Color = DS.inkMuted,
    trailingWeight: FontWeight = FontWeight.Normal,
    chevronOpen: Boolean? = null
) {
    val trailingContent: @Composable (Modifier) -> Unit = { mod ->
        Text(text = trailing, color = trailingColor, style = Type.footnote, fontWeight = trailingWeight, modifier = mod)
    }
    val chevron: @Composable (Modifier) -> Unit = { mod ->
        if (chevronOpen != null) {
            DSIcon("dole", modifier = mod.rotate(if (chevronOpen) 180f else 0f), size = 14.dp, tint = DS.inkMuted)
        }
    }
    if (stackedRows) {
        Column(
            modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(DS.Space.xs)
        ) {
            Text(text = title, color = titleColor, style = Type.section)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                trailingContent(Modifier)
                chevron(Modifier)
            }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s)
        ) {
            Text(text = title, color = titleColor, style = Type.section, modifier = Modifier.weight(1f).alignByBaseline())
            trailingContent(Modifier.alignByBaseline())
            chevron(Modifier.align(Alignment.CenterVertically))
        }
    }
}

// ── Koraci ────────────────────────────────────────────────────────────────────

private val StepSidePadding = 14.dp

/**
 * Naslov koraka. Lekcija dobija SVOJ naslov iz JSON-a (isti
 * `LessonRepository.lesson(...)` obrazac kao `LessonDetailView`) umesto golog
 * „Lekcija"; stize vec preveden i NE ide kroz `loc()`.
 */
private fun stepTitle(
    step: CurriculumStep, lessonRepo: LessonRepository, greatGames: GreatGameLibrary, fileLang: String
): String =
    when (val k = step.kind) {
        is StepKind.Lesson -> lessonRepo.lesson(k.lessonId, fileLang)?.title ?: loc("Lekcija")
        is StepKind.Practice -> loc("Vežba")
        is StepKind.Test -> loc("Test")
        is StepKind.Game -> if (k.startFEN == null) loc("Partija") else loc("Dobij završnicu")
        is StepKind.GreatGame -> greatGames.games.find { it.id == k.gameId }?.let { greatGames.text(it).title }
            ?: loc("Poznata partija")
    }

private fun stepSubtitle(step: CurriculumStep): String = when (val k = step.kind) {
    is StepKind.Lesson -> loc("Lekcija")
    is StepKind.Practice -> locPlural("%d zadataka", k.count)
    is StepKind.Test -> locPlural("%d zadataka", k.count)
    is StepKind.Game -> k.opponent?.let { "${it.displayName}, ${it.ratingText}" } ?: loc("Protiv Chesska")
    is StepKind.GreatGame -> loc("Poznata partija")
}

private fun stepIcon(step: CurriculumStep): String = when (step.kind) {
    is StepKind.Lesson -> "lekcija"
    is StepKind.Practice, is StepKind.Test -> "vezba"
    is StepKind.Game -> "igra"
    is StepKind.GreatGame -> "savet"
}

/**
 * Red koraka. `number` (redni broj na celom Putu) ima samo trenutni korak: on nosi
 * „Nastavi", a broj se cuje samo u citacu ekrana.
 *
 * Klik SAMO ako korak nije zakljucan I ima rutu — vidi doc iznad `routeFor`.
 */
@Composable
private fun StepRow(
    step: CurriculumStep,
    title: String,
    state: StepState,
    number: Int?,
    onClick: () -> Unit
) {
    val locked = state == StepState.LOCKED && !isOpenForTrial(listOf(step))
    val hasRoute = routeFor(step) != null
    val subtitle = stepSubtitle(step)
    val text = "$title, $subtitle"
    val description = if (number != null && hasRoute) locF("Nastavi, korak %d, %s", number, text) else text
    val stateLabel = when (state) {
        StepState.LOCKED -> loc("Zaključano")
        StepState.COMPLETED -> loc("Završeno")
        StepState.AVAILABLE -> if (hasRoute) null else loc("Uskoro")   // inace je vec u opisu
    }

    val heading: @Composable (Modifier) -> Unit = { mod ->
        Row(
            modifier = mod,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            DSIcon(stepIcon(step), size = 22.dp, tint = if (locked) DS.inkMuted else DS.accent)
            Column {
                Text(
                    text = title,
                    color = if (locked) DS.inkMuted else DS.ink,
                    style = Type.body,
                    fontWeight = FontWeight.SemiBold
                )
                Text(text = subtitle, color = DS.inkMuted, style = Type.footnote)
            }
        }
    }
    val row = Modifier
        .fillMaxWidth()
        .then(if (!locked && hasRoute) Modifier.clickable(onClick = onClick) else Modifier)
        .semantics(mergeDescendants = true) {
            contentDescription = description
            stateLabel?.let { stateDescription = it }
        }
        .heightIn(min = 48.dp)
        .padding(horizontal = StepSidePadding, vertical = 11.dp)

    if (stackedRows && state == StepState.AVAILABLE) {
        Column(modifier = row, verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            heading(Modifier.fillMaxWidth())
            StepStatus(state, hasRoute)
        }
    } else {
        Row(
            modifier = row,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.m)
        ) {
            heading(Modifier.weight(1f))
            StepStatus(state, hasRoute)
        }
    }
}

@Composable
private fun StepStatus(state: StepState, hasRoute: Boolean) {
    when (state) {
        StepState.COMPLETED -> DSIcon("kvacica", size = 20.dp, tint = DS.success)
        StepState.LOCKED -> DSIcon("katanac", size = 18.dp, tint = DS.inkMuted)
        StepState.AVAILABLE -> if (hasRoute) {
            Box(
                modifier = Modifier
                    .clip(ButtonShape)
                    .background(DS.accent)
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 18.dp, vertical = DS.Space.xs),
                contentAlignment = Alignment.Center
            ) {
                Text(text = loc("Nastavi"), color = DS.onAccent, style = Type.body, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Text(text = loc("Uskoro"), color = DS.inkMuted, style = Type.footnote)
        }
    }
}
