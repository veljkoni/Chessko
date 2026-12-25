package com.veljkoni.chessko

import com.veljkoni.chessko.ui.theme.DialogShape
import com.veljkoni.chessko.ui.theme.DSRowDivider
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locF

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.ImageLoader
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import com.veljkoni.chessko.models.*
import com.veljkoni.chessko.logic.ReviewPosition
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.ui.SettingsView
import com.veljkoni.chessko.ui.ChessClockView
import com.veljkoni.chessko.logic.StockfishEngine
import com.veljkoni.chessko.logic.GameDifficulty
import com.veljkoni.chessko.ui.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.veljkoni.chessko.logic.StockfishLevel
import androidx.compose.runtime.saveable.rememberSaveable
import com.veljkoni.chessko.online.OnlineViewModel
import com.veljkoni.chessko.ui.theme.ChesskoTheme
import com.veljkoni.chessko.logic.Loc
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.viewmodels.GameMode
import com.veljkoni.chessko.viewmodels.GameViewModel
import com.veljkoni.chessko.viewmodels.PuzzleViewModel

class MainActivity : ComponentActivity() {
    // Zivotni ciklus igre preko interneta (parnost sa iOS `scenePhase`): u pozadini se
    // veza gasi (prijatelj vidi „izgubio vezu", serverov limit od 30 minuta pocinje),
    // pri povratku se nastavlja. Nikad ne PRAVI `OnlineViewModel` -- deluje samo ako
    // vec postoji ili postoji sacuvana partija.
    private fun onlineIfAny(): OnlineViewModel? =
        OnlineViewModel.existing()
            ?: if (OnlineViewModel.hasStoredGame(this)) OnlineViewModel.get(application) else null

    override fun onStop() {
        super.onStop()
        // Rotacija/tema/jezik prave aktivnost iznova ali aplikacija ostaje na ekranu:
        // veza i poziv na cekanju moraju da prezive.
        if (!isChangingConfigurations) onlineIfAny()?.appWentToBackground()
    }

