package com.veljkoni.chessko.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.R
import com.veljkoni.chessko.logic.BoardSizing
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type

// MARK: - Glavna navigacija (spec § 4, § 10)
//
// Tri taba, dva oblika: donja traka (`ChesskoNavigationBar`) ispod 840 dp sirine
// prozora, `NavigationRail` od 840 dp (M3 „expanded"). Isti spisak tabova i iste
// boje za oba — jedno mesto istine.
//
// Ikone: `res/drawable/ic_ui_*` (jedan set na obe platforme). Samo Igra ima i
// pun oblik; ostala dva pri izboru menjaju samo boju. Stanja: izabran `accent`,
// neizabran `inkMuted`, BEZ indikatora iza ikone. Izabranost cita citac ekrana
// iz `selected` same stavke.

/** Prag za `NavigationRail` (M3 window size class *expanded*). */
const val NAVIGATION_RAIL_MIN_WIDTH_DP = 840

/** Da li je prozor dovoljno sirok za `NavigationRail` umesto donje trake. */
@Composable
fun useNavigationRail(): Boolean =
    LocalConfiguration.current.screenWidthDp >= NAVIGATION_RAIL_MIN_WIDTH_DP

enum class ChesskoTab { GAME, PUZZLES, PATH }

@Composable
private fun ChesskoTab.label(): String = when (this) {
    ChesskoTab.GAME -> loc("Igra")
    ChesskoTab.PUZZLES -> loc("Zadaci")
    ChesskoTab.PATH -> loc("Put")
}

@Composable
private fun ChesskoTab.icon(selected: Boolean): Painter = painterResource(
    when (this) {
        ChesskoTab.GAME -> if (selected) R.drawable.ic_ui_igra_fill else R.drawable.ic_ui_igra
        ChesskoTab.PUZZLES -> R.drawable.ic_ui_zadaci
        ChesskoTab.PATH -> R.drawable.ic_ui_put
    }
)

/**
 * Donja traka, ista kao na iOS-u: bez indikatora, najmanje 56 (`BoardSizing.TAB_BAR_HEIGHT`),
 * visa uz veci tekst. Materijalova je 80, sto na niskom telefonu uzima mesto tabli.
 * Inseti navigacione trake (rucka za gestove, tri dugmeta) dodaju se ispod — spec § 4.
 */
@Composable
fun ChesskoNavigationBar(selected: ChesskoTab, onSelect: (ChesskoTab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DS.navBar)
            .windowInsetsPadding(NavigationBarDefaults.windowInsets)
            .height(IntrinsicSize.Min)
            .selectableGroup()
    ) {
        ChesskoTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val color = if (isSelected) DS.accent else DS.inkMuted
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = BoardSizing.TAB_BAR_HEIGHT.dp)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(tab) })
                    .padding(vertical = DS.Space.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DS.Space.xs, Alignment.CenterVertically)
            ) {
                // Labela ispod nosi znacenje — ikona je dekorativna.
                Icon(
                    painter = tab.icon(isSelected),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = tab.label(),
                    color = color,
                    style = Type.tab,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Bocna traka za prozore >= 840 dp (spec § 4). */
@Composable
fun ChesskoNavigationRail(selected: ChesskoTab, onSelect: (ChesskoTab) -> Unit) {
    NavigationRail(containerColor = DS.navBar) {
        ChesskoTab.entries.forEach { tab ->
            val isSelected = tab == selected
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(tab) },
                icon = { Icon(painter = tab.icon(isSelected), contentDescription = null) },
                label = { Text(text = tab.label(), style = Type.tab) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = DS.accent,
                    selectedTextColor = DS.accent,
                    indicatorColor = Color.Transparent,
                    unselectedIconColor = DS.inkMuted,
                    unselectedTextColor = DS.inkMuted
                )
            )
        }
    }
}
