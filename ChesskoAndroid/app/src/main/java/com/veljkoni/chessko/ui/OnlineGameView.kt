package com.veljkoni.chessko.ui

import android.app.Application
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import com.veljkoni.chessko.logic.BoardSizing
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.models.GameStatus
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.online.OnlineCloseConfirm
import com.veljkoni.chessko.online.OnlineLink
import com.veljkoni.chessko.online.OnlineNotice
import com.veljkoni.chessko.online.OnlineResult
import com.veljkoni.chessko.online.OnlineState
import com.veljkoni.chessko.online.OnlineViewModel
import com.veljkoni.chessko.ui.theme.ButtonShape
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.DialogShape
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.ui.theme.dsPrimaryButtonColors
import com.veljkoni.chessko.ui.theme.dsSecondaryButtonColors
import com.veljkoni.chessko.viewmodels.GameViewModel

// Igra preko interneta (Android strana iOS `OnlineGameView`): JEDNO celoekransko
// odrediste za ceo tok -- lobi (`OnlineLobbyView`) dok nema partije, tabla dok
// traje, rezultat posle kraja. Otvaranje zove `open()`, zatvaranje `close()`.
// Masina i veza zive u `OnlineViewModel`; ovde se samo crta. Ovaj ekran je jedino
// mesto (uz `MainActivity` kad postoji sacuvana partija) koje sme da napravi
// `OnlineViewModel`.

/**
 * Odrediste. Pozivalac drzi `if (show) OnlineGameDestination(onDismiss = { show = false })`.
 * Zatvaranje usred partije pita „Predati partiju?" (ili, bez veze, kaze da partija ceka).
 */
