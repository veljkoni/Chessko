package com.veljkoni.chessko.logic

// MARK: - Strana table (spec § 13)
//
// JEDNA funkcija za velicinu table na svim ekranima sa tablom (Igra, Zadaci,
// koraci Puta, lekcija). Bez ijednog `android.*` / Compose uvoza, pa je JVM test
// pokriva (`BoardSizingTest`); isti racun na iOS-u je `Chessko/Models/BoardSizing.swift`.
// Sve vrednosti su u dp.
//
// Ekrani zovu funkciju sa velicinom SVOG prostora (`BoxWithConstraints`), koji je
// vec bez sistemskih traka, donje trake i rail-a — zato tamo `chromeTop`/
// `chromeBottom`/`railWidth` ostaju 0. Parametri postoje da bi se tabela iz spec-a
// (zadata u velicini PROZORA) mogla reprodukovati u testu.

object BoardSizing {
    /** Telefon (i uzak prozor): bez promene, do 560 (= `DS.maxBoardSide`). */
    const val PHONE_MAX_SIDE = 560f
    /** Tablet: do 800 — polje 100 dp, figure „do 100" (spec § 13). */
    const val TABLET_MAX_SIDE = 800f
    /** Eval traka pored table (spec § 13: „8 = eval traka"). */
    const val EVAL_BAR_RESERVE = 8f
    /** Panel uz tablu u pejzazu na tabletu. */
    const val TABLET_PANEL_WIDTH = 400f
    /** Portret na tabletu: „264 ≈ kartice + akcije". */
    const val TABLET_PORTRAIT_RESERVE = 264f
    /** Koraci Puta na telefonu: zatecena rezerva po visini (isto kao iOS). */
    const val STEP_PHONE_HEIGHT_RESERVE = 220f

    /** Vrednosti tokena `DS.Space.l` / `DS.Space.xl` (DS je Compose, ovde se ne uvozi). */
    const val SPACE_L = 16f
    const val SPACE_XL = 24f

    /** Tablet po visini: telefon u pejzazu je >= 600 dp sirok, ali nizak (~410). */
    const val TABLET_MIN_WIDTH_DP = 600
    const val TABLET_MIN_HEIGHT_DP = 480

    /**
     * Spec § 13: tablet = sirina prozora >= 600 (M3 Medium/Expanded). Uz to visina
     * >= 480, jer je telefon u pejzazu po sirini „Expanded" — bez toga bi dobio
     * tabletni raspored (panel 400 + tabla ~290). Citati iz `LocalConfiguration`
     * (`screenWidthDp`/`screenHeightDp`), isto kao prag rail-a (`useNavigationRail`).
     */
    fun isTabletWindow(widthDp: Int, heightDp: Int): Boolean =
        widthDp >= TABLET_MIN_WIDTH_DP && heightDp >= TABLET_MIN_HEIGHT_DP

    /**
     * Strana table u dp.
     *
     * @param phoneHeightReserve samo telefon — visina koju ekran cuva za sadrzaj
     *   koji nije tabla (zatecena logika ekrana, „telefon — bez promene"): u pejzazu
     *   je tabla uvek ogranicena visinom, u portretu samo ako je rezerva > 0.
     * @param phoneSideInset samo telefon — koliko se sa SVAKE strane table cuva za
     *   sadrzaj pored nje. Bez eval trake je 0 (tabla od ivice do ivice); sa njom
     *   pozivalac prosledjuje polovinu sirine trake i razmaka.
     */
    fun boardSide(
        width: Float,
        height: Float,
        isTablet: Boolean,
        isLandscape: Boolean,
        chromeTop: Float = 0f,
        chromeBottom: Float = 0f,
        railWidth: Float = 0f,
        phoneHeightReserve: Float = 0f,
        phoneSideInset: Float = 0f
    ): Float {
        if (!isTablet) {
            var s = width - 2 * phoneSideInset
            if (isLandscape || phoneHeightReserve > 0f) {
                // Spec pise samo `min(w, 560)`; telefon u pejzazu bi tako
                // dobio 560 na visini ~410 i prelio se. „Bez promene" = zatecena
                // granica po visini.
                s = minOf(s, height - chromeTop - chromeBottom - phoneHeightReserve)
            }
            return s.coerceIn(0f, PHONE_MAX_SIDE)
        }
        val s = if (!isLandscape) {
            minOf(
                width - 2 * SPACE_L - EVAL_BAR_RESERVE,
                height - chromeTop - chromeBottom - TABLET_PORTRAIT_RESERVE
            )
        } else {
            minOf(
                height - chromeTop - 2 * SPACE_XL,
                width - railWidth - TABLET_PANEL_WIDTH - 3 * SPACE_XL - EVAL_BAR_RESERVE
            )
        }
        return s.coerceIn(0f, TABLET_MAX_SIDE)
    }

    /**
     * Najmanja visina donje trake tabova, bez sistemskog inseta ispod nje. Uz veci
     * tekst traka raste. Crta je `ChesskoNavigationBar`.
     */
    const val TAB_BAR_HEIGHT = 56f

