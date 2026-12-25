package com.veljkoni.chessko

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.veljkoni.chessko.ui.PathSceneColors
import com.veljkoni.chessko.ui.ClockBarAccent
import com.veljkoni.chessko.ui.ClockBarBackground
import com.veljkoni.chessko.ui.ClockBarWell
import com.veljkoni.chessko.ui.theme.ChesskoColors
import com.veljkoni.chessko.ui.theme.DarkColors
import com.veljkoni.chessko.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Kontrast se RACUNA, ne procenjuje.
 *
 * iOS je ovu lekciju platio: bela na `accent`-u daje 8,5:1 u svetloj temi ali
 * samo 2,6:1 u tamnoj (CLAUDE.md, Faza 2 changelog), pa je morao da uvede
 * poseban `onAccent` token. Ovaj test postoji da se takva greska vise ne
 * otkrije na ekranu.
 */
class ContrastTest {

    /** WCAG 2.1 relativna luminansa. */
    private fun luminance(c: Color): Double {
        fun ch(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }

    /** WCAG odnos kontrasta, uvek >= 1.0. */
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun check(name: String, p: ChesskoColors, fg: (ChesskoColors) -> Color,
                      bg: (ChesskoColors) -> Color, min: Double) {
        val r = contrast(fg(p), bg(p))
        assertTrue("$name: %.2f, a trazi se >= %.2f".format(r, min), r >= min)
    }

    /** Isto sto radi Compose kad crta `top.copy(alpha = a)` preko `bottom`. */
    private fun over(top: Color, alpha: Float, bottom: Color): Color = Color(
        red = alpha * top.red + (1f - alpha) * bottom.red,
        green = alpha * top.green + (1f - alpha) * bottom.green,
        blue = alpha * top.blue + (1f - alpha) * bottom.blue
    )

    /**
     * Kompozit koji alfu CITA sa samog tokena umesto da je ponavlja brojem.
     *
     * Bez ovoga su testovi sata pisali `over(Color.White, 0.12f, ClockBarBackground)` —
     * rucnu kopiju `ClockBarWell`-a, ciji doc-komentar otvoreno bira izmedju 6% i 12%.
     * Promena te alfe bi menjala ekran a testovi bi ostali zeleni nad starom vrednoscu:
     * merili bi kopiju jednog clana para, ne sam par.
     */
    private fun over(top: Color, bottom: Color): Color = over(top, top.alpha, bottom)

    /** Par bez palete iza sebe — za fiksne boje sata, koje nisu ni u jednoj temi. */
    private fun checkPair(name: String, fg: Color, bg: Color, min: Double) {
        val r = contrast(fg, bg)
        assertTrue("$name: %.3f, a trazi se >= %.3f".format(r, min), r >= min)
    }

    @Test
    fun textOnBackgroundsMeetsAA() {
        // `ink`/`inkMuted` nad `surface` nose i dijaloge sata (izbor vremenske kontrole,
        // info), koje je Faza 6d-2 prevela na tokene. Zaseban test za njih je bio napisan
        // pa uklonjen: ponavljao je bas ove cetiri tvrdnje, pa nije mogao da padne a da i
        // ovaj ne padne. Test koji ne moze da doda informaciju nije dokaz nego sum.
        //
        // `ink/ground` (Task 2) nosi i tekst blokova lekcije koji sede direktno na
        // ekranskoj podlozi bez Card/Surface iza sebe -- citat (`LQuote`), naziv
        // figure u `LPieceValueTable`, poznat simbol u `LessonPieceGlyph`, naslov
        // lekcije u `LessonDetailView`.
        //
        // Task 3 (`LearnView.kt`) dodaje STVARNE potrosace za sva cetiri para u ovoj
        // petlji odjednom: `OpeningExerciseCard`/`MateExerciseCard`/`MatePuzzleCard`
        // i `PieceExplorer`-ov grid + info panel sede na `DS.surface`. `ink/surface`
        // nosi naslove kartica i odabranu/neodabranu figuru u pikeru;
        // `inkMuted/surface` nosi hint tekst i status „u toku"; `success/surface` i
        // `danger/surface` nose status „reseno"/„pogresan potez" u sve tri kartice --
        // boja koja NOSI ZNACENJE.
        //
        // Faza 8, Task 2 dodaje jos potrosaca `success/surface`, `danger/surface` i
        // `inkMuted/surface` -- status dijalog kraja partije (`MainActivity.kt`),
        // koji sedi na `DS.surface` (`Surface(color = DS.surface)`): trofej
        // (`Icons.Default.EmojiEvents`, pobeda) tint `DS.success`; izraz lica
        // (`Icons.Default.SentimentDissatisfied`, poraz matom) i zastava
        // (`Icons.Default.Flag`, poraz predajom) tint `DS.danger`; rukovanje
        // (`Icons.Default.Handshake`, remi) tint `DS.inkMuted`. Isti par, nov ekran.
        //
        // Faza 8, Task 4 dodaje jos tri potrosaca `success/surface`: bedz
        // resenosti (`Icons.Default.CheckCircle`, tint `DS.success`) u header redu
        // `OpeningExerciseCard`-a i `MateExerciseCard`-a, i trofej
        // (`Icons.Default.EmojiEvents`, isti tint) u `MatePuzzleCard`-u
        // (`LearnView.kt`) -- sve tri kartice i dalje sede direktno na
        // `DS.surface`, isti par kao status tekst ispod njih, samo drugo mesto u
        // istom stablu.
        for ((label, p) in listOf("svetla" to LightColors, "tamna" to DarkColors)) {
            check("$label ink/ground", p, { it.ink }, { it.ground }, 4.5)
            check("$label ink/surface", p, { it.ink }, { it.surface }, 4.5)
            check("$label inkMuted/surface", p, { it.inkMuted }, { it.surface }, 4.5)
            check("$label success/surface", p, { it.success }, { it.surface }, 4.5)
            check("$label danger/surface", p, { it.danger }, { it.surface }, 4.5)
        }
    }

    /**
     * Najvazniji par u celom sistemu. `accent` menja svetlinu izmedju tema, pa
     * nijedna FIKSNA boja teksta ne radi u obe — zato `onAccent` postoji.
     */
    @Test
    fun onAccentMeetsAAInBothThemes() {
        // Task 3 dodaje odabranu figuru u `PieceExplorer`-ovom pikeru i aktivno
        // dugme scenarija (`LearnView.kt`) kao stvarne potrosace -- isti par
        // (`DS.accent`/`DS.onAccent`) kao birac teme u `SettingsView.kt` i kategorije
        // u `ChessClockView.kt`.
        check("svetla onAccent/accent", LightColors, { it.onAccent }, { it.accent }, 4.5)
        check("tamna onAccent/accent", DarkColors, { it.onAccent }, { it.accent }, 4.5)
    }

    /**
     * Dokaz da je `onAccent` NEOPHODAN: fiksna bela pada u tamnoj temi (accent
     * je tu svetloplav, `#8FAEF0`; na njemu bela daje 2,22:1).
     * Ako ovaj test ikad prestane da vazi, `onAccent` se sme ukloniti — do tada ne.
     */
    @Test
    fun plainWhiteWouldFailOnTheDarkAccent() {
        val r = contrast(Color.White, DarkColors.accent)
        assertTrue("bela na (svetlijem, tamna tema) akcentu daje %.2f — da je >= 4.5, onAccent ne bi trebao".format(r),
            r < 4.5)
    }

    /** Tacne vrednosti iz spec tabele „Vece" — da se dokument i paleta ne raziđu tiho. */
    @Test
    fun tokensMatchTheVeceSpecTable() {
        fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)
        fun tokens(p: ChesskoColors) = listOf(
            p.ground, p.surface, p.fill, p.line, p.ink, p.inkMuted,
            p.accent, p.onAccent, p.success, p.warning, p.danger
        ).map(::hex)
        assertEquals(
            listOf("#EDF0F6", "#FFFFFF", "#E1E6F0", "#D6DCE8", "#121A33", "#5E6780",
                "#2E4A8A", "#FFFFFF", "#28704A", "#865F21", "#B3261E"),
            tokens(LightColors)
        )
        assertEquals(
            listOf("#0B1022", "#151C34", "#1E2740", "#232C46", "#EEF1F7", "#8B93A7",
                "#8FAEF0", "#0B1022", "#6FCF97", "#E0B252", "#F2857A"),
            tokens(DarkColors)
        )
        // Traka tabova je iste boje kao ekran.
        assertEquals(LightColors.ground, LightColors.navBar)
        assertEquals(DarkColors.ground, DarkColors.navBar)
    }