@Composable
fun OnlineGameDestination(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val vm = remember { OnlineViewModel.get(app) }
    val game = vm.game

    var showCloseConfirm by remember { mutableStateOf(false) }
    // Varijanta potvrde zatvaranja, zamrznuta pri otvaranju dijaloga.
    var closeConfirm by remember { mutableStateOf(OnlineCloseConfirm.GAME_WAITS) }
    var showResignConfirm by remember { mutableStateOf(false) }
    var showAnalysis by remember { mutableStateOf(false) }

    DisposableEffect(vm) {
        vm.destinationShowing = true
        vm.open()
        // Samo oznaka da ekran nestaje; veza se NE gasi (rotacija u lobiju ne sme da
        // izgubi poziv na cekanju) -- gasi je `close()` kroz izricito zatvaranje.
        onDispose { vm.destinationShowing = false }
    }

    // Obavestenje se prikazuje ~4 s pa se brise (isto kao iOS).
    LaunchedEffect(vm.notice) {
        if (vm.notice != null) {
            delay(4000)
            vm.notice = null
        }
    }

    val state = vm.state
    val isPlaying = state is OnlineState.Playing
    val showsBoard = when (state) {
        is OnlineState.Playing, is OnlineState.Ended -> true
        OnlineState.Idle, OnlineState.Connecting -> vm.hasActiveGame
        else -> false
    }

    val closeNow = {
        vm.close()
        onDismiss()
    }
    val requestClose = {
        if (isPlaying) {
            closeConfirm = OnlineCloseConfirm.of(game.onlineCanMove, vm.isTimedGame)
            showCloseConfirm = true
        } else {
            closeNow()
        }
    }

    FullScreenDestination(onDismiss = requestClose) {
        if (showsBoard) {
            OnlineGameContent(
                vm = vm,
                game = game,
                onResign = { showResignConfirm = true },
                onAnalyze = { showAnalysis = true },
                onClose = closeNow,
                onRequestClose = requestClose
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                OnlineTitleBar(onClose = requestClose, height = 52.dp)
                OnlineLobbyView(vm = vm, modifier = Modifier.weight(1f))
            }
        }
        if (game.showPromotion && showsBoard) PromotionOverlay(game)

        if (showAnalysis) {
            FullScreenDestination(onDismiss = { showAnalysis = false }) {
                AnalysisView(input = remember { game.analysisInput }, onClose = { showAnalysis = false })
            }
        }
    }

    // Zatvaranje usred partije: predaja se nudi samo dok je veza ziva; inace bi
    // `resign` bio tihi no-op a ekran bi se zatvorio. Bez veze partija ceka
    // (sacuvana je; prijatelj vidi „izgubio vezu"). Varijanta je zamrznuta pri otvaranju:
    // veza koja se vrati dok je dijalog otvoren ne sme pretvoriti „Zatvori" u „Predaj".
    if (showCloseConfirm) {
        val offersResign = closeConfirm == OnlineCloseConfirm.RESIGN
        AlertDialog(
            onDismissRequest = { showCloseConfirm = false },
            title = {
                Text(
                    // U partiji na vreme „Partija će te čekati." nije tačno: sat i dalje teče.
                    text = when (closeConfirm) {
                        OnlineCloseConfirm.RESIGN -> loc("Predati partiju?")
                        OnlineCloseConfirm.GAME_WAITS -> loc("Partija će te čekati.")
                        OnlineCloseConfirm.CLOCK_RUNS -> loc("Sat i dalje teče.")
                    },
                    color = DS.ink,
                    style = Type.section
                )
            },
            confirmButton = {
                if (offersResign) {
                    TextButton(onClick = {
                        showCloseConfirm = false
                        // Veza je u medjuvremenu pala: bez predaje, partija ceka.
                        if (closeConfirm.resignsOnConfirm(game.onlineCanMove)) vm.resign()
                        closeNow()
                    }) { Text(text = loc("Predaj"), color = DS.danger, fontWeight = FontWeight.Bold) }
                } else {
                    TextButton(onClick = {
                        showCloseConfirm = false
                        closeNow()
                    }) { Text(text = loc("Zatvori"), color = DS.accent, fontWeight = FontWeight.Bold) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseConfirm = false }) {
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
            title = { Text(text = loc("Predati partiju?"), color = DS.ink, style = Type.section) },
            confirmButton = {
                TextButton(onClick = {
                    showResignConfirm = false
                    vm.resign()
                }) { Text(text = loc("Predaj"), color = DS.danger, fontWeight = FontWeight.Bold) }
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
}

/** Traka: naslov (zaglavlje za citac ekrana) i „zatvori" desno. */
@Composable
private fun OnlineTitleBar(
    onClose: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 18.dp
) {
    DSScreenBar(
        modifier = modifier,
        height = height,
        horizontalPadding = horizontalPadding,
        leading = {},
        title = {
            Text(
                text = loc("Igraj preko interneta"),
                color = DS.ink,
                style = Type.heading,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.semantics { heading() }
            )
        },
        trailing = { DSBarButton("zatvori", loc("Zatvori"), onClose) }
    )
}

/**
 * Isti raspored kao Igra: traka, protivnik, tabla, ti, stanje, potezi, akcije. U
 * pejzazu tabla levo, a desno panel sa celom listom poteza (spec, ekran 10).
 */
@Composable
private fun OnlineGameContent(
    vm: OnlineViewModel,
    game: GameViewModel,
    onResign: () -> Unit,
    onAnalyze: () -> Unit,
    onClose: () -> Unit,
    onRequestClose: () -> Unit
) {
    val context = LocalContext.current
    val settings = remember { SettingsManager.getInstance(context) }
    val activeTheme = remember(settings.boardTheme) {
        BoardTheme.values().find { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC
    }
    val activeStyle = remember(settings.pieceStyle) {
        PieceStyle.values().find { it.rawValue == settings.pieceStyle } ?: PieceStyle.defaultStyle
    }
    val isTablet = isTabletWindow()
    val density = LocalDensity.current
    val interactive = game.onlineCanMove && game.onlineResult == null && !game.isGameOver
    val ended = vm.state is OnlineState.Ended
    // Red igraca ima stalnu najmanju visinu („Na potezu" dolazi i odlazi), a traka stanja
    // je stalna, pa poruke ne pomeraju tablu. Obe rastu sa velicinom teksta.
    val rowHeight = maxOf(BoardSizing.OnlineChrome.ROW_HEIGHT.dp, with(density) { BoardSizing.OnlineChrome.ROW_HEIGHT.sp.toDp() })
    val statusHeight = maxOf(BoardSizing.OnlineChrome.STATUS_HEIGHT.dp, with(density) { BoardSizing.OnlineChrome.STATUS_HEIGHT.sp.toDp() })
    val ribbonHeight = BoardSizing.OnlineChrome.RIBBON_HEIGHT.dp
    var opponentHeight by remember { mutableStateOf(0.dp) }
    var actionsHeight by remember { mutableStateOf(0.dp) }
    var playerHeight by remember { mutableStateOf(0.dp) }
    // Dugmad na kraju partije (Nova partija; Analiziraj i Zatvori).
    var endHeight by remember { mutableStateOf(48.dp * 2 + DS.Space.s) }
    var panelTopHeight by remember { mutableStateOf(0.dp) }

    val board: @Composable (Dp, Boolean) -> Unit = { side, fullBleed ->
        BoardView(
            board = game.gameState.board,
            isFlipped = game.isFlipped,
            selectedPosition = game.selectedPosition,
            legalMoves = game.legalMovesForSelected,
            lastMove = game.lastMove,
            gameStatus = game.gameState.status,
            boardTheme = activeTheme,
            pieceStyle = activeStyle,
            showCoordinates = settings.showCoordinates,
            showLastMoveHighlight = settings.showLastMoveHighlight,
            showLegalMoves = settings.showLegalMoves,
            fullBleed = fullBleed,
            onTap = { pos -> if (interactive) game.tap(pos) },
            modifier = Modifier
                .size(side)
                .alpha(if (interactive || game.isGameOver) 1f else 0.6f)
                .testTag("online.board")
        )
    }
    val friend: @Composable () -> Unit = { FriendCard(vm, game, activeStyle, Modifier.heightIn(min = rowHeight)) }
    val me: @Composable () -> Unit = { MyCard(vm, game, activeStyle, Modifier.heightIn(min = rowHeight)) }
    // Ponuda remija zauzme i traku stanja i red poteza, pa akcije ostaju na mestu.
    val playing = vm.state as? OnlineState.Playing
    val showsDrawOffer = playing != null && playing.drawOfferedByOpponent && !vm.updateRequired &&
        connectionText(playing) == null

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            val side = boardSide(maxWidth, maxHeight, isTablet, isLandscape = true, phoneHeightReserve = DS.Space.s * 2)
            val gap = if (isTablet) 28.dp else DS.Space.l
            val panelWidth = minOf(TabletPanelWidth, maxWidth - side - gap * 3).coerceAtLeast(0.dp)
            val fullBleed = side >= maxWidth - 0.5.dp
            Row(
                modifier = Modifier.fillMaxSize().padding(vertical = if (isTablet) DS.Space.xl else DS.Space.s),
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Top
            ) {
                board(side, fullBleed)
                Column(modifier = Modifier.width(panelWidth).height(side)) {
                    OnlineTitleBar(onClose = onRequestClose, height = 48.dp, horizontalPadding = 0.dp)
                    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        val area = maxHeight
                        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            Column(
                                modifier = Modifier.onSizeChanged { panelTopHeight = with(density) { it.height.toDp() } },
                                verticalArrangement = Arrangement.spacedBy(DS.Space.s)
                            ) {
                                friend()
                                me()
                                if (ended) {
                                    EndedArea(vm, game, onAnalyze, onClose)
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().heightIn(min = statusHeight),
                                        contentAlignment = Alignment.Center
                                    ) { OnlineStatusArea(vm, game) }
                                }
                                Spacer(modifier = Modifier.height(DS.Space.xs))
                            }
                            MoveHistoryView(
                                notations = game.gameState.moveNotations,
                                modifier = Modifier.height(maxOf(MoveRowHeight * 2, area - panelTopHeight))
                            )
                        }
                    }
                    if (!ended) OnlineActions(vm, game, onResign)
                }
            }
        } else {
            val measured = maxOf(rowHeight, opponentHeight) * 2 + statusHeight + ribbonHeight +
                maxOf(48.dp, actionsHeight)
            val layout = BoardSizing.portrait(
                maxWidth.value, maxHeight.value, isTablet,
                BoardSizing.OnlineChrome.REGULAR, BoardSizing.OnlineChrome.TIGHT,
                measured.value, enlargedText = density.fontScale > 1f
            )
            val chrome = layout.chrome
            val side = layout.side.dp
            val screenHeight = maxHeight
            val fullBleed = side >= maxWidth - 0.5.dp
            val columnWidth = if (isTablet) side else maxWidth
            val margin = if (isTablet) 0.dp else 20.dp
            val actionsMargin = if (isTablet) 0.dp else DS.Space.l

            Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                OnlineTitleBar(
                    onClose = onRequestClose,
                    height = (chrome.bar - 4f).dp,
                    modifier = Modifier
                        .padding(top = DS.Space.xs)
                        .then(if (isTablet) Modifier.widthIn(max = maxOf(columnWidth, 480.dp)) else Modifier)
                )
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.width(columnWidth),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Mera je POSLE razmaka: sadrzaj bez njih, pa izbor rasporeda ne zavisi
                        // od rasporeda koji je vec izabran.
                        Box(
                            modifier = Modifier
                                .padding(top = chrome.opponentTop.dp, bottom = chrome.opponentBottom.dp)
                                .padding(horizontal = margin)
                                .onSizeChanged { opponentHeight = with(density) { it.height.toDp() } }
                        ) { friend() }
                        board(side, fullBleed)
                        Box(
                            modifier = Modifier
                                .padding(top = chrome.playerTop.dp, bottom = chrome.playerBottom.dp)
                                .padding(horizontal = margin)
                                .onSizeChanged { playerHeight = with(density) { it.height.toDp() } }
                        ) { me() }
                        val ribbon: @Composable () -> Unit = {
                            MoveRibbon(notations = game.gameState.moveNotations, selectedMoveIndex = null)
                        }
                        if (ended) {
                            // Na kratkom telefonu red poteza ustupa mesto dugmadima, tabla ostaje.
                            val showsEndRibbon = BoardSizing.onlineEndShowsRibbon(
                                screenHeight.value, side.value, chrome,
                                rows = (maxOf(rowHeight, opponentHeight) + maxOf(rowHeight, playerHeight)).value,
                                buttons = endHeight.value
                            )
                            if (showsEndRibbon) ribbon()
                            Box(
                                modifier = Modifier
                                    .padding(top = BoardSizing.ONLINE_END_TOP.dp, bottom = chrome.actionsBottom.dp)
                                    .padding(horizontal = actionsMargin)
                                    .onSizeChanged { endHeight = with(density) { it.height.toDp() } }
                            ) { EndedArea(vm, game, onAnalyze, onClose) }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = if (showsDrawOffer) statusHeight + ribbonHeight else statusHeight)
                                    .padding(horizontal = margin),
                                contentAlignment = Alignment.Center
                            ) { OnlineStatusArea(vm, game) }
                            if (!showsDrawOffer) ribbon()
                            Box(
                                modifier = Modifier
                                    .padding(top = chrome.actionsTop.dp, bottom = chrome.actionsBottom.dp)
                                    .padding(horizontal = actionsMargin)
                                    .onSizeChanged { actionsHeight = with(density) { it.height.toDp() } }
                            ) { OnlineActions(vm, game, onResign) }
                        }
                    }
                }
            }
        }
    }
}