    // ── Igra u portretu (izgled „Vece") ─────────────────────────────────────────

    /**
     * Razmaci ekrana Igra u portretu, od vrha: traka sa „+" i podesavanjima, protivnik,
     * tabla, ko je na potezu, red poteza, akcije. Ekran cita ove brojeve, pa je
     * `contentHeight` stvarna visina svega osim table pri obicnoj velicini teksta.
     * iOS ima isto, sa dodirom 44 umesto 48.
     */
    data class GameChrome(
        val bar: Float,
        val opponentTop: Float,
        val opponentBottom: Float,
        val turnTop: Float,
        val turnBottom: Float,
        val actionsTop: Float,
        val actionsBottom: Float
    ) : BoardChrome {
        override val blocks: Float get() = BLOCKS

        /** Zbir razmaka i trake, bez sadrzaja. */
        override val spacing: Float
            get() = bar + opponentTop + opponentBottom + turnTop + turnBottom + actionsTop + actionsBottom

        /** Visina svega osim table pri obicnoj velicini teksta. */
        val contentHeight: Float get() = spacing + BLOCKS

        companion object {
            /**
             * Sadrzaj bez razmaka pri obicnoj velicini teksta: red protivnika (48), naslov
             * i red ispod njega (49), red poteza (dodir 48 i dve linije), akcije (48).
             */
            const val BLOCKS = 48f + 49f + 50f + 48f

            val REGULAR = GameChrome(
                bar = 48f, opponentTop = 2f, opponentBottom = 14f,
                turnTop = 16f, turnBottom = 12f, actionsTop = 16f, actionsBottom = 8f
            )

            /** Nizak ekran: isti sadrzaj, manji razmaci. */
            val TIGHT = GameChrome(
                bar = 48f, opponentTop = 0f, opponentBottom = 8f,
                turnTop = 8f, turnBottom = 6f, actionsTop = 4f, actionsBottom = 4f
            )
        }
    }

    data class GamePortrait(val side: Float, val chrome: GameChrome)

    /**
     * Samo uz uvecan tekst: ispod ovog udela pune strane tabla vise ne popusta, nego
     * ostaje puna, a ekran skroluje.
     */
    const val GAME_MIN_BOARD_SHARE = 0.55f

    /**
     * Najmanja tabla na ekranu Igra, uz bilo koji tekst. U niskom prozoru (podeljen
     * ekran) u kom ne staje ni ovolika, tabla ostaje puna, a ekran skroluje.
     */
    const val GAME_MIN_BOARD_SIDE = 200f

    /**
     * Tabla na ekranu Igra u portretu. Red akcija mora da stane bez skrolovanja, pa prvo
     * popustaju razmaci (`TIGHT`), a tek onda tabla, i to samo koliko mora.
     *
     * @param measuredBlocks izmerena visina sadrzaja BEZ razmaka (0 dok nije izmerena);
     *   vazi kad je veca od racunate — dvoredna poruka, veci tekst, visa slova. Razmaci
     *   su izostavljeni iz merenja da izbor `REGULAR`/`TIGHT` ne bi menjao ono sto se meri.
     * @param enlargedText tekst veci od podrazumevanog. Pri obicnoj velicini tabla se
     *   smanjuje do `GAME_MIN_BOARD_SIDE`, da se akcije vide.
     */
    fun gamePortrait(
        width: Float,
        height: Float,
        isTablet: Boolean,
        measuredBlocks: Float,
        enlargedText: Boolean,
        sideInset: Float = 0f
    ): GamePortrait {
        val p = portrait(
            width, height, isTablet, GameChrome.REGULAR, GameChrome.TIGHT, measuredBlocks, enlargedText, sideInset
        )
        return GamePortrait(p.side, p.chrome)
    }

    // ── Ekran sa tablom u portretu ──────────────────────────────────────────────

    /**
     * Ono sto ekran sa tablom crta oko nje: razmaci (biraju se prema visini) i sadrzaj
     * pri obicnoj velicini teksta.
     */
    interface BoardChrome {
        val spacing: Float
        val blocks: Float
    }

    data class Portrait<C : BoardChrome>(val side: Float, val chrome: C)

    /** Razmak iznad dugmadi na kraju partije preko interneta. */
    const val ONLINE_END_TOP = 4f

    /**
     * Kraj partije preko interneta zauzima mesto stanja, reda poteza i akcija, a tabla se
     * ne menja. Red poteza ostaje samo ako uz dugmad staje na ekran. `rows` su dva reda
     * igraca (rezultat u dva reda ih uveca), `buttons` dugmad kraja. iOS: isto ime.
     */
    fun onlineEndShowsRibbon(height: Float, side: Float, chrome: OnlineChrome, rows: Float, buttons: Float): Boolean {
        val left = height - chrome.bar - chrome.opponentTop - chrome.opponentBottom -
            chrome.playerTop - chrome.playerBottom - rows - side
        return left >= OnlineChrome.RIBBON_HEIGHT + ONLINE_END_TOP + buttons + chrome.actionsBottom
    }

