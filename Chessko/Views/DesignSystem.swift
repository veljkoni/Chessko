import SwiftUI
import CoreText

// MARK: - Dizajn tokeni
//
// Jedan izvor istine za boje, tipografiju i razmake.
// Pravac „Tiho i precizno" (spec 5.6): neutralne podloge, jedan uzdržan
// akcent izveden iz #17234f, tabla je jedina zasićena stvar na ekranu.
//
// Akcent je FIKSAN — ne menja se sa temom table. Boje vezane za tablu
// (polja, poslednji potez, legalni potezi, šah) i dalje dolaze iz BoardTheme.

extension Color {
    /// Boja koja se sama razrešava po svetloj/tamnoj temi.
    static func adaptive(light: String, dark: String) -> Color {
        Color(UIColor { traits in
            traits.userInterfaceStyle == .dark
                ? UIColor(Color(hex: dark))
                : UIColor(Color(hex: light))
        })
    }
}

enum DS {

    // MARK: Boje

    static let accent   = Color.adaptive(light: "#2E4A8A", dark: "#8FAEF0")
    static let ground   = Color.adaptive(light: "#EDF0F6", dark: "#0B1022")
    static let surface  = Color.adaptive(light: "#FFFFFF", dark: "#151C34")
    /// Traka tabova i navigacija su iste boje kao ekran.
    static let navBar   = ground
    static let fill     = Color.adaptive(light: "#E1E6F0", dark: "#1E2740")
    static let line     = Color.adaptive(light: "#D6DCE8", dark: "#232C46")
    static let ink      = Color.adaptive(light: "#121A33", dark: "#EEF1F7")
    static let inkMuted = Color.adaptive(light: "#5E6780", dark: "#8B93A7")

    /// Semantičke boje — nose značenje, nisu ukras. Ostaju u boji i u
    /// dizajnu koji je inače neutralan.
    static let success = Color.adaptive(light: "#28704A", dark: "#6FCF97")
    static let warning = Color.adaptive(light: "#865F21", dark: "#E0B252")
    static let danger  = Color.adaptive(light: "#B3261E", dark: "#F2857A")

    /// Zatamnjenje ispod modalnih preklopa (promocija, izbor boje, kraj
    /// partije). Namerno isto u obe teme — preklop je uvek taman.
    static let scrim   = Color.black.opacity(0.55)
    /// Tekst i ikone NA scrim-u. Namerno bela u obe teme.
    static let onScrim = Color.white
    /// Taman tekst zakovan tako da se NE invertuje u tamnoj temi.
    /// Za površine koje same ne prate temu: beli taster na scrim-u, čip u boji
    /// upozorenja, i slično — tamo `DS.ink` ne valja jer bi u tamnoj temi
    /// postao skoro beo na svetloj podlozi. Vrednost je svetla varijanta `ink`-a.
    static let inkFixed = Color(hex: "#121A33")

    /// Tekst i ikone NA `DS.accent` podlozi. MORA da bude adaptivan, za razliku
    /// od `onScrim`-a: `accent` menja svetlinu izmedju tema (taman `#2E4A8A` u
    /// svetloj, svetao `#8FAEF0` u tamnoj), pa nijedna fiksna boja teksta ne
    /// radi u obe — bela na svetlom akcentu pada ispod AA.
    static let onAccent = Color.adaptive(light: "#FFFFFF", dark: "#0B1022")

    // MARK: Razmaci

    enum Space {
        static let xs: CGFloat = 4
        static let s:  CGFloat = 8
        static let m:  CGFloat = 12
        static let l:  CGFloat = 16
        static let xl: CGFloat = 24
    }

    /// Najveca stranica table na TELEFONU (i u uskom prozoru na tabletu). Tablet
    /// ide do `BoardSizing.tabletMaxSide` (spec § 13). Obe vrednosti zive u
    /// `BoardSizing` (testirano u `swift test`); ekrani zovu `BoardSizing.boardSide`.
    static let maxBoardSide: CGFloat = BoardSizing.phoneMaxSide

    // MARK: Radijusi

    enum Radius {
        static let s: CGFloat = 8
        static let m: CGFloat = 12
        static let l: CGFloat = 16
    }
}

// MARK: - Fontovi (spec „Veče", „Slova")