    /** Svih sest tekstualnih boja nad sve tri podloge, obe teme. Izuzetaka nema. */
    @Test
    fun everyTextColorMeetsAAOnEveryBackground() {
        for ((theme, p) in listOf("svetla" to LightColors, "tamna" to DarkColors)) {
            val texts = listOf(
                "ink" to p.ink, "inkMuted" to p.inkMuted, "accent" to p.accent,
                "success" to p.success, "warning" to p.warning, "danger" to p.danger
            )
            val backgrounds = listOf("ground" to p.ground, "surface" to p.surface, "fill" to p.fill)
            for ((fgName, fg) in texts) {
                for ((bgName, bg) in backgrounds) {
                    checkPair("$theme $fgName/$bgName", fg, bg, 4.5)
                }
            }
        }
    }

    /**
     * Faza 8, Task 3: kvačica rešenosti u traci datuma (`PuzzleView.kt`,
     * `DateNavigationRow`). Emoji (✅) je zamenjen `Icons.Default.CheckCircle`,
     * tint `DS.success`, na podlozi `DS.fill` (cela `DateNavigationRow` ima
     * `.background(DS.fill)`).
     *
     * Ikona je graficki objekat — WCAG-ov prag je 3:1 (SC 1.4.11), ne 4,5.
     */
    @Test
    fun puzzleSolvedCheckmarkIsReadableOnDateRow() {
        checkPair("svetla success/fill (kvačica rešenosti)", LightColors.success, LightColors.fill, 3.0)
        checkPair("tamna success/fill (kvačica rešenosti)", DarkColors.success, DarkColors.fill, 3.0)
    }