// ── Igraci ───────────────────────────────────────────────────────────────────

private fun isActive(game: GameViewModel, color: PieceColor): Boolean =
    game.gameState.currentTurn == color && !game.isGameOver && game.onlineResult == null

private fun isInCheck(game: GameViewModel, color: PieceColor): Boolean =
    (game.gameState.status as? GameStatus.Check)?.color == color

private fun captured(game: GameViewModel, color: PieceColor) =
    if (color == PieceColor.WHITE) game.gameState.capturedByWhite else game.gameState.capturedByBlack

@Composable
private fun FriendCard(vm: OnlineViewModel, game: GameViewModel, pieceStyle: PieceStyle, modifier: Modifier) {
    val color = if (game.playerColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
    val active = isActive(game, color)
    DSPlayerRow(
        color = color,
        name = loc("Prijatelj"),
        pieceStyle = pieceStyle,
        modifier = modifier,
        status = if (active) PlayerCardStatus.ToMove(inCheck = isInCheck(game, color)) else null,
        isActive = active,
        materialAdvantage = getMaterialAdvantage(game.gameState, color),
        capturedPieces = captured(game, color),
        trailing = { OnlineClockText(vm, color, active) }
    )
}

@Composable
private fun MyCard(vm: OnlineViewModel, game: GameViewModel, pieceStyle: PieceStyle, modifier: Modifier) {
    val color = game.playerColor
    val active = isActive(game, color)
    val result = (vm.state as? OnlineState.Ended)?.result
    val status: PlayerCardStatus? = when {
        result != null -> PlayerCardStatus.Result(
            when (result) {
                OnlineResult.I_RESIGNED, OnlineResult.OPPONENT_RESIGNED, OnlineResult.BOARD -> getStatusMessage(game)
                OnlineResult.DRAW_AGREED -> loc("Remi – dogovor.")
                OnlineResult.ABORTED -> loc("Partija je prekinuta.")
                OnlineResult.I_FLAGGED -> loc("Isteklo ti je vreme.")
                OnlineResult.OPPONENT_FLAGGED -> loc("Prijatelju je isteklo vreme.")
                OnlineResult.FIRST_MOVE_EXPIRED -> loc("Partija je prekinuta jer prvi potez nije odigran.")
            }
        )
        active -> PlayerCardStatus.ToMove(inCheck = isInCheck(game, color))
        else -> null
    }
    DSPlayerRow(
        color = color,
        name = loc("Ti"),
        pieceStyle = pieceStyle,
        modifier = modifier,
        status = status,
        isActive = active,
        materialAdvantage = getMaterialAdvantage(game.gameState, color),
        capturedPieces = captured(game, color),
        trailing = { OnlineClockText(vm, color, active) }
    )
}

/**
 * Sat strane u redu igraca. Crta se samo dok partija sa satom TRAJE (`Playing`), a
 * osvezava na 100 ms samo tada; bez sata nema nijedne periodicne rekompozicije.
 * Lokalna nula je samo `0:00` — nista ne reaguje, kraj dolazi od servera (`flag`).
 */
@Composable
private fun OnlineClockText(vm: OnlineViewModel, color: PieceColor, active: Boolean) {
    if (!vm.isTimedGame || vm.state !is OnlineState.Playing) return
    val now = rememberOnlineNowMs()
    val ms = vm.displayedMs(color, now) ?: return
    Text(
        text = OnlineViewModel.clockText(ms),
        color = if (ms < 10_000) DS.danger else if (active) DS.ink else DS.inkMuted,
        style = Type.clock(Type.number.fontSize),
        maxLines = 1,
        modifier = Modifier.testTag("online.clock.$color")
    )
}

/** Monotono vreme (ms) koje se menja na 100 ms dok je pozivalac u kompoziciji. */
@Composable
private fun rememberOnlineNowMs(): Long {
    var now by remember { mutableLongStateOf(OnlineViewModel.nowMs()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = OnlineViewModel.nowMs()
            delay(100)
        }
    }
    return now
}

@Composable
private fun FirstMoveLine(vm: OnlineViewModel, game: GameViewModel) {
    if (!vm.isTimedGame || game.gameState.currentTurn != game.playerColor) return
    val state = vm.state as? OnlineState.Playing ?: return
    if (state.clock?.wire?.firstMoveMs == null) return
    val now = rememberOnlineNowMs()
    val ms = vm.firstMoveMsLeft(now) ?: return
    FitText(
        text = loc("Odigraj prvi potez: %@").replace("%@", OnlineViewModel.clockText(ms)),
        style = Type.body.copy(color = if (ms < 10_000) DS.danger else DS.ink, fontWeight = FontWeight.SemiBold),
        modifier = Modifier.fillMaxWidth().testTag("online.firstMove")
    )
}

// ── Traka stanja ──────────────────────────────────────────────────────────────

@Composable
private fun StatusLine(text: String, showsProgress: Boolean, maxLines: Int = 2) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showsProgress) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = DS.inkMuted)
        FitText(
            text = text,
            style = Type.body.copy(color = DS.inkMuted),
            maxLines = maxLines,
            modifier = Modifier.weight(1f, fill = false).testTag("online.status")
        )
    }
}

