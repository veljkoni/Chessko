package com.veljkoni.chessko.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.logic.ReviewPosition
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locMove
import com.veljkoni.chessko.models.MoveClass
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.DSRowDivider
import com.veljkoni.chessko.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/** Najmanja visina jednog reda liste poteza, sa linijom ispod. */
val MoveRowHeight = 48.dp

/**
 * Cela lista poteza u partiji: tabela broj · beli · crni bez kartice, redovi
 * razdvojeni linijom `line`, izabran potez `warning` podebljan. Prazno stanje: „Potezi
 * će se pojaviti ovde". Red (`MoveTableRow`) deli i Analiza, koja ga crta u svom skrolu.
 *
 * Visinu odredjuje pozivalac (`Modifier.height`/`weight`).
 * iOS: `Chessko/Views/MoveHistoryView.swift`.
 *
 * @param selectedMoveIndex izabrana pozicija kao broj odigranih poluteza
 *   (1 = posle prvog belog poteza); `null` = ziva partija.
 */
@Composable
fun MoveHistoryView(
    notations: List<String>,
    modifier: Modifier = Modifier,
    selectedMoveIndex: Int? = null,
    highlightsLastMoveWhenLive: Boolean = true,
    // `null`: lista se samo cita (igra preko interneta).
    onSelectMove: ((Int) -> Unit)? = null
) {
    val rowCount = (notations.size + 1) / 2
    val currentRow by rememberUpdatedState(ReviewPosition.listRow(selectedMoveIndex, notations.size))
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentRow)
    var positioned by remember { mutableStateOf(false) }

    // Auto-skrol do izabranog ili poslednjeg poteza. Pri otvaranju bez animacije.
    LaunchedEffect(notations.size, selectedMoveIndex) {
        if (rowCount == 0) return@LaunchedEffect
        if (positioned) {
            listState.animateScrollToItem(currentRow)
        } else {
            positioned = true
            listState.scrollToItem(currentRow)
        }
    }
    // Visina liste stigne tek kad se izmeri panel oko nje, pa tekuci red moze da ispadne.
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.viewportSize.height }
            .distinctUntilChanged()
            .drop(1)
            .collect {
                try {
                    listState.scrollToItem(currentRow)
                } catch (e: CancellationException) {
                    // Prst ili drugi skrol prekine samo ovaj skrol; pracenje visine ide dalje.
                    // Kad je otkazan ceo efekat, izuzetak ide napolje.
                    currentCoroutineContext().ensureActive()
                }
            }
    }

    fun isSelected(ply: Int): Boolean =
        if (selectedMoveIndex != null) selectedMoveIndex == ply + 1
        else highlightsLastMoveWhenLive && ply == notations.size - 1

    if (notations.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = loc("Potezi će se pojaviti ovde"),
                color = DS.inkMuted,
                style = Type.body,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(DS.Space.l)
            )
        }
        return
    }

    Column(modifier = modifier.fillMaxWidth()) {
        DSRowDivider()
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
            items(rowCount) { row ->
                MoveTableRow(row = row, notations = notations, isSelected = ::isSelected, onSelectMove = onSelectMove)
            }
        }
    }
}

/**
 * Jedan red tabele poteza (broj · beli · crni) sa linijom ispod.
 *
 * @param moveClass klasa poteza po polutezu (od 0). Kad postoji (Analiza): oznaka stoji iza
 *   notacije, a izabran potez je podebljan na `selectionTint`, ne `warning` — tamo ta boja
 *   vec znaci netacnost i gresku.
 * @param emphasizedPly polutez koji je podebljan i kad nije izabran (prelomni).
 */