    /**
     * `DS.fill` je podloga redova u Podesavanjima, statusnih traka, akcionih
     * dugmadi, istorije poteza i trake datuma — a do ovog talasa ispravki
     * `ContrastTest` nije imao NIJEDAN par nad njom. Proveravali su se samo
     * parovi nad `surface`, `ground` i `accent`.
     *
     * Cena te rupe je naplacena na `Switch`-u: M3 podrazumevane vrednosti vode
     * iskljucen palac i ivicu na `Outline` (= `DS.line`), a traku na
     * `SurfaceContainerHighest` (= `DS.fill`), pa je ceo iskljucen prekidac bio
     * na **1,067** prema sopstvenoj traci i prema redu ispod. I komentar u
     * `Theme.kt` i pregled Task-a 6 proverili su da su uloge MAPIRANE, i to
     * tacno; nijedno nije proverilo da su mapirane vrednosti MEDJUSOBNO
     * razlicite. Analiziran je token, ne par.
     */
    @Test
    fun textOnFillMeetsAA() {
        // `ink/fill` (Task 3) nosi i „Reset"/„Ponovo" dugme u sve tri kartice vezbi
        // i neodabranu figuru u `PieceExplorer`-ovom pikeru (`LearnView.kt`) -- isti
        // par kao dugme "Nazad" u `LessonDetailView.kt` (vidi komentar tamo).
        // (Zvezdica uz zvanicni preset u `ChessClockView.kt` je od dizajnerskog pregleda,
        // Task 9, `inkMuted` nad `surface` — vise nije na ovom paru.)
        // `ink/fill` (Faza 8, Task 2) nosi i cetiri ikone u `ActionsRow`-u
        // (`MainActivity.kt`, ekran Igra) u omogucenom stanju: `Icons.Default.Computer`/
        // `People` (Racunar/Prijatelj), `Icons.AutoMirrored.Filled.Undo` (Vrati),
        // `Icons.Default.Share` (Podeli) i `Icons.Default.Refresh` (Reset) -- svi citaju
        // `LocalContentColor` iz `ButtonDefaults.buttonColors(containerColor = DS.fill,
        // contentColor = DS.ink)`, isti mehanizam kao Text pored njih.
        // `ink/fill` (Faza 8, Task 3) nosi i `Icons.Default.Lightbulb` ("Prikaži
        // rešenje") i `Icons.Default.Refresh` ("Pokušaj ponovo") u
        // `PuzzleView.kt` -- isti mehanizam (bez eksplicitnog `tint`, cita
        // `LocalContentColor` iz istog `ButtonDefaults.buttonColors`). Isti
        // mehanizam nose i strelice `ChevronLeft`/`ChevronRight` u
        // `DateNavigationRow` (`PuzzleView.kt`) u omogucenom stanju. Isti par
        // nosi i `Icons.Default.Computer` u `OpponentCard`-u (`StepGameView.kt`)
        // -- dekorativna (`contentDescription = null`, vidi kod), ali i dalje
        // STVARNO nacrtana na ekranu pa i dalje treba kontrast; eksplicitan
        // `tint = DS.ink` na `Row`-u sa `.background(DS.fill)`.
        // `ink/fill` (Faza 8, Task 4) nosi i `Icons.Default.Public` u dugmadima
        // "Stockfish"/"Lichess" (`SettingsView.kt`, sekcija „O aplikaciji") --
        // dekorativna (tekst dugmeta je ceo vidljiv sadrzaj), bez eksplicitnog
        // `tint`, isti mehanizam kao ostali primeri iznad.
        for ((label, p) in listOf("svetla" to LightColors, "tamna" to DarkColors)) {
            check("$label ink/fill", p, { it.ink }, { it.fill }, 4.5)
            check("$label accent/fill", p, { it.accent }, { it.fill }, 4.5)
            check("$label danger/fill", p, { it.danger }, { it.fill }, 4.5)
        }
    }