    /**
     * Zajednicki racun za Igru, Zadatke i korake: sadrzaj iznad i ispod table mora da
     * stane bez skrolovanja, pa prvo popustaju razmaci (`tight`), a tek onda tabla.
     * Granice su `GAME_MIN_BOARD_SIDE` i, uz uvecan tekst, `GAME_MIN_BOARD_SHARE`.
     */
    fun <C : BoardChrome> portrait(
        width: Float,
        height: Float,
        isTablet: Boolean,
        regular: C,
        tight: C,
        measuredBlocks: Float,
        enlargedText: Boolean,
        sideInset: Float = 0f
    ): Portrait<C> {
        val full = boardSide(width, height, isTablet, isLandscape = false, phoneSideInset = sideInset)
        val fitsRegular = height - regular.spacing - maxOf(regular.blocks, measuredBlocks) >= full
        val chrome = if (fitsRegular) regular else tight
        val left = height - chrome.spacing - maxOf(chrome.blocks, measuredBlocks)
        val scrolls = left < GAME_MIN_BOARD_SIDE ||
            (enlargedText && left < full * GAME_MIN_BOARD_SHARE)
        return Portrait(if (scrolls) full else minOf(full, left), chrome)
    }

    /**
     * Zadaci i koraci Puta, od vrha: datum (na koraku zaglavlje), naslov sa redom ispod,
     * (korak: napredak), tabla, tezina i rejting, dugmad.
     */
    data class PuzzleChrome(
        val bar: Float,
        val barTop: Float,
        val titleTop: Float,
        val titleBottom: Float,
        val statsTop: Float,
        val statsBottom: Float,
        val actionsTop: Float,
        val actionsBottom: Float,
        override val blocks: Float
    ) : BoardChrome {
        override val spacing: Float
            get() = bar + barTop + titleTop + titleBottom + statsTop + statsBottom + actionsTop + actionsBottom

        companion object {
            /** Naslov i red ispod njega, dve cifre sa natpisom, dugme. */
            private const val PUZZLE_BLOCKS = 66f + 50f + 48f
            private const val STEP_BLOCKS = PUZZLE_BLOCKS + 46f

            val PUZZLE = PuzzleChrome(48f, 2f, 10f, 18f, 18f, 16f, 15f, 8f, PUZZLE_BLOCKS)
            val PUZZLE_TIGHT = PuzzleChrome(48f, 0f, 0f, 8f, 8f, 4f, 4f, 4f, PUZZLE_BLOCKS)
            val STEP = PuzzleChrome(56f, 0f, 8f, 14f, 14f, 12f, 8f, 8f, STEP_BLOCKS)
            val STEP_TIGHT = PuzzleChrome(56f, 0f, 0f, 6f, 6f, 4f, 4f, 4f, STEP_BLOCKS)
        }
    }

    /**
     * Partija preko interneta: traka, protivnik, tabla, ti, traka stanja, red poteza,
     * akcije. Blokovi su stalne visine, pa poruke o vezi i remiju ne pomeraju tablu.
     * iOS: `BoardSizing.OnlineChrome`.
     */
    data class OnlineChrome(
        val bar: Float,
        val opponentTop: Float,
        val opponentBottom: Float,
        val playerTop: Float,
        val playerBottom: Float,
        val actionsTop: Float,
        val actionsBottom: Float
    ) : BoardChrome {
        override val blocks: Float get() = 2 * ROW_HEIGHT + STATUS_HEIGHT + RIBBON_HEIGHT + 48f
        override val spacing: Float
            get() = bar + opponentTop + opponentBottom + playerTop + playerBottom + actionsTop + actionsBottom

        companion object {
            /** Red igraca (ime i „Na potezu"). */
            const val ROW_HEIGHT = 52f
            /** Stanje partije: rok za prvi potez i stanje, svako u jednom redu. */
            const val STATUS_HEIGHT = 56f
            /** Red poteza. Ponuda remija (tekst i dva dugmeta) zauzme i stanje i ovaj red. */
            const val RIBBON_HEIGHT = 50f
            val REGULAR = OnlineChrome(52f, 2f, 10f, 10f, 4f, 8f, 4f)
            // Traka je i ovde 52: dodir od 48 i njen razmak ne mogu nize.
            val TIGHT = OnlineChrome(52f, 0f, 4f, 4f, 2f, 2f, 2f)
        }
    }

    /** Partija u koraku: zaglavlje, protivnik, tabla, ti, podnozje (poruka i dugme). */
    data class StepGameChrome(val gap: Float) : BoardChrome {
        override val blocks: Float get() = 48f + 48f + FOOTER_HEIGHT
        override val spacing: Float get() = HEADER_HEIGHT + gap * 5

        companion object {
            const val HEADER_HEIGHT = 56f
            const val FOOTER_HEIGHT = 80f
            val REGULAR = StepGameChrome(12f)
            val TIGHT = StepGameChrome(2f)
        }
    }
}