    override fun onStart() {
        super.onStart()
        onlineIfAny()?.appBecameActive()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Configure global Coil ImageLoader to support SVGs
        val globalLoader = ImageLoader.Builder(applicationContext)
            .components {
                add(SvgDecoder.Factory())
            }
            .build()
        Coil.setImageLoader(globalLoader)

        // Initialize Stockfish engine in the background
        StockfishEngine.start(applicationContext, "nn-1c0000000000.nnue", "nn-37f18f62d772.nnue")

        // spec § 15: jezik „Sistem" se razresava pri svakom (re)kreiranju aktivnosti.
        SettingsManager.getInstance(applicationContext).reapplyLanguage()

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val settingsManager = remember { SettingsManager.getInstance(context) }
            val isDark = when (settingsManager.colorScheme) {
                "light" -> false
                "dark" -> true
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }

            // Citanje `languageCode` (Compose stanje) gradi temu ponovo kad se jezik promeni.
            val appLanguage = remember(settingsManager.languageCode) { Loc.getLanguage() }

            ChesskoTheme(darkTheme = isDark, languageCode = appLanguage) {
                ThemeSystemBars()
                var languageKey by remember { mutableStateOf(settingsManager.languageCode) }
                // Igra preko interneta: izvan `key(languageKey)` i `rememberSaveable`, da rotacija,
                // promena teme i promena jezika ne sakriju ekran dok `OnlineViewModel.uiOpen` ostaje
                // true (veza bez vidljivog ekrana). Odmah otvorena samo ako postoji sacuvana partija
                // (cita se iz SharedPreferences, `OnlineViewModel` se NE pravi pri pokretanju).
                var showOnline by rememberSaveable { mutableStateOf(OnlineViewModel.hasStoredGame(context)) }

                key(languageKey) {
                // spec § 4: Analiza, Podesavanja i Sat se otvaraju PREKO celog prozora
                // (`ui/FullScreen.kt`), iznad donje trake -- ne kao dijalog ispod nje.
                FullScreenHostLayout {
                    val gameViewModel = remember { GameViewModel(context.applicationContext as Application) }
                    val puzzleViewModel = remember { PuzzleViewModel(context.applicationContext as Application) }

                    // `gameViewModel`/`puzzleViewModel` su `remember`-ovani ovde, NE kroz
                    // `ViewModelStore` -- `onCleared()` im se zato nikad ne izvrsi. Svaki
                    // pravi sopstveni `SoundManager` (nije singleton), pa promena jezika
                    // (`key(languageKey)` odbacuje ceo blok i pravi NOVE modele) bez ovoga
                    // ostavlja stare `SoundPool`-ove procurele do gasenja procesa. Isti
                    // obrazac kao `ChessClockView.kt`/`StepPracticeView.kt`/`StepGameView.kt`
                    // -- vezano za TACNO onaj opseg (`languageKey`) koji te modele pravi, da
                    // se ne oslobodi primerak koji je ekran jos koristi.
                    DisposableEffect(languageKey) {
                        onDispose {
                            gameViewModel.releaseSounds()
                            puzzleViewModel.releaseSounds()
                        }
                    }

                var showSettings by remember { mutableStateOf(false) }
                var showNewGameMenu by remember { mutableStateOf(false) }
                var showColorPicker by remember { mutableStateOf(false) }
                var showChessClock by remember { mutableStateOf(false) }
                // Igra preko interneta: odmah otvorena samo ako postoji sacuvana partija
                // (cita se iz SharedPreferences, `OnlineViewModel` se NE pravi pri pokretanju).
                var showResetConfirm by remember { mutableStateOf(false) }
                var showResignConfirm by remember { mutableStateOf(false) }
                var dismissGameOverOverlay by remember { mutableStateOf(false) }
                var showAnalysis by remember { mutableStateOf(false) }
                var showMoveList by remember { mutableStateOf(false) }
                // Radnja koja ceka potvrdu „Napustiti partiju?" (Nova partija, promena protivnika).
                var pendingNewGame by remember { mutableStateOf<(() -> Unit)?>(null) }

                LaunchedEffect(gameViewModel.gameState.status) {
                    if (gameViewModel.gameState.status is GameStatus.Playing) {
                        dismissGameOverOverlay = false
                    }
                }
                
                // Preload all 12 assets of the active piece style
                LaunchedEffect(Unit) {
                    val pieces = listOf("pawn", "knight", "bishop", "rook", "queen", "king")
                    val colors = listOf("white", "black")
                    val suffix = (PieceStyle.values().find { it.rawValue == settingsManager.pieceStyle }
                        ?: PieceStyle.defaultStyle).assetSuffix?.let { "_$it" } ?: ""
                    for (color in colors) {
                        for (piece in pieces) {
                            val assetPath = "file:///android_asset/pieces/piece_${color}_${piece}$suffix.svg"
                            val request = ImageRequest.Builder(context)
                                .data(assetPath)
                                .build()
                            globalLoader.enqueue(request)
                        }
                    }
                }

                // `PuzzleViewModel` vise ne ucitava dnevni zadatak sam iz svog `init`-a
                // (Faza 6c, Task 7 -- zatvara isti rizik koji je Task 6 zaobisao parametrom
                // `autoLoadDaily`). Mora se pokrenuti eksplicitno, TACNO JEDNOM za zivotni
                // vek ovog `puzzleViewModel`-a -- zato je OVDE, van `when (activeTab)`
                // grane: `puzzleViewModel` je `remember`-ovan na ovom istom nivou (unutar
                // `key(languageKey)`), pa se ovaj efekat ne ponavlja pri prebacivanju
                // tabova, samo pri promeni jezika (kad se ceo primerak ionako pravi iznova).
                // `PuzzleView`-ov sopstveni `LaunchedEffect(Unit) { refreshPersistedProgress() }`
                // (vidi `ui/PuzzleView.kt`) I DALJE radi na svaki povratak na tab -- to je
                // namerno odvojeno: on samo osvezava kes (kvacica, iskljuceni zadaci), ne
                // dira zadatak u toku.
                LaunchedEffect(Unit) { puzzleViewModel.loadDailyPuzzle() }

                var activeTab by remember { mutableStateOf(0) }

                if (showSettings) {
                    FullScreenDestination(onDismiss = { showSettings = false }) {
                        SettingsView(
                            gameViewModel = gameViewModel,
                            onDismiss = { showSettings = false },
                            onLanguageChanged = { languageKey = it }
                        )
                    }
                }

                if (showNewGameMenu) {
                    DSDialogCard(onDismiss = { showNewGameMenu = false }) {
                        DSDialogTitle(loc("Nova igra"))
                        Column(modifier = Modifier.fillMaxWidth()) {
                            NewGameOptionRow(
                                icon = "racunar",
                                title = loc("Igraj protiv računara"),
                                description = loc("Igraj protiv veštačke inteligencije sa izborom boje")
                            ) {
                                showNewGameMenu = false
                                showColorPicker = true
                            }
                            DSRowDivider()
                            NewGameOptionRow(
                                icon = "prijatelj",
                                title = loc("Igraj sa prijateljem"),
                                description = loc("Lokalna igra na istom telefonu sa rotiranjem table")
                            ) {
                                showNewGameMenu = false
                                gameViewModel.newGame(GameMode.LOCAL_FRIEND, PieceColor.WHITE)
                            }
                            DSRowDivider()
                            NewGameOptionRow(
                                icon = "online",
                                title = loc("Igraj preko interneta"),
                                description = null
                            ) {
                                showNewGameMenu = false
                                showOnline = true
                            }
                            DSRowDivider()
                            NewGameOptionRow(
                                icon = "sat",
                                title = loc("Šahovski sat"),
                                description = loc("Šahovski sat sa vremenskim kontrolama")
                            ) {
                                showNewGameMenu = false
                                showChessClock = true
                            }
                        }
                        DSDialogCloseButton(onClick = { showNewGameMenu = false })
                    }
                }

                if (showColorPicker) {
                    DSDialogCard(onDismiss = { showColorPicker = false }) {
                        val start: (PieceColor) -> Unit = { color ->
                            showColorPicker = false
                            gameViewModel.newGame(GameMode.VS_COMPUTER, color)
                        }
                        DSDialogTitle(loc("Izaberi stranu"))
                        Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.m)) {
                            SideOption(loc("Beli"), Modifier.weight(1f), { start(PieceColor.WHITE) }) {
                                DSPieceTile(ChessPiece(PieceType.KING, PieceColor.WHITE), Modifier.fillMaxWidth())
                            }
                            SideOption(
                                loc("Nasumično"), Modifier.weight(1f),
                                { start(if (Math.random() < 0.5) PieceColor.WHITE else PieceColor.BLACK) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(DS.Radius.m))
                                        .background(DS.fill),
                                    contentAlignment = Alignment.Center
                                ) {
                                    DSIcon("nasumicno", size = 32.dp, tint = DS.accent)
                                }
                            }
                            SideOption(loc("Crni"), Modifier.weight(1f), { start(PieceColor.BLACK) }) {
                                DSPieceTile(ChessPiece(PieceType.KING, PieceColor.BLACK), Modifier.fillMaxWidth())
                            }
                        }
                        DSDialogCloseButton(onClick = { showColorPicker = false })
                    }
                }

                if (showMoveList) {
                    MoveListSheet(
                        notations = gameViewModel.gameState.moveNotations,
                        selectedMoveIndex = selectedNotation(gameViewModel),
                        canStepBackward = gameViewModel.canStepBackward,
                        canStepForward = gameViewModel.canStepForward,
                        onStart = { gameViewModel.goToStart() },
                        onEnd = { gameViewModel.goToEnd() },
                        onSelectMove = { openNotation(gameViewModel, it) },
                        onDismiss = { showMoveList = false }
                    )
                }

                if (showOnline) {
                    OnlineGameDestination(onDismiss = { showOnline = false })
                }

                if (showChessClock) {
                    // Polovine sata idu do ivica ekrana (kao iOS), pa sat sam postavlja
                    // insete svom sadrzaju. Crna podloga: svetle ikone statusne trake.
                    FullScreenDestination(
                        onDismiss = { showChessClock = false },
                        background = Color.Black,
                        applySafeDrawingInsets = false
                    ) {
                        ChessClockView(onDismiss = { showChessClock = false })
                    }
                }

                if (showAnalysis) {
                    FullScreenDestination(onDismiss = { showAnalysis = false }) {
                        AnalysisView(viewModel = gameViewModel, onClose = { showAnalysis = false })
                    }
                }

                if (showResetConfirm) {
                    val dismiss = {
                        showResetConfirm = false
                        pendingNewGame = null
                    }
                    AlertDialog(
                        onDismissRequest = dismiss,
                        // Isti tekst kao iOS (obracanje „ti", spec § 3/§ 16).
                        title = { Text(text = loc("Napustiti partiju?"), color = DS.ink, fontWeight = FontWeight.Bold) },
                        text = { Text(text = loc("Partija je u toku. Sigurno želiš da počneš iznova?"), color = DS.ink) },
                        confirmButton = {
                            TextButton(onClick = {
                                val action = pendingNewGame ?: { gameViewModel.newGame(gameViewModel.gameMode, gameViewModel.playerColor) }
                                dismiss()
                                action()
                            }) {
                                // Destruktivna potvrda: tekst-dugme u `DS.danger` (presuda kontrolora).
                                Text(text = loc("Napusti"), color = DS.danger, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = dismiss) {
                                Text(text = loc("Nastavi"), color = DS.accent)
                            }
                        },
                        containerColor = DS.surface,
                        shape = DialogShape
                    )
                }

                if (showResignConfirm) {
                    AlertDialog(
                        onDismissRequest = { showResignConfirm = false },
                        // spec § 5: „Predati partiju?" · „Nastavi" (accent) · „Predaj" (danger, 6,54 / 6,69).
                        title = { Text(text = loc("Predati partiju?"), color = DS.ink, fontWeight = FontWeight.Bold) },
                        confirmButton = {
                            TextButton(onClick = {
                                gameViewModel.resign()
                                showResignConfirm = false
                            }) {
                                Text(text = loc("Predaj"), color = DS.danger, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showResignConfirm = false }) {
                                Text(text = loc("Nastavi"), color = DS.accent)
                            }
                        },
                        containerColor = DS.surface,
                        shape = DialogShape
                    )
                }

                // Ziv bug (Faza 6c, Task 7): GameViewModel je od pocetka postavljao
                // showPromotion = true i cekao izbor figure, a taj izbor nije
                // renderovao NIKO -- promocija pesaka je zauvek blokirala tablu
                // slobodne partije (autoPromoteToQueen je podrazumevano false).
                if (gameViewModel.showPromotion) {
                    PromotionOverlay(gameViewModel)
                }

                // Kraj partije: ishod kao naslov, primarno „Nova igra", sporedno „Analiziraj
                // partiju", „Zatvori" kao tekst-dugme.
                if (gameViewModel.isGameOver && !dismissGameOverOverlay) {
                    DSDialogCard(onDismiss = { dismissGameOverOverlay = true }) {
                        DSDialogTitle(getStatusMessage(gameViewModel))
                        Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                            DSDialogButton(loc("Nova igra"), primary = true) {
                                dismissGameOverOverlay = true
                                showNewGameMenu = true
                            }
                            if (canAnalyzeGame(gameViewModel)) {
                                DSDialogButton(loc("Analiziraj partiju"), primary = false) {
                                    dismissGameOverOverlay = true
                                    showAnalysis = true
                                }
                            }
                            DSDialogCloseButton(onClick = { dismissGameOverOverlay = true })
                        }
                    }
                }

                // spec § 4: donja traka ispod 840 dp, `NavigationRail` od 840 dp.
                val useRail = useNavigationRail()
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        if (!useRail) {
                            ChesskoNavigationBar(
                                selected = ChesskoTab.entries[activeTab],
                                onSelect = { activeTab = it.ordinal }
                            )
                        }
                    }
                ) { innerPadding ->
                    // Pozadina ekrana -- ravna DS.ground umesto fiksnog tamnog gradijenta
                    // (brief Task-a 2: "pozadina ekrana -> DS.ground"), da bi svetla tema
                    // stvarno posvetlila i ovaj deo ekrana.
                    val layoutDirection = LocalLayoutDirection.current
                    Row(modifier = Modifier.fillMaxSize().background(DS.ground)) {
                    if (useRail) {
                        // Rail sam nosi insete svoje (pocetne) ivice i vertikale.
                        ChesskoNavigationRail(
                            selected = ChesskoTab.entries[activeTab],
                            onSelect = { activeTab = it.ordinal }
                        )
                    }
                    // Scena na Putu ide ispod statusne trake, pa taj tab sam ostavlja vrh.
                    // Uz rail ne ide: sat bi stajao pola nad scenom, pola nad railom.
                    val sceneInset =
                        if (activeTab == ChesskoTab.PATH.ordinal && !useRail) innerPadding.calculateTopPadding() else 0.dp
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(
                                PaddingValues(
                                    start = if (useRail) 0.dp else innerPadding.calculateStartPadding(layoutDirection),
                                    top = innerPadding.calculateTopPadding() - sceneInset,
                                    bottom = innerPadding.calculateBottomPadding(),
                                    end = innerPadding.calculateEndPadding(layoutDirection)
                                )
                            )
                    ) {
                        when (activeTab) {
                            0 -> {
                                val configuration = LocalConfiguration.current
                                val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                                // spec § 13: tablet = prozor >= 600 x 480 dp (telefon u pejzazu nije).
                                val isTablet = isTabletWindow()

                                val activeTheme = remember(settingsManager.boardTheme) {
                                    BoardTheme.values().find { it.rawValue == settingsManager.boardTheme } ?: BoardTheme.CLASSIC
                                }
                                val activeStyle = remember(settingsManager.pieceStyle) {
                                    PieceStyle.values().find { it.rawValue == settingsManager.pieceStyle } ?: PieceStyle.defaultStyle
                                }

                                val topColor = if (gameViewModel.isFlipped) PieceColor.WHITE else PieceColor.BLACK
                                val bottomColor = if (gameViewModel.isFlipped) PieceColor.BLACK else PieceColor.WHITE

                                // „Nova partija" / promena protivnika: uz potvrdu ako je partija u toku
                                // (isti uslov kao iOS `handleNewGameSelection`).
                                val requestNewGame: (() -> Unit) -> Unit = { action ->
                                    val inProgress = !gameViewModel.isGameOver && gameViewModel.gameState.moveNotations.isNotEmpty()
                                    if (inProgress) {
                                        pendingNewGame = action
                                        showResetConfirm = true
                                    } else {
                                        action()
                                    }
                                }

                                val opponentRow: @Composable () -> Unit = {
                                    GameOpponentRow(
                                        viewModel = gameViewModel,
                                        color = topColor,
                                        pieceStyle = activeStyle,
                                        onPlayFriend = {
                                            requestNewGame { gameViewModel.newGame(GameMode.LOCAL_FRIEND, PieceColor.WHITE) }
                                        },
                                        onPlayComputer = {
                                            requestNewGame { showColorPicker = true }
                                        }
                                    )
                                }
                                val turnHeader: @Composable (Boolean) -> Unit = { large ->
                                    GameTurnHeader(gameViewModel, bottomColor, activeStyle, large)
                                }
                                val actionBar: @Composable () -> Unit = {
                                    GameActionBar(
                                        canUndo = gameViewModel.canUndo,
                                        canResign = gameViewModel.canResign,
                                        onUndo = { gameViewModel.undo() },
                                        onResign = { showResignConfirm = true },
                                        moreItems = listOf(
                                            MoreMenuItem(
                                                label = loc("Podeli"),
                                                icon = "podeli",
                                                enabled = gameViewModel.gameState.moveNotations.isNotEmpty()
                                            ) {
                                                val pgn = gameViewModel.generatePGN()
                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, pgn)
                                                    putExtra(Intent.EXTRA_SUBJECT, loc("Chessko partija"))
                                                }
                                                context.startActivity(Intent.createChooser(sendIntent, loc("Podeli partiju")))
                                            },
                                            MoreMenuItem(label = loc("Nova partija"), icon = "ponovo") {
                                                // Isto kao iOS `.restart`: `newGame` (ne `resetGame`), jer samo
                                                // on pokrece racunar kad igrac igra crnima.
                                                requestNewGame { gameViewModel.newGame(gameViewModel.gameMode, gameViewModel.playerColor) }
                                            },
                                            MoreMenuItem(
                                                label = loc("Analiza"),
                                                icon = "analiza",
                                                enabled = canAnalyzeGame(gameViewModel)
                                            ) { showAnalysis = true }
                                        )
                                    )
                                }
                                val stepControls: @Composable (Modifier) -> Unit = { mod ->
                                    MoveStepControls(
                                        canStepBackward = gameViewModel.canStepBackward,
                                        canStepForward = gameViewModel.canStepForward,
                                        onStart = { gameViewModel.goToStart() },
                                        onBack = { gameViewModel.stepBackward() },
                                        onForward = { gameViewModel.stepForward() },
                                        onEnd = { gameViewModel.goToEnd() },
                                        modifier = mod
                                    )
                                }
                                val newGameButton: @Composable () -> Unit = {
                                    DSBarButton("plus", loc("Nova igra")) { showNewGameMenu = true }
                                }
                                val settingsButton: @Composable () -> Unit = {
                                    DSBarButton("podesavanja", loc("Podešavanja")) { showSettings = true }
                                }
                                val evalWidth = if (gameViewModel.showEvalBar) GameEvalBarWidth + GameEvalBarSpacing else 0.dp
                                val board: @Composable (Dp) -> Unit = { boardSize ->
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        if (gameViewModel.showEvalBar) {
                                            EvalBar(
                                                evaluation = gameViewModel.evaluationScore,
                                                mateIn = gameViewModel.evaluationMateIn,
                                                isFlipped = gameViewModel.isFlipped,
                                                modifier = Modifier.size(width = GameEvalBarWidth, height = boardSize)
                                            )
                                            Spacer(modifier = Modifier.width(GameEvalBarSpacing))
                                        }
                                        BoardView(
                                            board = gameViewModel.displayState.board,
                                            isFlipped = gameViewModel.isFlipped,
                                            selectedPosition = if (gameViewModel.isReviewing) null else gameViewModel.selectedPosition,
                                            legalMoves = if (gameViewModel.isReviewing) emptyList() else gameViewModel.legalMovesForSelected,
                                            lastMove = gameViewModel.displayLastMove,
                                            gameStatus = gameViewModel.displayState.status,
                                            boardTheme = activeTheme,
                                            pieceStyle = activeStyle,
                                            showCoordinates = settingsManager.showCoordinates,
                                            showLastMoveHighlight = settingsManager.showLastMoveHighlight,
                                            showLegalMoves = settingsManager.showLegalMoves,
                                            // Ravna tabla bez uglova i okvira na svakom rasporedu
                                            // ovog ekrana (isto kao iOS), i kad ne ide do ivice.
                                            fullBleed = true,
                                            onTap = { pos -> gameViewModel.tap(pos) },
                                            modifier = Modifier.size(boardSize)
                                        )
                                    }
                                }
                                if (isLandscape) {
                                    // Tabla i panel 400 kao par, vrhovi poravnati. U panelu: traka,
                                    // protivnik, ko je na potezu, cela lista, akcije na dnu table. Kad
                                    // gornji deo ne staje (nizak telefon), skroluje on, a akcije ostaju.
                                    // Pregled partije: na tabletu ispod liste, na telefonu u traci.
                                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                        val boardSize = boardSide(
                                            maxWidth, maxHeight, isTablet, isLandscape = true,
                                            phoneHeightReserve = DS.Space.s * 2
                                        )
                                        val gap = if (isTablet) 28.dp else DS.Space.l
                                        val panelWidth = (maxWidth - boardSize - evalWidth - gap * 3)
                                            .coerceIn(0.dp, TabletPanelWidth)
                                        val hasMoves = gameViewModel.totalReviewMoves > 0
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(vertical = if (isTablet) DS.Space.xl else DS.Space.s),
                                            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            board(boardSize)
                                            Column(modifier = Modifier.width(panelWidth).height(boardSize)) {
                                                DSScreenBar(
                                                    horizontalPadding = 0.dp,
                                                    leading = newGameButton,
                                                    title = {
                                                        if (!isTablet && hasMoves) stepControls(Modifier.widthIn(max = 220.dp).fillMaxWidth())
                                                    },
                                                    trailing = settingsButton
                                                )
                                                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                                                    val area = maxHeight
                                                    val density = LocalDensity.current
                                                    var panelTopPx by remember { mutableIntStateOf(0) }
                                                    val listHeight = (area - with(density) { panelTopPx.toDp() })
                                                        .coerceAtLeast(MoveRowHeight * 2)
                                                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                                        Column(modifier = Modifier.onSizeChanged { panelTopPx = it.height }) {
                                                            Spacer(modifier = Modifier.height(if (isTablet) DS.Space.l else 0.dp))
                                                            opponentRow()
                                                            Spacer(modifier = Modifier.height(if (isTablet) 26.dp else DS.Space.s))
                                                            turnHeader(isTablet)
                                                            Spacer(modifier = Modifier.height(if (isTablet) 20.dp else 6.dp))
                                                        }
                                                        MoveHistoryView(
                                                            notations = gameViewModel.gameState.moveNotations,
                                                            selectedMoveIndex = selectedNotation(gameViewModel),
                                                            onSelectMove = { openNotation(gameViewModel, it) },
                                                            modifier = Modifier.height(listHeight)
                                                        )
                                                    }
                                                }
                                                if (isTablet && hasMoves) {
                                                    stepControls(Modifier.fillMaxWidth().padding(top = DS.Space.s))
                                                }
                                                Spacer(modifier = Modifier.height(if (isTablet) DS.Space.l else DS.Space.xs))
                                                actionBar()
                                            }
                                        }
                                    }
                                } else {
                                    // Od vrha: traka, protivnik, tabla, ko je na potezu, red poteza,
                                    // akcije. Traka stoji, ostalo skroluje samo kad ne staje (vrlo velik
                                    // tekst). Velicinu table i razmake daje `BoardSizing.gamePortrait`.
                                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                        // Izmerene visine blokova (bez razmaka): red akcija ostaje na
                                        // ekranu i kad je tekst visi nego sto je racunato.
                                        val blockHeights = remember { mutableStateMapOf<String, Int>() }
                                        val measuredBlocks = with(LocalDensity.current) { blockHeights.values.sum().toDp() }
                                        fun Modifier.measured(block: String) = onSizeChanged { blockHeights[block] = it.height }

                                        val layout = gamePortrait(
                                            maxWidth, maxHeight, isTablet, measuredBlocks,
                                            enlargedText = LocalDensity.current.fontScale > 1f,
                                            phoneSideInset = evalWidth / 2
                                        )
                                        val boardSize = layout.side.dp
                                        val chrome = layout.chrome
                                        // Tablet: kolona siroka kao tabla (sa eval trakom).
                                        val columnWidth = if (isTablet) boardSize + evalWidth else maxWidth
                                        val margin = if (isTablet) 0.dp else 20.dp

                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            DSScreenBar(
                                                modifier = Modifier.width(columnWidth),
                                                height = chrome.bar.dp,
                                                horizontalPadding = if (isTablet) 0.dp else 18.dp,
                                                leading = newGameButton,
                                                trailing = settingsButton
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .width(columnWidth)
                                                    .weight(1f)
                                                    .verticalScroll(rememberScrollState()),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = chrome.opponentTop.dp, bottom = chrome.opponentBottom.dp)
                                                        .padding(horizontal = margin)
                                                        .measured("opponent")
                                                ) { opponentRow() }
                                                board(boardSize)
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = chrome.turnTop.dp, bottom = chrome.turnBottom.dp)
                                                        .padding(horizontal = margin)
                                                        .measured("turn")
                                                ) { turnHeader(false) }
                                                MoveRibbon(
                                                    notations = gameViewModel.gameState.moveNotations,
                                                    selectedMoveIndex = selectedNotation(gameViewModel),
                                                    canStepBackward = gameViewModel.canStepBackward,
                                                    canStepForward = gameViewModel.canStepForward,
                                                    onBack = { gameViewModel.stepBackward() },
                                                    onForward = { gameViewModel.stepForward() },
                                                    onOpenList = { showMoveList = true },
                                                    modifier = Modifier.measured("ribbon")
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = chrome.actionsTop.dp, bottom = chrome.actionsBottom.dp)
                                                        .padding(horizontal = if (isTablet) 0.dp else DS.Space.l)
                                                        .measured("actions")
                                                ) { actionBar() }
                                            }
                                        }
                                    }
                                }
                            }
                            1 -> {
                                PuzzleView(viewModel = puzzleViewModel)
                            }
                            2 -> {
                                PathView(topInset = sceneInset)
                            }
                        }
                    }
                    } // Row (rail + sadrzaj)
                }
                } // FullScreenHostLayout
            }
        }
    }
    }
}