    /**
     * Ne-tekstualni par nad `DS.fill`, WCAG prag 3:1.
     *
     * Tvrdnja ima DVA smera, i oba su nosiva:
     *  - `inkMuted` nad `fill` PRELAZI prag, pa je to jedini neutralan token
     *    kojim se nad `fill` sme povuci ivica ili nacrtati kontrola (palac
     *    prekidaca, ivica prekidaca);
     *  - `line` nad `fill` NE prelazi prag i nikad nece, jer su to dve susedne
     *    vrednosti iste palete (`#D6DCE8` / `#E1E6F0`, odnosno `#232C46` /
     *    `#1E2740`). Zato se `DS.line` ne sme koristiti kao granica NAD `DS.fill`
     *    — zbog toga je Task 4 ove faze uklonio ivicu sa cetiri kartice u
     *    Podesavanjima (odvajanje sada nosi `surface`/`ground` razlika, vidi
     *    `settingsCardsSeparateFromGround`). Raniji oblik ovog komentara je jos pisao
     *    da to „ceka 6d-2"; ovo JESTE 6d-2 i vise ne ceka.
     *
     * Negativna polovina je namerno tvrdnja o STANJU, ne prag koji se popravlja:
     * popravka bi znacila promenu vrednosti `line` ili `fill`, dakle razlaz sa
     * iOS paletom. Ako se ta dva tokena ikad razdvoje, ovaj test pada i tera na
     * razgovor — bas kao `plainWhiteWouldFailOnTheDarkAccent` iznad.
     *
     * Faza 8, Task 2 dodaje stvarnog potrosaca za pozitivnu polovinu (`inkMuted`
     * nad `fill`, 3:1): `Icons.AutoMirrored.Filled.Undo` i `Icons.Default.Share`
     * u `ActionsRow`-u (`MainActivity.kt`) su ikone unutar dugmadi cije
     * `disabledContentColor = DS.inkMuted` dok `disabledContainerColor` ostaje
     * `DS.fill` -- isti par, prvi put ne-tekstualan potrosac (ikona, ne palac
     * prekidaca ili ivica).
     *
     * Faza 8, Task 3 dodaje jos jednog: `Icons.Default.ChevronRight` ("Sledeći
     * dan") u `DateNavigationRow` (`PuzzleView.kt`) kad `!canGoNext`
     * (`disabledContentColor = DS.inkMuted`, `disabledContainerColor` ostaje
     * transparentna nad `DS.fill` podlogom reda).
     */
    @Test
    fun nonTextPairsOverFillAreDistinguishable() {
        for ((label, p) in listOf("svetla" to LightColors, "tamna" to DarkColors)) {
            check("$label inkMuted/fill (ivica i palac prekidaca)", p, { it.inkMuted }, { it.fill }, 3.0)
            val r = contrast(p.line, p.fill)
            assertTrue(
                "$label line/fill daje %.3f — da je >= 3, `DS.line` bi smeo da omedji `DS.fill`".format(r),
                r < 3.0
            )
        }
    }


    /**
     * `BoxStyle.RULE` (zlatno pravilo) i `BoxStyle.WARNING` (upozorenje) u
     * lekcijama nose znacenje (CLAUDE.md, Faza 6d-2 brief: „Dve stvari koje
     * nose znacenje i ne idu na akcent") — idu na `DS.warning`/`DS.danger`,
     * ne na akcent lekcije. Test ispod meri protiv `DS.ground`, ali stvarna
     * podloga NA EKRANU je jedan stepen gora: kutija (`LBox`/`LBullet` u
     * `LearnView.kt`) crta sopstvenu providnu tintu (`color.copy(alpha =
     * 0.1f)`) preko `DS.ground` (`LessonDetailView`-ov skrol nema Card ni
     * Surface iza sebe — sedi direktno na `DS.ground` iz `MainActivity`-jevog
     * Box-a, linija ~641), i TAJ kompozit je stvarni piksel iza teksta.
     */
    @Test
    fun lessonBoxStylesMeetAA() {
        // `warning/ground` nose i tri `Icons.Default.Warning` upozorenja (Faza 8).
        check("tamna warning/ground", DarkColors, { it.warning }, { it.ground }, 4.5)
        check("svetla warning/ground", LightColors, { it.warning }, { it.ground }, 4.5)
        // `danger/ground` (svetla i tamna) dobija stvarnog potrosaca u Fazi 8,
        // Task 3: `Icons.Default.Flag` ("Predaj partiju") u `StepGameView.kt`
        // (`containerColor = Transparent`, `contentColor = DS.danger`, na
        // Column-u bez sopstvene pozadine -- nasledjuje `DS.ground` iz
        // `MainActivity.kt`-jevog Box-a).
        check("svetla danger/ground", LightColors, { it.danger }, { it.ground }, 4.5)
        check("tamna danger/ground", DarkColors, { it.danger }, { it.ground }, 4.5)

        // TELO i naslov kutije su `DS.ink` (`LearnView.LBox`). Meri se STVARAN kompozit
        // (`boja@10%` preko podloge kutije), ne priblizenje nad golom podlogom.
        for ((label, p) in listOf("svetla" to LightColors, "tamna" to DarkColors)) {
            for ((styleName, styleColor) in listOf(
                "INFO/null" to p.accent, "RULE" to p.warning, "WARNING" to p.danger
            )) {
                // Spec § 9 (Task 8): kutija je `boja@10%` preko `surface` (ne `ground`),
                // a naslov je od tada `ink` `Type.body` bold — isti par kao telo.
                checkPair("$label telo i naslov kutije ($styleName): ink na ${styleName}@10%% preko surface",
                    p.ink, over(styleColor, 0.1f, p.surface), 4.5)
            }
        }
    }

