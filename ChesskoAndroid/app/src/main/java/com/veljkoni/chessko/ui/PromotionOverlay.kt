package com.veljkoni.chessko.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.veljkoni.chessko.logic.SettingsManager
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.models.ChessPiece
import com.veljkoni.chessko.models.PieceType
import com.veljkoni.chessko.ui.theme.ButtonShape
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.DialogShape
import com.veljkoni.chessko.ui.theme.LocalChesskoColors
import com.veljkoni.chessko.ui.theme.Type
import com.veljkoni.chessko.ui.theme.dsPrimaryButtonColors
import com.veljkoni.chessko.ui.theme.dsSecondaryButtonColors
import com.veljkoni.chessko.viewmodels.GameViewModel

/**
 * Kartica dijaloga: `surface`, `Radius.l`, najvise 400, preko zatamnjenja koje daje
 * sistemski `Dialog`. Kad sadrzaj ne staje po visini (vrlo velik tekst, telefon u
 * pejzazu), skroluje. Dodir van kartice i „nazad" zovu `onDismiss`.
 */
@Composable
fun DSDialogCard(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .clip(DialogShape)
                .background(DS.surface)
                .verticalScroll(rememberScrollState())
                .padding(DS.Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = content
        )
    }
}

/** Naslov dijaloga: serif, u sredini, prelazi u vise redova. */
@Composable
fun DSDialogTitle(text: String) {
    Text(
        text = text,
        color = DS.ink,
        style = Type.title,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().semantics { heading() }
    )
}

/** Dugme dijaloga preko cele sirine; tekst prelazi u drugi red umesto da se sece. */
@Composable
fun DSDialogButton(text: String, primary: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = ButtonShape,
        colors = if (primary) dsPrimaryButtonColors() else dsSecondaryButtonColors(onSurface = true)
    ) {
        Text(text = text, style = Type.body, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** „Zatvori" kao tekst-dugme u `accent`. */
@Composable
fun DSDialogCloseButton(onClick: () -> Unit) {
    TextButton(onClick = onClick, shape = ButtonShape, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(
            text = loc("Zatvori"),
            color = DS.accent,
            style = Type.body,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Figura na tamnom polju izabrane table: jedina podloga na kojoj se svaki stil i obe
 * boje sigurno vide u obe teme.
 */
@Composable
fun DSPieceTile(piece: ChessPiece, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val settings = SettingsManager.getInstance(LocalContext.current)
    val theme = BoardTheme.values().find { it.rawValue == settings.boardTheme } ?: BoardTheme.CLASSIC
    val style = PieceStyle.values().find { it.rawValue == settings.pieceStyle } ?: PieceStyle.defaultStyle
    AsyncImage(
        model = "file:///android_asset/pieces/${getAssetName(piece, style)}.svg",
        contentDescription = contentDescription,
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(DS.Radius.m))
            .background(theme.darkColor(LocalChesskoColors.current.isDark))
            .padding(DS.Space.s)
    )
}

/**
 * Modalni preklop za izbor figure pri promociji.
 *
 * `GameViewModel` od pocetka postavlja `showPromotion = true` i ceka izbor
 * (`confirmPromotion`/`cancelPromotion` vec postoje), ali taj izbor do sada
 * NIJE renderovao niko -- `grep -rn "showPromotion"` pogadja samo
 * `GameViewModel.kt`. Sa `autoPromoteToQueen = false` (podrazumevano) to je
 * tablu u slobodnoj partiji zauvek blokiralo na osmom redu: nijedan dodir ne
 * radi jer `isPlayerTurn`/`tap()` cekaju potez koji nikad ne stize.
 *
 * Dodir van kartice (na scrim) otkazuje potez -- `cancelPromotion()` vraca
 * tablu na stanje pre poteza (brise selekciju), isto kao iOS overlay.
 */
@Composable
fun PromotionOverlay(viewModel: GameViewModel) {
    if (viewModel.promotionMove == null) return

    // Boja pesaka koji se promoviše: potez jos nije primenjen (showPromotion
    // se postavlja PRE `execute()`), pa je to boja igraca na potezu.
    val color = viewModel.gameState.currentTurn

    // D/T/L/S -- isti redosled kao iOS `promotionOverlay`.
    val choices = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)

    DSDialogCard(onDismiss = { viewModel.cancelPromotion() }) {
        DSDialogTitle(loc("Izaberi figuru"))
        Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            for (type in choices) {
                DSPieceTile(
                    piece = ChessPiece(type, color),
                    contentDescription = type.srbName,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(DS.Radius.m))
                        .clickable(role = Role.Button) { viewModel.confirmPromotion(type) }
                )
            }
        }
    }
}