// ── Igra (spec § 5) — delovi ekrana ───────────────────────────────────────────

/** Sirina i razmak eval trake pored table. */
private val GameEvalBarWidth = 6.dp
private val GameEvalBarSpacing = 6.dp

@Composable
private fun NewGameOptionRow(
    icon: String,
    title: String,
    description: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = DS.Space.m),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DSIcon(icon, tint = DS.accent)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = DS.ink, style = Type.body, fontWeight = FontWeight.SemiBold)
            if (description != null) Text(text = description, color = DS.inkMuted, style = Type.caption)
        }
    }
}

/** Izbor strane: plocica i natpis kao jedno dugme. */
@Composable
private fun SideOption(
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
    tile: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(DS.Radius.m))
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.s)
    ) {
        tile()
        Text(
            text = label,
            color = DS.ink,
            style = Type.body,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

private fun isComputerSide(viewModel: GameViewModel, color: PieceColor): Boolean =
    viewModel.gameMode == GameMode.VS_COMPUTER && color != viewModel.playerColor

private fun isActiveSide(viewModel: GameViewModel, color: PieceColor): Boolean =
    viewModel.gameState.currentTurn == color && !viewModel.isGameOver && !viewModel.isReviewing

/** Priblizan Elo za drugi red protivnika (isti brojevi kao iOS). `null` = ne prikazuje se. */
private fun opponentElo(difficulty: GameDifficulty, level: StockfishLevel): String? = when (difficulty) {
    GameDifficulty.BEGINNER -> "500"
    GameDifficulty.EASY -> "900"
    GameDifficulty.MEDIUM -> "1300"
    GameDifficulty.HARD -> "1700"
    GameDifficulty.STOCKFISH -> when (level) {
        StockfishLevel.BEGINNER -> "1320"
        StockfishLevel.CASUAL -> "1600"
        StockfishLevel.INTERMEDIATE -> "1900"
        StockfishLevel.ADVANCED -> "2200"
        StockfishLevel.EXPERT -> "2600"
        StockfishLevel.MAXIMUM -> null
    }
}

/** „Srednje, oko 1300". Rejting se izostavlja kad ga nema (Stockfish „Maksimalno"). */
private fun opponentSubtitle(viewModel: GameViewModel): String {
    val label = viewModel.difficulty.label
    val elo = opponentElo(viewModel.difficulty, viewModel.stockfishLevel) ?: return label
    return label + ", " + loc("oko %@").replace("%@", elo)
}

/**
 * Protivnik (gore): ime, drugi red „Srednje, oko 1300" i strelica; tap otvara izbor
 * protivnika i nivoa. Ko je na potezu pise u `GameTurnHeader`-u. Promena nivoa vazi
 * odmah; promena protivnika pokrece novu partiju (uz potvrdu ako je partija u toku).
 */
@Composable
private fun GameOpponentRow(
    viewModel: GameViewModel,
    color: PieceColor,
    pieceStyle: PieceStyle,
    onPlayFriend: () -> Unit,
    onPlayComputer: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val computer = isComputerSide(viewModel, color)
    val subtitle = if (computer) opponentSubtitle(viewModel) else null
    val side = if (color == PieceColor.BLACK) loc("igra crnima") else loc("igra belima")

    Box {
        DSPlayerRow(
            color = color,
            name = getPlayerName(viewModel, color),
            pieceStyle = pieceStyle,
            isComputer = computer,
            subtitle = subtitle,
            subtitleDescription = subtitle?.let { "$it, $side" },
            isActive = isActiveSide(viewModel, color),
            materialAdvantage = getMaterialAdvantage(viewModel.gameState, color),
            capturedPieces = if (color == PieceColor.WHITE) viewModel.gameState.capturedByWhite else viewModel.gameState.capturedByBlack,
            showsChevron = true,
            onClick = { menuOpen = true }
        )
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = DS.surface,
            shape = DialogShape
        ) {
            val itemColors = MenuDefaults.itemColors(
                textColor = DS.ink,
                leadingIconColor = DS.ink,
                trailingIconColor = DS.accent
            )
            if (viewModel.gameMode == GameMode.VS_COMPUTER) {
                GameDifficulty.values().forEach { diff ->
                    val selected = viewModel.difficulty == diff
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = diff.title,
                                style = Type.body,
                                color = if (selected) DS.accent else DS.ink,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        trailingIcon = if (selected) {
                            { DSIcon("kvacica", size = 20.dp) }
                        } else null,
                        onClick = {
                            viewModel.difficulty = diff
                            menuOpen = false
                        },
                        colors = itemColors
                    )
                }
                // Stockfish nivo, kad je izabran Stockfish (paritet sa iOS menijem).
                if (viewModel.difficulty == GameDifficulty.STOCKFISH) {
                    DSRowDivider()
                    StockfishLevel.values().forEach { level ->
                        val selected = viewModel.stockfishLevel == level
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = loc(level.label),
                                    style = Type.body,
                                    color = if (selected) DS.accent else DS.ink,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            trailingIcon = if (selected) {
                                { DSIcon("kvacica", size = 20.dp) }
                            } else null,
                            onClick = {
                                viewModel.stockfishLevel = level
                                menuOpen = false
                            },
                            colors = itemColors
                        )
                    }
                }
                DSRowDivider()
                DropdownMenuItem(
                    text = { Text(text = loc("Igraj sa prijateljem"), style = Type.body) },
                    leadingIcon = { DSIcon("prijatelj") },
                    onClick = {
                        menuOpen = false
                        onPlayFriend()
                    },
                    colors = itemColors
                )
            } else {
                DropdownMenuItem(
                    text = { Text(text = loc("Igraj protiv računara"), style = Type.body) },
                    leadingIcon = { DSIcon("racunar") },
                    onClick = {
                        menuOpen = false
                        onPlayComputer()
                    },
                    colors = itemColors
                )
            }
        }
    }
}