/// Ugrađeni fontovi iz `Content/fonts`. Registruju se u kodu jer projekat nema
/// sopstveni `Info.plist` sa `UIAppFonts`. PostScript imena = imena fajlova.
/// Svaki je JEDAN statični rez (vizuelno ~430): nikad mu ne tražiti `.bold`/
/// `.semibold`, sistem bi podebljanje lažirao.
enum FontRegistry {
    static let fraunces = "Fraunces-Vece"
    /// Samo `0-9 : . , + -`, sve cifre iste širine — za sat koji otkucava.
    static let frauncesDigits = "Fraunces-VeceCifre"
    static let literata = "Literata-Vece"

    /// Zove se jednom, iz `ChesskoApp.init`. Neuspeh se loguje; `Font.dsSerif` i
    /// `Font.dsClock` tada padaju na sistemski serif.
    static func registerAll() {
        for name in [fraunces, frauncesDigits, literata] {
            guard let url = Bundle.main.url(forResource: name, withExtension: "ttf",
                                            subdirectory: "Content/fonts") else {
                print("FontRegistry: nema fajla \(name).ttf u Content/fonts")
                continue
            }
            var error: Unmanaged<CFError>?
            if !CTFontManagerRegisterFontsForURL(url as CFURL, .process, &error) {
                print("FontRegistry: registracija \(name) nije uspela: \(String(describing: error?.takeRetainedValue()))")
            }
        }
    }

    static func isAvailable(_ name: String) -> Bool {
        UIFont(name: name, size: 12) != nil
    }
}

// MARK: - Tipografska skala
//
// Dve porodice: serif (naslovi, imena, veliki brojevi, cifre sata) i sistemski font
// (sve ostalo). Sistemski stilovi idu kroz Font.appFont da bi se zadržale uvećane
// veličine na Mac-u (vidi Chessko/Logic/PlatformHelper.swift). Sve prati veličinu
// teksta iz sistema.

extension Font {
    /// Serif za naslove: pismo po jeziku APLIKACIJE (`titleFace`), jedan rez —
    /// bez `.weight`. Ceo UI se pri promeni jezika gradi ponovo (`ContentView.id`).
    @MainActor
    static func dsSerif(_ size: CGFloat, relativeTo style: Font.TextStyle) -> Font {
        let name: String
        switch titleFace(languageCode: LocalizationManager.shared.effectiveCode) {
        case .fraunces: name = FontRegistry.fraunces
        case .literata: name = FontRegistry.literata
        case .systemSerif: return systemSerif(size)
        }
        guard FontRegistry.isAvailable(name) else { return systemSerif(size) }
        return .custom(name, size: Font.appSize(size), relativeTo: style)
    }

    /// Serif za tekst koji je uvek latinica i cifre (kod uređaja, „3+2"): Fraunces na
    /// svim jezicima, pa na hindiju i kineskom ne pada na manji sistemski stil.
    static func dsLatinSerif(_ size: CGFloat, relativeTo style: Font.TextStyle) -> Font {
        guard FontRegistry.isAvailable(FontRegistry.fraunces) else { return systemSerif(size) }
        return .custom(FontRegistry.fraunces, size: Font.appSize(size), relativeTo: style)
    }

    /// Cifre sata koji otkucava: isto pismo na svim jezicima, jednake širine.
    static func dsClock(_ size: CGFloat) -> Font {
        guard FontRegistry.isAvailable(FontRegistry.frauncesDigits) else {
            return .system(size: scaledSize(size, relativeTo: .largeTitle), design: .serif).monospacedDigit()
        }
        return .custom(FontRegistry.frauncesDigits, size: Font.appSize(size), relativeTo: .largeTitle)
    }

    /// Naslovi za pisma bez ugrađenog serifa (zh, hi). Stil teksta, ne veličina:
    /// samo tako naslov sam prati promenu veličine teksta iz sistema. Uzima se
    /// stil najbliži traženoj veličini (33 → 34, 26 → 28, 24 i 22 → 22).
    private static func systemSerif(_ size: CGFloat) -> Font {
        let style: Font.TextStyle = size >= 30 ? .largeTitle : size >= 25 ? .title : size >= 21 ? .title2 : .title3
        return .system(style, design: .serif)
    }