private fun connectionText(state: OnlineState.Playing): String? = when {
    state.link == OnlineLink.RECONNECTING -> loc("Ponovo se povezujem…")
    state.opponentAway -> loc("Prijatelj je izgubio vezu, čekam…")
    else -> null
}

/** Tekst koji se smanjuje umesto da se lomi preko [maxLines] redova. */
@Composable
private fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1) {
    BasicText(
        text = text,
        style = style.copy(textAlign = TextAlign.Center),
        maxLines = maxLines,
        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = style.fontSize, stepSize = 1.sp),
        modifier = modifier
    )
}

/** Stanje partije koja traje (ili se nastavlja). Kraj crta [EndedArea]. */
@Composable
private fun OnlineStatusArea(vm: OnlineViewModel, game: GameViewModel) {
    val state = vm.state
    // Server trazi noviju verziju: trajna poruka umesto beskrajnog „Povezujem…".
    if (state !is OnlineState.Ended && vm.updateRequired) {
        StatusLine(loc("Za igru preko interneta potrebna je novija verzija aplikacije."), showsProgress = false)
        return
    }
    when (state) {
        is OnlineState.Playing -> {
            val connection = connectionText(state)
            val notice = vm.notice?.takeIf { it != OnlineNotice.CODE_TAKEN }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DS.Space.xs)
            ) {
                FirstMoveLine(vm, game)
                // Uz red za prvi potez svaka poruka staje u jedan red.
                val lines = if (vm.isTimedGame && game.gameState.currentTurn == game.playerColor &&
                    state.clock?.wire?.firstMoveMs != null) 1 else 2
                when {
                    connection != null -> StatusLine(connection, showsProgress = true, maxLines = lines)
                    state.drawOfferedByOpponent -> DrawOfferBox(vm)
                    notice != null -> StatusLine(onlineNoticeText(notice), showsProgress = false, maxLines = lines)
                    else -> FitText(
                        text = getStatusMessage(game),
                        style = Type.section.copy(color = DS.ink),
                        modifier = Modifier.fillMaxWidth().testTag("online.status").semantics { heading() }
                    )
                }
            }
        }
        is OnlineState.Ended -> Unit
        // Sacuvana partija, veza se jos uspostavlja.
        else -> StatusLine(loc("Povezujem…"), showsProgress = true)
    }
}