    /**
     * Kontrolna traka sata, popravka regresije nadjene u finalnom pregledu Faze 6d-2.
     *
     * Traka stoji IZMEDJU dve polovine sata koje su namerno fiksne (prate stranu u igri,
     * ne sistemsku temu). Prvi prelaz ove faze poslao je njenu podlogu na `DS.surface` a
     * polovine ostavio kakve jesu — svaki clan para „uredno" obradjen, par nikad
     * izmeren. U svetloj temi je `DS.surface` bukvalno `#FFFFFF`, ista boja kao bela
     * polovina ispod: sav je pao sa **14,63 na 1,000**. To nije kozmetika — traka nije
     * `clickable`, pa korisnik koji cilja vrh svoje polovine pogadja inertnu traku.
     *
     * Zato je podloga vracena na fiksnu (`ClockBarBackground`), a CEO sadrzaj trake cita
     * `DarkColors`, ne `DS.*`: fiksna povrsina dobija fiksne clanove, pa je par merljiv i
     * isti u obe teme.
     *
     * Sav prema CRNOJ polovini iznad trake ostaje nevidljiv (1,281 aktivna / 1,050 mirna)
     * i to je tvrdnja o STANJU, ne prag: bilo je tako i pre ove grane, i nijedna boja ne
     * prelazi 3:1 istovremeno prema `#FFFFFF` i prema `#121212` a da ostane u registru
     * sata. Upisano u „Poznata ogranicenja" u `CLAUDE.md`.
     */
    @Test
    fun clockControlBarIsReadableOverFixedHalves() {
        val bar = ClockBarBackground
        // Sav prema beloj polovini: WCAG ne-tekstualni prag 3:1. Izmereno 14,629
        // (aktivna), 11,652 (mirna, `#E5E5EA`), 11,205 (istek, `#FADAD8`).
        checkPair("sav traka/bela aktivna polovina", bar, Color(0xFFFFFFFF), 3.0)
        checkPair("sav traka/bela mirna polovina", bar, Color(0xFFE5E5EA), 3.0)
        checkPair("sav traka/bela polovina u isteku", bar, Color(0xFFFADAD8), 3.0)

        // Sadrzaj NA traci. `DS.ink` bi ovde u svetloj temi dao 1,19 — zato `DarkColors`.
        // Faza 8, Task 1: ovaj par (`DarkColors.ink`/`bar`) je i tint `ℹ️` ->
        // `Icons.Default.Info` dugmeta (sedi direktno na traci, bez kruga iza sebe).
        checkPair("DarkColors.ink na traci", DarkColors.ink, bar, 4.5)
        checkPair("akcent trake na traci", ClockBarAccent, bar, 4.5)
        // Cip vremenske kontrole crta akcent na SOPSTVENOM tintu preko trake i
        // zato ostaje @12% (iOS vrednost), 5,23.
        // Faza 8, Task 1: isti par je i tint `⏱️` -> `Icons.Default.Timer` ikone u
        // istom cipu (crta se u istoj boji kao tekst do sebe).
        checkPair("akcent trake na sopstvenom @12%% cipu",
            ClockBarAccent, over(ClockBarAccent, 0.12f, bar), 4.5)

        // Negativna polovina, kao `plainWhiteWouldFailOnTheDarkAccent`: dokaz da
        // `DarkColors` ovde NIJE stvar ukusa nego jedina vrednost koja radi.
        val svetliAkcentNaTraci = contrast(LightColors.accent, bar)
        assertTrue(
            "svetli akcent na traci daje %.3f — da je >= 4.5, traka bi smela `DS.accent`"
                .format(svetliAkcentNaTraci),
            svetliAkcentNaTraci < 4.5
        )
    }

    /**
     * Faza 8, Task 1: emoji -> Material ikone na sahovskom satu. Dva dugmeta dele
     * ISTI krug (`ClockBarWell` — belo@12% preko `ClockBarBackground`) i ISTI
     * omoguceni tint (`DarkColors.ink`): dugme „Zatvori" (uvek omoguceno) i dugme
     * za resetovanje sata u omogucenom stanju. Fiksan par, isti u obe teme jer ni
     * jedan clan nije adaptivan token.
     *
     * Info dugme (`ℹ️` -> `Icons.Default.Info`) sedi direktno na traci, bez kruga
     * iza sebe — ISTI par kao „DarkColors.ink na traci" u
     * `clockControlBarIsReadableOverFixedHalves` iznad (12,929), pa ne dobija
     * sopstvenu tvrdnju ovde; ovaj komentar ga imenuje kao drugog potrosaca.
     */
    @Test
    fun clockRoundButtonIconsAreReadable() {
        val well = over(ClockBarWell, ClockBarBackground)
        checkPair("DarkColors.ink na dugmetu (Zatvori / Resetuj, omoguceno)",
            DarkColors.ink, well, 4.5)
    }

