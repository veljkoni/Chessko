package com.veljkoni.chessko.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veljkoni.chessko.logic.GreatGameLibrary
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.logic.locF
import com.veljkoni.chessko.logic.locPlural
import com.veljkoni.chessko.models.ChessPiece
import com.veljkoni.chessko.models.GreatGame
import com.veljkoni.chessko.models.PieceColor
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.LocalChesskoColors
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.ui.theme.dsCard

// MARK: - Poznate partije
//
// Galerija: na svakoj korici je pozicija pred odlucujuci potez. iOS: `Views/GreatGamesView.swift`.
// Partija je odrediste IZNAD galerije, pa sistemsko „nazad" vraca prvo ovde.

@Composable
fun GreatGamesView(onClose: () -> Unit) {
    val context = LocalContext.current
    val library = remember { GreatGameLibrary.getInstance(context) }
    var opened by remember { mutableStateOf<GreatGame?>(null) }
    val isTablet = isTabletWindow()
    // Uzak ekran uz mnogo veci tekst: jedna kartica u redu.
    val narrow = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 230f
    val columns = if (isTablet) 3 else if (narrow) 1 else 2
    val spacing = if (isTablet) DS.Space.xl else DS.Space.m
    val rows = library.games.chunked(columns)

    Column(modifier = Modifier.fillMaxSize().background(DS.ground)) {
        AnalysisTitleBar(loc("Poznate partije"), onClose)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing),
            contentPadding = PaddingValues(
                start = if (isTablet) 32.dp else DS.Space.l,
                end = if (isTablet) 32.dp else DS.Space.l,
                top = DS.Space.s,
                bottom = DS.Space.xl
            )
        ) {
            item {
                Text(
                    text = loc("Pogađaj poteze majstora u najlepšim partijama svih vremena."),
                    color = DS.inkMuted,
                    style = Type.body,
                    modifier = Modifier.widthIn(max = 1000.dp).fillMaxWidth()
                )
            }
            items(rows, key = { it.first().id }) { row ->
                Row(
                    modifier = Modifier.widthIn(max = 1000.dp).fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    row.forEach { game ->
                        GameCard(library, game, Modifier.weight(1f).fillMaxHeight()) { opened = game }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

    opened?.let { game ->
        FullScreenDestination(onDismiss = { opened = null }) {
            key(game.id) { GreatGameView(game, onOpen = { opened = it }, onClose = { opened = null }) }
        }
    }
}

@Composable
private fun GameCard(library: GreatGameLibrary, game: GreatGame, modifier: Modifier, onClick: () -> Unit) {
    val text = library.text(game)
    val best = library.best[game.id]
    Column(modifier = modifier.dsCard(DS.Radius.l).clickable(role = Role.Button, onClick = onClick)) {
        BoardThumbnail(
            board = library.cover(game).board,
            isFlipped = game.master == PieceColor.BLACK,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
        )
        Column(modifier = Modifier.weight(1f).padding(DS.Space.m), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(text = text.title, color = DS.ink, style = Type.serif(19.sp))
            Text(text = "${text.master}, ${game.year}", color = DS.inkMuted, style = Type.footnote)
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (best != null) DSIcon("kvacica", size = 15.dp, tint = DS.success)
                Text(
                    text = if (best != null) locF("%d od %d", best, game.moments.size)
                    else locPlural("%d poteza", game.moments.size),
                    color = if (best != null) DS.ink else DS.accent,
                    style = Type.footnote,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/** Mala tabla bez dodira i oznaka, u temi i stilu koje je igrac izabrao. */
@Composable
private fun BoardThumbnail(board: List<List<ChessPiece?>>, isFlipped: Boolean, modifier: Modifier) {
    val settings = SettingsManager.getInstance(LocalContext.current)
    val theme = BoardTheme.entries.find { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC
    val isDark = LocalChesskoColors.current.isDark
    val light = theme.lightColor(isDark)
    val dark = theme.darkColor(isDark)
    BoxWithConstraints(modifier) {
        val square = maxWidth / 8
        Canvas(Modifier.fillMaxSize()) {
            val side = size.width / 8
            for (row in 0..7) for (col in 0..7) {
                // Pola piksela preko ivice: izmedju polja ne ostaje linija.
                drawRect(
                    if ((row + col) % 2 == 0) light else dark,
                    Offset(col * side, row * side),
                    Size(side + 0.5f, side + 0.5f)
                )
            }
        }
        for (row in 0..7) for (col in 0..7) {
            val piece = board[if (isFlipped) 7 - row else row][if (isFlipped) 7 - col else col] ?: continue
            PieceImage(
                piece.type, piece.color,
                Modifier.offset(x = square * col, y = square * row).size(square).padding(square * 0.05f)
            )
        }
    }
}
