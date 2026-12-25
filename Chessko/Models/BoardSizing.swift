import Foundation

// MARK: - Strana table (spec § 13)
//
// JEDNA funkcija za veličinu table na svim ekranima sa tablom (Igra, Zadaci,
// koraci Puta, lekcija). Foundation-only, da je `swift test` pokrije; isti račun
// na Androidu je `logic/BoardSizing.kt` (testovi reprodukuju tabelu iz § 13 na
// obe platforme).
//
// Ekrani zovu funkciju sa veličinom SVOG prostora (GeometryReader), koji je već
// bez navigacione trake i trake tabova — zato tamo `chromeTop`/`chromeBottom`/
// `railWidth` ostaju 0. Parametri postoje da bi se tabela iz spec-a (zadata u
// veličini PROZORA) mogla reprodukovati u testu.

/// Ono što ekran sa tablom crta oko nje: razmaci (biraju se prema visini) i
/// sadržaj pri običnoj veličini teksta.
protocol BoardChrome: Equatable, Sendable {
    var spacing: CGFloat { get }
    var blocks: CGFloat { get }
}

enum BoardSizing {
    /// Telefon (i uzak prozor na tabletu): bez promene, do 560 (= `DS.maxBoardSide`).
    static let phoneMaxSide: CGFloat = 560
    /// Tablet: do 800 — polje 100 pt, figure „do 100 pt" (spec § 13).
    static let tabletMaxSide: CGFloat = 800
    /// Eval traka pored table (spec § 13: „8 = eval traka").
    static let evalBarReserve: CGFloat = 8
    /// Panel uz tablu u pejzažu na tabletu.
    static let tabletPanelWidth: CGFloat = 400
    /// Portret na tabletu: „264 ≈ kartice + akcije".
    static let tabletPortraitReserve: CGFloat = 264

    /// Koraci Puta na telefonu: zatečena rezerva po visini (zaglavlje, uputstvo,
    /// napomena), da tabla u pejzažu ne proguta ekran.
    static let stepPhoneHeightReserve: CGFloat = 220

    // Vrednosti tokena (`DS.Space.l` / `DS.Space.xl`); `DS` živi u SwiftUI fajlu
    // koji testni paket ne kompajlira.
    static let spaceL: CGFloat = 16
    static let spaceXL: CGFloat = 24

    /// Strana table.
    ///
    /// - Parameters:
    ///   - isTablet: širina prozora ≥ 600 **i** niži prozor nije telefon u
    ///     pejzažu (iOS: `horizontalSizeClass` i `verticalSizeClass` oba `.regular`;
    ///     Android `isTabletWindow`). Split View / Slide Over / uzak prozor = telefon.
    ///   - phoneHeightReserve: samo telefon — visina koju ekran čuva za sadržaj
    ///     koji nije tabla (zatečena logika ekrana, „telefon — bez promene"): u
    ///     pejzažu je tabla uvek ograničena visinom, u portretu samo ako je
    ///     rezerva > 0 (koraci Puta, 220).
    ///   - phoneSideInset: samo telefon — koliko se sa SVAKE strane table čuva za
    ///     sadržaj pored nje. Bez eval trake je 0 (tabla od ivice do ivice); sa njom
    ///     pozivalac prosleđuje polovinu širine trake i razmaka.
    static func boardSide(
        width: CGFloat,
        height: CGFloat,
        isTablet: Bool,
        isLandscape: Bool,
        chromeTop: CGFloat = 0,
        chromeBottom: CGFloat = 0,
        railWidth: CGFloat = 0,
        phoneHeightReserve: CGFloat = 0,
        phoneSideInset: CGFloat = 0
    ) -> CGFloat {
        if !isTablet {
            var s = width - 2 * phoneSideInset
            if isLandscape || phoneHeightReserve > 0 {
                // Spec piše samo `min(w, 560)`; telefon u pejzažu bi tako
                // dobio 560 na visini ~390 i prelio se. „Bez promene" = zatečena
                // granica po visini.
                s = min(s, height - chromeTop - chromeBottom - phoneHeightReserve)
            }
            return clamp(s, max: phoneMaxSide)
        }
        let s: CGFloat
        if !isLandscape {
            s = min(width - 2 * spaceL - evalBarReserve,
                    height - chromeTop - chromeBottom - tabletPortraitReserve)
        } else {
            s = min(height - chromeTop - 2 * spaceXL,
                    width - railWidth - tabletPanelWidth - 3 * spaceXL - evalBarReserve)
        }
        return clamp(s, max: tabletMaxSide)
    }

    // MARK: Igra u portretu (izgled „Veče")

