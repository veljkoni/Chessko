package com.veljkoni.chessko.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.models.PieceType
import com.veljkoni.chessko.ui.theme.*

enum class NewGameOption { OPPONENT, FRIEND, ONLINE, CLOCK }

/**
 * List iza dugmeta „+": protivnik kao velika kartica, pa prijatelj na dva nacina i sat.
 * iOS: `NewGameSheet` u `Views/OpponentPickerView.swift`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewGameSheet(onSelect: (NewGameOption) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DS.ground,
        contentColor = DS.ink,
        scrimColor = DS.scrim
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DS.Space.l)
                .padding(bottom = DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = loc("Nova igra"),
                color = DS.ink,
                style = Type.title,
                modifier = Modifier.padding(start = DS.Space.xs, bottom = DS.Space.xs).semantics { heading() }
            )
            WideCard(
                loc("Izaberi protivnika"), loc("Šest likova koji igraju kao ljudi, ili Chessko"),
                onClick = { onSelect(NewGameOption.OPPONENT) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-16).dp)) {
                    CardPiece(PieceType.KNIGHT, 50.dp)
                    CardPiece(PieceType.QUEEN, 60.dp)
                    CardPiece(PieceType.BISHOP, 50.dp)
                }
            }
            val friend: @Composable (Modifier) -> Unit = {
                TileCard("prijatelj", loc("Igraj sa prijateljem"), loc("Na istom uređaju"), it) { onSelect(NewGameOption.FRIEND) }
            }
            val online: @Composable (Modifier) -> Unit = {
                TileCard("online", loc("Igraj preko interneta"), loc("Svako na svom uređaju"), it) { onSelect(NewGameOption.ONLINE) }
            }
            // Pola kartice mora da primi najduzu rec naslova; uzak ekran uz veci tekst je nema.
            if (LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 330f) {
                friend(Modifier.fillMaxWidth())
                online(Modifier.fillMaxWidth())
            } else {
                Row(modifier = Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    friend(Modifier.weight(1f).fillMaxHeight())
                    online(Modifier.weight(1f).fillMaxHeight())
                }
            }
            WideCard(
                loc("Šahovski sat"), loc("Za partiju na pravoj tabli"),
                onClick = { onSelect(NewGameOption.CLOCK) }
            ) { DSIcon("sat", size = 30.dp, tint = DS.accent) }
        }
    }
}

@Composable
private fun WideCard(title: String, detail: String, onClick: () -> Unit, visual: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .choiceCard(false)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(DS.Space.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m)
    ) {
        Labels(title, detail, Modifier.weight(1f))
        visual()
    }
}

@Composable
private fun TileCard(icon: String, title: String, detail: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .choiceCard(false)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(DS.Space.l),
        verticalArrangement = Arrangement.spacedBy(DS.Space.m)
    ) {
        DSIcon(icon, size = 30.dp, tint = DS.accent)
        Labels(title, detail)
    }
}

@Composable
private fun Labels(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text = title, color = DS.ink, style = Type.section)
        Text(text = detail, color = DS.inkMuted, style = Type.footnote)
    }
}