    /**
     * Faza 8, Task 1: onemoguceno stanje dugmeta za resetovanje sata. Vidi
     * obrazlozenje `tint` naspram `Modifier.alpha` u komentaru uz samo dugme
     * (`ChessClockView.kt`, `ControlBar`). Prag je WCAG-ov ne-tekstualni 3:1 —
     * onemoguceni kontroli tehnicki nije potreban, ali je ovde ipak dostignut, za
     * razliku od odbacene `alpha(0.38f)` alternative (izmereno 2,75:1).
     */
    @Test
    fun clockResetIconDisabledStateIsReadable() {
        val well = over(ClockBarWell, ClockBarBackground)
        checkPair("DarkColors.inkMuted na dugmetu (Resetuj, onemoguceno)",
            DarkColors.inkMuted, well, 3.0)
    }

    /**
     * Faza 8, Task 1: dugme pusti/pauziraj (`▶️`/`⏸️` -> `Icons.Default.PlayArrow`/
     * `Pause`). Krug je `ClockBarAccent` (= `DarkColors.accent`, FIKSNO — ne
     * `DS.accent`, koji bi ovde bio pogresan jer krug ne prati temu). Tint je zato
     * `DarkColors.onAccent`, ne adaptivni `DS.onAccent`: ta dva se ovde slucajno
     * poklapaju brojcano (oba `#0B1022`), ali `DS.onAccent` bi bio POGRESAN IZBOR —
     * prati `DS.accent`, koji se menja sa temom, dok se krug ovde NE menja.
     */
    @Test
    fun clockPlayPauseIconIsReadableOnItsAccentCircle() {
        checkPair("DarkColors.onAccent na ClockBarAccent (pusti/pauziraj)",
            DarkColors.onAccent, ClockBarAccent, 4.5)
        // Negativna polovina, isti obrazac kao `plainWhiteWouldFailOnTheDarkAccent`:
        // dokaz da `DarkColors.onAccent` ovde NIJE proizvoljan izbor.
        val bela = contrast(Color.White, ClockBarAccent)
        assertTrue(
            "bela na ClockBarAccent daje %.2f — da je >= 4.5, DarkColors.onAccent ne bi bio potreban"
                .format(bela),
            bela < 4.5
        )
    }

    @Test
    fun everyAdaptiveTokenActuallyDiffersBetweenThemes() {
        val pairs = listOf<Pair<String, (ChesskoColors) -> Color>>(
            "accent" to { it.accent }, "ground" to { it.ground }, "surface" to { it.surface },
            "navBar" to { it.navBar }, "fill" to { it.fill }, "line" to { it.line },
            "ink" to { it.ink }, "inkMuted" to { it.inkMuted },
            "success" to { it.success }, "warning" to { it.warning },
            "danger" to { it.danger }, "onAccent" to { it.onAccent }
        )
        for ((name, get) in pairs) {
            assertTrue("$name je isti u obe teme — ili nije adaptivan, ili je greska",
                get(LightColors) != get(DarkColors))
        }
        // `scrim`, `onScrim` i `inkFixed` su NAMERNO isti u obe teme.
        assertTrue("scrim mora biti isti", LightColors.scrim == DarkColors.scrim)
        assertTrue("onScrim mora biti isti", LightColors.onScrim == DarkColors.onScrim)
        assertTrue("inkFixed mora biti isti", LightColors.inkFixed == DarkColors.inkFixed)
    }

    /**
     * Faza 6d-2, Task 4, Deo A. Cetiri kartice u Podesavanjima (jezik, statistika,
     * tezina, o aplikaciji) su izgubile `.border(1.dp, DS.line, ...)` — nijedan par u
     * paleti ne daje vidljivu ivicu (`line/fill` 1,10, `line/surface` 1,38, oba
     * daleko ispod WCAG-ovog ne-tekstualnog praga 3:1). Odvajanje od `DS.ground`
     * sada nosi ISKLJUCIVO `surface`/`ground` razlika u boji — isto sto iOS dobija
     * besplatno od nativne grouped liste.
     *
     * Prag je namerno nizak (dekorativno odvajanje, ne granica kontrole nad kojom
     * korisnik mora da vidi ivicu da bi bio funkcionalan) — donja granica je puna
     * preciznost stvarno izmerene vrednosti (isti float32-preko-Double put racuna
     * kao ostatak ove datoteke), ne WCAG prag. Ako `surface` i `ground` ikad postanu
     * ista boja, kartice nestaju bez ijedne druge posledice, i ovaj test to hvata.
     */
    @Test
    fun settingsCardsSeparateFromGround() {
        check("svetla surface/ground", LightColors, { it.surface }, { it.ground }, 1.14157084240998)
        check("tamna surface/ground", DarkColors, { it.surface }, { it.ground }, 1.1224798715262767)
    }