@Composable
private fun DrawOfferBox(vm: OnlineViewModel) {
    Column(
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = loc("Prijatelj nudi remi."), color = DS.ink, style = Type.body, fontWeight = FontWeight.SemiBold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
        ) {
            WideButton(loc("Prihvati"), primary = true, Modifier.weight(1f).fillMaxHeight()) { vm.answerDraw(true) }
            WideButton(loc("Odbij"), primary = false, Modifier.weight(1f).fillMaxHeight()) { vm.answerDraw(false) }
        }
    }
}

@Composable
private fun WideButton(label: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = ButtonShape,
        colors = if (primary) dsPrimaryButtonColors() else dsSecondaryButtonColors(),
        modifier = modifier.heightIn(min = 48.dp)
    ) { Text(text = label, style = Type.body, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
}

@Composable
private fun EndedArea(vm: OnlineViewModel, game: GameViewModel, onAnalyze: () -> Unit, onClose: () -> Unit) {
    Column(
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DS.Space.s)
    ) {
        WideButton(loc("Nova partija"), primary = true, Modifier.fillMaxWidth()) { vm.backToLobby() }
        Row(
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
        ) {
            if (game.gameState.moveNotations.isNotEmpty()) {
                WideButton(loc("Analiziraj partiju"), primary = false, Modifier.weight(1f).fillMaxHeight(), onAnalyze)
            }
            WideButton(loc("Zatvori"), primary = false, Modifier.weight(1f).fillMaxHeight(), onClose)
        }
    }
}

// ── Akcije ────────────────────────────────────────────────────────────────────

@Composable
private fun OnlineActions(vm: OnlineViewModel, game: GameViewModel, onResign: () -> Unit) {
    val state = vm.state as? OnlineState.Playing ?: return
    val canAct = game.onlineCanMove
    val drawEnabled = canAct && !state.drawOfferedByMe && !state.drawOfferedByOpponent
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        DSAction("predaj", loc("Predaj"), onResign, Modifier.weight(1f).testTag("online.resign"), enabled = canAct)
        DSAction(
            "remi", loc("Ponudi remi"), { vm.offerDraw() },
            Modifier.weight(1f).testTag("online.offerDraw"), enabled = drawEnabled
        )
    }
}