    /// Razmaci ekrana Igra u portretu, od vrha: traka sa „+" i podešavanjima,
    /// protivnik, tabla, ko je na potezu, red poteza, akcije. Ekran čita ove brojeve,
    /// pa je `contentHeight` stvarna visina svega osim table pri običnoj veličini teksta.
    struct GameChrome: BoardChrome {
        let bar: CGFloat
        let opponentTop: CGFloat
        let opponentBottom: CGFloat
        let turnTop: CGFloat
        let turnBottom: CGFloat
        let actionsTop: CGFloat
        let actionsBottom: CGFloat

        /// Sadržaj bez razmaka pri običnoj veličini teksta: red protivnika i naslov (po dva
        /// reda teksta, najviše 48), red poteza (dodir 44 i dve linije) i akcije (44).
        static let blocks: CGFloat = 48 + 48 + 46 + 44
        var blocks: CGFloat { Self.blocks }

        static let regular = GameChrome(bar: 48, opponentTop: 2, opponentBottom: 14,
                                        turnTop: 16, turnBottom: 12,
                                        actionsTop: 16, actionsBottom: 8)
        /// Nizak ekran: isti sadržaj, manji razmaci.
        static let tight = GameChrome(bar: 44, opponentTop: 0, opponentBottom: 8,
                                      turnTop: 8, turnBottom: 6,
                                      actionsTop: 4, actionsBottom: 4)

        /// Zbir razmaka i trake, bez sadržaja.
        var spacing: CGFloat {
            bar + opponentTop + opponentBottom + turnTop + turnBottom + actionsTop + actionsBottom
        }

        /// Visina svega osim table pri običnoj veličini teksta.
        var contentHeight: CGFloat { spacing + Self.blocks }
    }

    struct GamePortrait: Equatable, Sendable {
        let side: CGFloat
        let chrome: GameChrome
    }

    /// Samo uz uvećan tekst: ispod ovog udela pune strane tabla više ne popušta, nego
    /// ostaje puna, a ekran skroluje.
    static let gameMinBoardShare: CGFloat = 0.55

    /// Najmanja tabla na ekranu Igra, uz bilo koji tekst. U niskom prozoru u kom ne staje
    /// ni ovolika, tabla ostaje puna, a ekran skroluje.
    static let gameMinBoardSide: CGFloat = 200

    /// Tabla na ekranu Igra u portretu. Red akcija mora da stane bez skrolovanja, pa
    /// prvo popuštaju razmaci (`tight`), a tek onda tabla, i to samo koliko mora.
    /// `measuredBlocks` je izmerena visina sadržaja BEZ razmaka (0 dok nije izmerena);
    /// važi kad je veća od računate — dvoredna poruka, veći tekst, viša slova. Razmaci su
    /// izostavljeni iz merenja da izbor `regular`/`tight` ne bi menjao ono što se meri.
    /// `enlargedText`: tekst veći od podrazumevanog. Pri običnoj veličini tabla se smanjuje
    /// do `gameMinBoardSide`, da se akcije vide.
    static func gamePortrait(
        width: CGFloat,
        height: CGFloat,
        isTablet: Bool,
        measuredBlocks: CGFloat,
        enlargedText: Bool,
        sideInset: CGFloat = 0
    ) -> GamePortrait {
        let p = portrait(width: width, height: height, isTablet: isTablet,
                         regular: GameChrome.regular, tight: .tight,
                         measuredBlocks: measuredBlocks, enlargedText: enlargedText,
                         sideInset: sideInset)
        return GamePortrait(side: p.side, chrome: p.chrome)
    }

    // MARK: Ekran sa tablom u portretu

    /// Kraj partije preko interneta zauzima mesto stanja, reda poteza i akcija, a tabla
    /// se ne menja. Red poteza ostaje samo ako uz dugmad staje na ekran. `rows` su dva
    /// reda igrača (rezultat u dva reda ih uveća), `buttons` dugmad kraja.
    static func onlineEndShowsRibbon(height: CGFloat, side: CGFloat, chrome: OnlineChrome,
                                     rows: CGFloat, buttons: CGFloat) -> Bool {
        let left = height - chrome.bar - chrome.opponentTop - chrome.opponentBottom
            - chrome.playerTop - chrome.playerBottom - rows - side
        return left >= OnlineChrome.ribbonHeight + onlineEndTop + buttons + chrome.actionsBottom
    }

    /// Razmak iznad dugmadi na kraju partije.
    static let onlineEndTop: CGFloat = 8

    /// Zajednički račun za Igru, Zadatke i korake: sadržaj iznad i ispod table mora
    /// da stane bez skrolovanja, pa prvo popuštaju razmaci (`tight`), a tek onda
    /// tabla. Granice su `gameMinBoardSide` i, uz uvećan tekst, `gameMinBoardShare`.
    static func portrait<C: BoardChrome>(
        width: CGFloat,
        height: CGFloat,
        isTablet: Bool,
        regular: C,
        tight: C,
        measuredBlocks: CGFloat,
        enlargedText: Bool,
        sideInset: CGFloat = 0
    ) -> (side: CGFloat, chrome: C) {
        let full = boardSide(width: width, height: height, isTablet: isTablet,
                             isLandscape: false, phoneSideInset: sideInset)
        let fitsRegular = height - regular.spacing - max(regular.blocks, measuredBlocks) >= full
        let chrome = fitsRegular ? regular : tight
        let left = height - chrome.spacing - max(chrome.blocks, measuredBlocks)
        let scrolls = left < gameMinBoardSide
            || (enlargedText && left < full * gameMinBoardShare)
        return (scrolls ? full : min(full, left), chrome)
    }

