package com.veljkoni.chessko.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.veljkoni.chessko.models.ChessPiece

/** Strana jedne uzete figure u redu igraca. */
val CapturedPieceSize = 20.dp

/**
 * Uzete figure, po vrednosti. Iste figure se preklapaju jace, pa i dugacak niz staje u
 * red; ako ipak ne staje, vidi se kraj niza, a pocetak se dobija prevlacenjem.
 */
@Composable
fun CapturedPiecesView(
    pieces: List<ChessPiece>,
    pieceStyle: PieceStyle,
    modifier: Modifier = Modifier
) {
    val sorted = remember(pieces) { pieces.sortedByDescending { it.type.materialValue } }
    val description = sorted.joinToString(", ") { it.type.srbName }
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState(), reverseScrolling = true)
            .clearAndSetSemantics { contentDescription = description }
    ) {
        sorted.forEachIndexed { index, piece ->
            val overlap = when {
                index == 0 -> 0.dp
                piece.type == sorted[index - 1].type -> CapturedPieceSize * 0.5f
                else -> CapturedPieceSize * 0.15f
            }
            AsyncImage(
                model = "file:///android_asset/pieces/${getAssetName(piece, pieceStyle)}.svg",
                contentDescription = null,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val shift = overlap.roundToPx()
                        layout(placeable.width - shift, placeable.height) { placeable.place(-shift, 0) }
                    }
                    .size(CapturedPieceSize)
            )
        }
    }
}