    /// Sistemski font proizvoljne veličine ne prati sam veličinu teksta iz sistema,
    /// pa se ona skalira ovde. Vrednost se računa kad se `body` pogleda izračuna.
    private static func scaledSize(_ size: CGFloat, relativeTo style: Font.TextStyle) -> CGFloat {
        let uiStyle: UIFont.TextStyle
        switch style {
        case .largeTitle: uiStyle = .largeTitle
        case .title: uiStyle = .title1
        case .title2: uiStyle = .title2
        case .title3: uiStyle = .title3
        default: uiStyle = .body
        }
        return UIFontMetrics(forTextStyle: uiStyle).scaledValue(for: Font.appSize(size))
    }

    /// Naslov ekrana, 33.
    @MainActor static var dsScreen: Font { dsSerif(33, relativeTo: .largeTitle) }
    /// Naslov, 24.
    @MainActor static var dsTitle: Font { dsSerif(24, relativeTo: .title2) }
    /// Naslov sekcije i ime igrača, 22.
    @MainActor static var dsSection: Font { dsSerif(22, relativeTo: .title3) }
    /// Veliki broj, 26.
    @MainActor static var dsNumber: Font { dsSerif(26, relativeTo: .title) }

    /// Telo lekcije, 16,5, sistemski font. Pogled koji ga koristi treba da čita
    /// `@Environment(\.dynamicTypeSize)` da bi se osvežio pri promeni veličine.
    static var dsReading: Font { .system(size: scaledSize(16.5, relativeTo: .body)) }
    /// Naslov pod-bloka ili reda.
    static var dsHeading: Font { .appFont(.headline) }
    /// Osnovni tekst.
    static var dsBody: Font { .appFont(.subheadline) }
    /// Prigušen, sitan tekst — podnaslovi, oznake.
    static var dsCaption: Font { .appFont(.caption) }
    /// Red ispod imena i ispod naslova, 13.
    static var dsFootnote: Font { .appFont(.footnote) }
    /// Potezi u redu ispod table i u listi, 15 medium, tabularne cifre.
    static var dsMoves: Font { .appFont(.subheadline).weight(.medium).monospacedDigit() }
    /// Potezi i rejting: sistemski font sa tabularnim ciframa.
    static var dsMono: Font { .system(.footnote).monospacedDigit() }
    /// Najsitniji tekst (11 pt = `caption2`) — Android `Type.label`. Labela ispod
    /// ikone, segmenti, oznaka „FIDE" (spec § 0 skala).
    static var dsLabel: Font { .appFont(.caption2) }
}

/// Natpis u traci tabova: 11,5 semibold, raste kao `caption2`. Modifikator, a ne
/// `Font`: `@ScaledMetric` čita okruženje na mestu primene, pa poštuje granicu
/// `.dynamicTypeSize(...)` trake i menja se čim se promeni veličina teksta.
private struct DSTabLabelFont: ViewModifier {
    @ScaledMetric(relativeTo: .caption2) private var size: CGFloat = 11.5
    func body(content: Content) -> some View {
        content.font(.system(size: size, weight: .semibold))
    }
}

extension View {
    func dsTabLabel() -> some View { modifier(DSTabLabelFont()) }
}

// MARK: - Globalna pravila upotrebe (dizajnerski pregled, spec § 3)
//
// Jedno mesto za karticu i naslov sekcije. Android ima iste u
// `ChesskoAndroid/.../ui/theme/Components.kt` (`Modifier.dsCard()`, `DSSectionHeader`).

extension View {
    /// Kartica = `DS.surface` + ivica 1 pt `DS.line`, u obe teme (spec § 3).
    /// `line` nad `ground` je 1,21 / 1,37 — ivica je dekorativna; kartica se
    /// prepoznaje po sadržaju. `DS.fill` NIJE kartica.
    func dsCard(radius: CGFloat = DS.Radius.m) -> some View {
        self
            .background(DS.surface, in: RoundedRectangle(cornerRadius: radius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .strokeBorder(DS.line, lineWidth: 1)
            )
    }
}

/// Naslov sekcije: serif `dsSection`, `DS.ink`.
/// U `List` sekciji zamenjuje sistemski sivi naslov (`#85858B`, 3,29 ✕).
struct DSSectionHeader: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text)
            .font(.dsSection)
            .foregroundStyle(DS.ink)
            .textCase(nil)
    }
}