/** Ko je na potezu; u pregledu „Potez N od M", na kraju ishod. */
private fun turnTitle(viewModel: GameViewModel): String = when {
    viewModel.isReviewing ->
        if (viewModel.currentReviewMoveIndex == 0) loc("Početna pozicija")
        else locF("Potez %d od %d", viewModel.currentReviewMoveIndex, viewModel.totalReviewMoves)
    viewModel.isGameOver -> getStatusMessage(viewModel)
    viewModel.gameMode == GameMode.LOCAL_FRIEND ->
        if (viewModel.gameState.currentTurn == PieceColor.WHITE) loc("Beli je na potezu") else loc("Crni je na potezu")
    viewModel.gameState.currentTurn == viewModel.playerColor -> loc("Ti si na potezu")
    else -> loc("Računar razmišlja")
}

/** Izabran potez u listi (broj poteza sa spiska); `null` = ziva partija. */
private fun selectedNotation(viewModel: GameViewModel): Int? = viewModel.viewingMoveIndex?.let {
    ReviewPosition.toNotation(it, viewModel.totalReviewMoves, viewModel.gameState.moveNotations.size)
}

private fun openNotation(viewModel: GameViewModel, selected: Int) = viewModel.goToMove(
    ReviewPosition.toHistory(selected, viewModel.totalReviewMoves, viewModel.gameState.moveNotations.size)
)