    /**
     * Dopuna otkrivena u pregledu Task-a 3: `DS.accent` kao TEKST nad `DS.surface` i
     * nad `DS.ground` nije imao nijednu tvrdnju, iako pozivnih mesta ima cetiri —
     * `LessonDetailView.kt:154` (broj lekcije, direktno na `DS.ground`, skrol bez
     * Card/Surface iza sebe), `LessonRenderer.kt:150`/`:175` (`LPieceRow`/
     * `LPieceValueTable`, isto direktno na `DS.ground`) i `LearnView.kt:482`
     * (naslov info panela u `PieceExplorer`-u, na `DS.surface`).
     *
     * Bezbedno je izmereno pre ove tvrdnje (nije popravka): 8,53/7,60 (surface),
     * 7,47/8,53 (ground) — sve daleko iznad AA praga 4,5. Test svejedno postoji da
     * moze da PADNE ako se `accent` ikad promeni.
     */
    @Test
    fun accentTextOnSurfaceAndGroundMeetsAA() {
        // `accent/surface` (Faza 8, Task 1) nosi i istu zvezdicu iz `textOnFillMeetsAA`
        // iznad kad red preseta NIJE izabran (`Color.Transparent` nad dijaloga
        // `Surface`-om koji je `DS.surface`).
        for ((label, p) in listOf("svetla" to LightColors, "tamna" to DarkColors)) {
            check("$label accent/surface", p, { it.accent }, { it.surface }, 4.5)
            check("$label accent/ground", p, { it.accent }, { it.ground }, 4.5)
        }
    }

    /**
     * Faza 9, Task 1: `LBox` naslov je do sada bio jedini clan koji nosi
     * stilsku boju (`accent`/`DS.warning`/`DS.danger`) i ima tvrdnju —
     * `lessonBoxStylesMeetAA` je meri protiv GOLOG `ground`-a, kao
     * konzervativnu aproksimaciju stvarnog kompozita, na PRAGU ZA TEKST (4,5).
     * Od ovog taska `LessonGlyphView`-ova `Icon` grana crta IKONU istim tintom
     * (`LearnView.LBox` sada prosledjuje `tint = color`, isto sto iOS radi —
     * `Image(systemName:).foregroundStyle(color)`, `Chessko/Views/LessonRenderer.swift:429-451`).
     * Ikona sedi na ISTOM kompozitu kao naslov i telo (`color.copy(alpha=0.1f)`
     * preko `DS.ground` — `LessonDetailView`-ov skrol nema Card ni Surface iza
     * sebe), ali je graficki objekat: WCAG prag je 3:1 (SC 1.4.11), ne 4,5.
     */
    @Test
    fun lessonBoxIconTintOnItsOwnTintMeetsNonTextThreshold() {
        for ((label, p) in listOf("svetla" to LightColors, "tamna" to DarkColors)) {
            // Spec § 9 (Task 8): podloga kutije je `boja@10%` preko `surface`.
            checkPair("$label LBox ikona (INFO/null) na accent@10%% tintu",
                p.accent, over(p.accent, 0.1f, p.surface), 3.0)
            checkPair("$label LBox ikona (WARNING) na danger@10%% tintu",
                p.danger, over(p.danger, 0.1f, p.surface), 3.0)
        }
        checkPair("tamna LBox ikona (RULE) na warning@10%% tintu",
            DarkColors.warning, over(DarkColors.warning, 0.1f, DarkColors.surface), 3.0)
        checkPair("svetla LBox ikona (RULE) na warning@10%% tintu",
            LightColors.warning, over(LightColors.warning, 0.1f, LightColors.surface), 3.0)
        // „Ikona u kutiji pravila": 4,99 / 7,13 (kutija nad `surface`); prag 4,9 / 7,0
        // hvata svako pogorsanje.
        checkPair("svetla RULE ikona (4,99)",
            LightColors.warning, over(LightColors.warning, 0.1f, LightColors.surface), 4.9)
        checkPair("tamna RULE ikona (7,13)",
            DarkColors.warning, over(DarkColors.warning, 0.1f, DarkColors.surface), 7.0)
    }

