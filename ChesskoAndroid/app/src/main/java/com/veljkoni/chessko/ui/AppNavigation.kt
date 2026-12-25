package com.veljkoni.chessko.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.veljkoni.chessko.R
import com.veljkoni.chessko.logic.loc
import com.veljkoni.chessko.ui.theme.DS
import com.veljkoni.chessko.ui.theme.Type

// MARK: - Glavna navigacija (spec § 4, § 10)
//
// Tri taba, dva oblika: donja traka (`NavigationBar`) ispod 840 dp sirine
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

/** Donja traka. Inseti navigacione trake (rucka za gestove) ulaze u visinu trake — spec § 4. */
@Composable
fun ChesskoNavigationBar(selected: ChesskoTab, onSelect: (ChesskoTab) -> Unit) {
    NavigationBar(
        containerColor = DS.navBar,
        tonalElevation = 0.dp,
        windowInsets = NavigationBarDefaults.windowInsets
    ) {
        ChesskoTab.entries.forEach { tab ->
            val isSelected = tab == selected
            NavigationBarItem(
                selected = isSelected,
                onClick = { onSelect(tab) },
                // Labela ispod nosi znacenje — ikona je dekorativna.
                icon = { Icon(painter = tab.icon(isSelected), contentDescription = null) },
                label = { Text(text = tab.label(), style = Type.tab) },
                colors = NavigationBarItemDefaults.colors(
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