    // MARK: Zadaci i koraci Puta u portretu

    /// Od vrha: datum (samo tab Zadaci), naslov sa redom ispod, (korak: napredak),
    /// tabla, težina i rejting, dugmad.
    struct PuzzleChrome: BoardChrome {
        /// Red sa datumom; 0 na koraku (tamo je sistemska navigaciona traka).
        let bar: CGFloat
        let barTop: CGFloat
        let titleTop: CGFloat
        let titleBottom: CGFloat
        let statsTop: CGFloat
        let statsBottom: CGFloat
        let actionsTop: CGFloat
        let actionsBottom: CGFloat
        /// Naslov i red ispod njega, (napredak), dve cifre sa natpisom, dugme.
        let blocks: CGFloat

        var spacing: CGFloat {
            bar + barTop + titleTop + titleBottom + statsTop + statsBottom + actionsTop + actionsBottom
        }

        static let puzzle = PuzzleChrome(bar: 44, barTop: 2, titleTop: 10, titleBottom: 18,
                                         statsTop: 18, statsBottom: 16,
                                         actionsTop: 15, actionsBottom: 8, blocks: 64 + 48 + 46)
        static let puzzleTight = PuzzleChrome(bar: 44, barTop: 0, titleTop: 0, titleBottom: 8,
                                              statsTop: 8, statsBottom: 4,
                                              actionsTop: 4, actionsBottom: 4, blocks: 64 + 48 + 46)
        static let step = PuzzleChrome(bar: 0, barTop: 0, titleTop: 8, titleBottom: 14,
                                       statsTop: 14, statsBottom: 12,
                                       actionsTop: 8, actionsBottom: 8, blocks: 64 + 44 + 48 + 46)
        static let stepTight = PuzzleChrome(bar: 0, barTop: 0, titleTop: 0, titleBottom: 8,
                                            statsTop: 8, statsBottom: 4,
                                            actionsTop: 4, actionsBottom: 4, blocks: 64 + 44 + 48 + 46)
    }

    /// Partija u koraku: protivnik, tabla, ti, podnožje (poruka i dugme).
    struct StepGameChrome: BoardChrome {
        /// Razmak iznad i ispod svakog od tri reda.
        let gap: CGFloat
        /// Dva reda igrača (48) i podnožje (`footerHeight`).
        var blocks: CGFloat { 48 + 48 + Self.footerHeight }
        var spacing: CGFloat { gap * 5 }

        static let footerHeight: CGFloat = 76
        static let regular = StepGameChrome(gap: 12)
        static let tight = StepGameChrome(gap: 4)
    }

    /// Partija preko interneta: traka, protivnik, tabla, ti, traka stanja, red poteza,
    /// akcije. Blokovi su stalne visine, pa poruke o vezi i remiju ne pomeraju tablu.
    struct OnlineChrome: BoardChrome {
        let bar: CGFloat
        let opponentTop: CGFloat
        let opponentBottom: CGFloat
        let playerTop: CGFloat
        let playerBottom: CGFloat
        let actionsTop: CGFloat
        let actionsBottom: CGFloat

        /// Red igrača (ime i „Na potezu").
        static let rowHeight: CGFloat = 52
        /// Stanje partije: rok za prvi potez i stanje, svako u jednom redu.
        static let statusHeight: CGFloat = 56
        /// Red poteza. Ponuda remija (tekst i dva dugmeta) zauzme i stanje i ovaj red.
        static let ribbonHeight: CGFloat = 46
        static let blocks: CGFloat = 2 * rowHeight + statusHeight + ribbonHeight + 44
        var blocks: CGFloat { Self.blocks }
        var spacing: CGFloat {
            bar + opponentTop + opponentBottom + playerTop + playerBottom + actionsTop + actionsBottom
        }

        static let regular = OnlineChrome(bar: 52, opponentTop: 2, opponentBottom: 10,
                                          playerTop: 10, playerBottom: 4,
                                          actionsTop: 8, actionsBottom: 4)
        static let tight = OnlineChrome(bar: 48, opponentTop: 0, opponentBottom: 4,
                                        playerTop: 4, playerBottom: 2,
                                        actionsTop: 2, actionsBottom: 2)
    }

    private static func clamp(_ s: CGFloat, max upper: CGFloat) -> CGFloat {
        Swift.max(0, Swift.min(s, upper))
    }
}