    /**
     * Faza 9: bedz ikone u `OpeningExerciseCard` (`LearnView.kt`). Bedz je `Box`
     * sa `.background(line.accentColor.copy(alpha=0.15f))` preko `DS.surface`
     * (cela kartica sedi na `DS.surface`), a `line.accentColor` je uvek
     * `DS.accent` — `LessonBlocks` prosledjuje jedan fiksan akcent svim
     * vezbama (vidi `LessonDetailView.kt` komentar „accentFor(id) OBRISANA").
     *
     * **PET stvarnih potrosaca**, ne dva. Ovaj komentar je do finalnog pregleda
     * grane pisao „dva" — bio je tacan kad ga je Task 1 napisao (tada su na
     * ovaj par isle samo `arrow.up.circle.fill` i `arrow.left.arrow.right` iz
     * lekcije `notation`), ali su ga Taskovi 2 i 3 pregazili ne azuriravsi ga.
     * Prebrojano po lekcijskim JSON fajlovima u `assets/lessons`, po tipu
     * kartice (put se namerno NE pise sa dzokerom: Kotlin blok-komentari se
     * ugnjezduju, pa `/` + `*` unutar KDoc-a otvara nov komentar i obara build):
     *   flame.fill (12)  shield.fill (8)  arrow.up.circle.fill (2)
     *   arrow.left.arrow.right (2)  eye.fill (2)
     * Par i prag su nepromenjeni — zastarela je bila samo brojka.
     * (Preostala dva `icon` imena koja ova kartica prima, `crown.fill` i
     * `l.joystick.fill`, su medju sest zadrzanih emoji-ja, pa ne nose `tint`.)
     *
     * `MateExerciseCard` (isti `@0,15f`) i `MatePuzzleCard` (`@0,2f`) dele OVAJ
     * tint/podlogu ali im par NIJE dodat, jer danas ne crtaju nijednu Material
     * ikonu: sva tri `icon` imena koja primaju (`crown.fill`,
     * `rectangle.portrait.fill`, `rhombus.fill`) su medju sest zadrzanih
     * emoji-ja, a emoji grana `tint` ne prima.
     * **To se drzi SLUCAJNO, ne po konstrukciji** — jedna buduca lekcija koja
     * `vs_engine` ili `mateIn` vezbi zada bilo koje drugo ime ikone odmah uvodi
     * par koji ovde nije izmeren. Ko to doda, neka dopise i tvrdnju.
     */
    @Test
    fun openingExerciseBadgeIconMeetsNonTextThreshold() {
        for ((label, p) in listOf("svetla" to LightColors, "tamna" to DarkColors)) {
            // Spec § 9 (Task 8): plocica ikone u kartici vezbe je `fill` + `ink`
            // (bila `accent@15%` + `accent`) — accent je samo za ono sto se tapa.
            checkPair("$label kartica vezbe: ink glif na fill plocici",
                p.ink, p.fill, 3.0)
        }
    }

    /**
     * Faza 9, Task 2: naslov lekcije (`LessonDetailView.kt:161-168`) crta ikonu u 50dp
     * kvadratu sa `.background(accent.copy(alpha = 0.2f))` preko `DS.ground` (skrol nema
     * Card/Surface iza sebe — isti razlog kao `lessonBoxIconTintOnItsOwnTintMeetsNonTextThreshold`
     * i `openingExerciseBadgeIconMeetsNonTextThreshold`, samo TRECI kompozit u ovoj datoteci
     * i nijedan postojeci test ga ne meri (svi ostali su @10%% na ground ili @15%% na surface).
     * `doc.icon` je pre ovog taska UVEK bio `Emoji` (bez ikakvog `tint`-a — emoji grana
     * `LessonGlyphView`-a ne prima boju uopste), pa par nije postojao. Sada je `Icon` za sva
     * cetiri doc.icon-a koja se pojavljuju u isporucenom sadrzaju
     * (`bolt.fill`/`flag.fill`/`flag.checkered`/`text.book.closed.fill` — provereno
     * `python3` pretragom `icon` polja na vrhu svih 36 lekcijskih JSON fajlova).
     *
     * Task 3 je zatvorio i peti, `square.grid.3x3.fill` (8 fajlova, lekcija „Tabla, figure
     * i kretanje") — brief Task-a 2 je predvidjao da ostane `Emoji`, ali je isto prebrojavanje
     * pokazalo da se taj simbol NIKAD ne javlja u telu lekcije, samo u zaglavlju, pa je
     * presudjen na `Icons.Filled.GridOn` (obrazlozeno u `LessonRenderer.kt`, na mestu u mapi).
     * Par koji ovaj test meri time nije promenjen — isti `tint` i ista podloga — nego je
     * dobio petog potrosaca, pa svih 36 fajlova sada prolazi kroz njega.
     *
     * IZMERENO OVIM testom (isti `over`/`contrast` put kao ostatak fajla): obe teme
     * prolaze sa velikom marginom, pa je donja granica WCAG prag (3:1), ne pinovana
     * vrednost.
     */
    @Test
    fun lessonHeaderIconMeetsNonTextThreshold() {
        for ((label, p) in listOf("svetla" to LightColors, "tamna" to DarkColors)) {
            // Task 8 (spec § 3/§ 9): plocica naslovne ikone je `fill` + `ink`.
            checkPair("$label naslov lekcije: ink ikona na fill plocici",
                p.ink, p.fill, 3.0)
        }
    }

    /** Scena na Putu je tamna u obe teme: tekst na njoj se meri na svakoj boji zida. */
    @Test
    fun pathSceneTextMeetsAA() {
        val walls = listOf(
            "sredina" to PathSceneColors.wallInner,
            "prelaz" to PathSceneColors.wallMiddle,
            "ivica" to PathSceneColors.wallOuter
        )
        for ((label, wall) in walls) {
            checkPair("scena, $label: naslov", PathSceneColors.ink, wall, 4.5)
            checkPair("scena, $label: podnaslov i dnevni cilj", PathSceneColors.inkSoft, wall, 4.5)
            checkPair("scena, $label: kvacica ispunjenog cilja", PathSceneColors.success, wall, 3.0)
            // Statusna traka nad scenom ima bele ikone.
            checkPair("scena, $label: statusna traka", Color.White, wall, 4.5)
        }
    }
}