/** „Poslednji potez: La7" — za poziciju koja je na tabli; prazno na pocetnoj. */
private fun lastMoveText(viewModel: GameViewModel): String {
    val notations = viewModel.gameState.moveNotations
    val played = ReviewPosition.toNotation(viewModel.currentReviewMoveIndex, viewModel.totalReviewMoves, notations.size)
    val notation = notations.getOrNull(played - 1) ?: return ""
    return loc("Poslednji potez: %@").replace("%@", notation)
}

/**
 * Naslov ispod table i podaci igraca na dnu: uzete figure, prednost, procena (kad je
 * eval ukljucen).
 */
@Composable
private fun GameTurnHeader(
    viewModel: GameViewModel,
    color: PieceColor,
    pieceStyle: PieceStyle,
    large: Boolean
) {
    DSTurnHeader(
        title = turnTitle(viewModel),
        pieceStyle = pieceStyle,
        subtitle = lastMoveText(viewModel),
        inCheck = !viewModel.isReviewing && viewModel.gameState.status is GameStatus.Check,
        isThinking = viewModel.isThinking && !viewModel.isReviewing,
        large = large,
        capturedPieces = if (color == PieceColor.WHITE) viewModel.gameState.capturedByWhite else viewModel.gameState.capturedByBlack,
        materialAdvantage = getMaterialAdvantage(viewModel.gameState, color),
        evaluation = if (viewModel.showEvalBar) evaluationOf(viewModel.evaluationScore, viewModel.evaluationMateIn) else null
    )
}