@Composable
fun MoveTableRow(
    row: Int,
    notations: List<String>,
    isSelected: (Int) -> Boolean,
    onSelectMove: ((Int) -> Unit)?,
    moveClass: ((Int) -> MoveClass?)? = null,
    emphasizedPly: Int? = null
) {
    val number = row + 1
    val whitePly = row * 2
    val blackPly = whitePly + 1
    Box(contentAlignment = Alignment.BottomCenter) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = MoveRowHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$number",
                color = DS.inkMuted,
                style = Type.moves,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 34.dp).clearAndSetSemantics { }
            )
            MoveCell(
                notation = locMove(notations[whitePly]),
                label = "$number. ${locMove(notations[whitePly])}",
                selected = isSelected(whitePly),
                emphasized = emphasizedPly == whitePly,
                analysis = moveClass != null,
                moveClass = moveClass?.invoke(whitePly),
                onClick = onSelectMove?.let { select -> { select(whitePly + 1) } },
                modifier = Modifier.weight(1f)
            )
            if (blackPly < notations.size) {
                MoveCell(
                    notation = locMove(notations[blackPly]),
                    label = "$number… ${locMove(notations[blackPly])}",
                    selected = isSelected(blackPly),
                    emphasized = emphasizedPly == blackPly,
                    analysis = moveClass != null,
                    moveClass = moveClass?.invoke(blackPly),
                    onClick = onSelectMove?.let { select -> { select(blackPly + 1) } },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
        DSRowDivider()
    }
}

@Composable
private fun MoveCell(
    notation: String,
    label: String,
    selected: Boolean,
    emphasized: Boolean,
    analysis: Boolean,
    moveClass: MoveClass?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val description = if (moveClass != null) "${moveClass.accessibilityName}, $label" else label
    Row(
        modifier = modifier
            .heightIn(min = MoveRowHeight)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                if (onClick != null) role = Role.Button
                this.selected = selected
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = if (selected && analysis) {
                Modifier
                    .offset(x = -DS.Space.s)
                    .background(selectionTint, RoundedCornerShape(DS.Radius.s))
                    .padding(horizontal = DS.Space.s, vertical = DS.Space.xs)
            } else {
                Modifier
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Dug potez uz veliki tekst se smanjuje; oznaka klase uvek ostaje cela.
            val style = Type.moves
            BasicText(
                text = notation,
                style = style.copy(
                    color = if (selected && !analysis) DS.warning else DS.ink,
                    fontWeight = if (selected || emphasized) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.6f, maxFontSize = style.fontSize),
                modifier = Modifier.weight(1f, fill = false)
            )
            if (moveClass != null) {
                MoveClassBadge(moveClass)
            }
        }
    }
}

/** Lista u `MoveListSheet`-u zauzima najvise ovoliki deo visine ekrana. */
private const val MOVE_SHEET_MAX_SHARE = 0.6f

/**
 * Cela lista poteza na telefonu, preko donjeg dela ekrana: naslov, „na pocetak" / „na
 * kraj" i tabela. Dodir na potez ga otvara na tabli i zatvara listu. Dugmad prate
 * istoriju partije, ne spisak notacija.
 *
 * Otvara se odmah cela, sa ogranicenom listom: u napola otvorenoj bi lista bila visa od
 * vidljivog dela, pa bi tekuci potez ostao ispod ekrana.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveListSheet(
    notations: List<String>,
    selectedMoveIndex: Int?,
    canStepBackward: Boolean,
    canStepForward: Boolean,
    onStart: () -> Unit,
    onEnd: () -> Unit,
    onSelectMove: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val maxListHeight = (LocalConfiguration.current.screenHeightDp * MOVE_SHEET_MAX_SHARE).dp
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DS.ground,
        contentColor = DS.ink,
        scrimColor = DS.scrim
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = loc("Potezi"),
                    color = DS.ink,
                    style = Type.title,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                StepButton(loc("Početna pozicija"), canStepBackward, onClick = { onStart(); onDismiss() }) {
                    MoveEdgeIcon(toEnd = false)
                }
                StepButton(loc("Kraj"), canStepForward, onClick = { onEnd(); onDismiss() }) {
                    MoveEdgeIcon(toEnd = true)
                }
            }
            Spacer(modifier = Modifier.height(DS.Space.s))
            MoveHistoryView(
                notations = notations,
                selectedMoveIndex = selectedMoveIndex,
                onSelectMove = {
                    onSelectMove(it)
                    onDismiss()
                },
                modifier = Modifier.heightIn(max = maxListHeight)
            )
        }
    }
}
