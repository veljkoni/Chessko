import Foundation

// MARK: - Množine i brojevi po jeziku aplikacije (spec § 3, § 16)
//
// Foundation-only, pa se kompajlira i u SwiftPM paket i pokriven je testovima
// (`Tests/ChesskoEngineTests/LocalFormatTests.swift`). Android ima isti fajl,
// istih pravila: `ChesskoAndroid/.../logic/LocalFormat.kt`.
//
// Zašto sopstvena pravila a ne String Catalog plural varijante: aplikacija bira
// jezik SAMA (`LocalizationManager` zamenjuje `Bundle.main`), a `Loc()`/`LocF()`
// idu kroz `Bundle.localizedString(forKey:)`. Rešavanje `.stringsdict` varijanti
// kroz taj put zavisi od toga da li `String(format:)` dobije lokal i da li
// zamenjen bundle vrati format-proksi — što se bez simulatora ne može dokazati.
// Ovde je izbor kategorije čista funkcija sa testom, a tekst svake kategorije je
// običan ključ u katalogu (`<osnova>#one|few|many|other`). Isto pravilo, isti
// ključevi na obe platforme.

// MARK: - Pismo naslova (spec „Veče", „Slova")

/// Kojim se pismom pišu naslovi, imena i veliki brojevi. Zavisi od jezika APLIKACIJE,
/// ne telefona: Fraunces nema ćirilicu, kineske znake ni devanagari.
/// Android: `TitleFace` u `ui/theme/Type.kt`.
enum TitleFace: Sendable { case fraunces, literata, systemSerif }

/// `sr en fr de it` → Fraunces, `ru` → Literata, ostalo (i nepoznato) → sistemski serif.
func titleFace(languageCode: String) -> TitleFace {
    switch languageCode.split(separator: "-").first.map(String.init) ?? languageCode {
    case "sr", "en", "fr", "de", "it": return .fraunces
    case "ru": return .literata
    default: return .systemSerif
    }
}

/// CLDR kategorija množine za CELE brojeve (aplikacija množi samo cele).
enum PluralCategory: String, CaseIterable, Sendable {
    case one, few, many, other
}

enum PluralRules {

    /// CLDR pravila za osam jezika aplikacije, samo celobrojna grana:
    /// - `sr`: one (…1 osim …11), few (…2–4 osim …12–14), other
    /// - `ru`: isto, ali umesto other daje many
    /// - `en`, `de`, `it`: one samo za 1
    /// - `fr`, `hi`: one za 0 i 1
    /// - `zh-Hans` (i svaki nepoznat jezik bez pravila): other
    static func category(languageCode: String, n: Int) -> PluralCategory {
        let lang = languageCode.split(separator: "-").first.map(String.init) ?? languageCode
        let a = abs(n)
        switch lang {
        case "sr", "ru":
            let m10 = a % 10, m100 = a % 100
            if m10 == 1 && m100 != 11 { return .one }
            if (2...4).contains(m10) && !(12...14).contains(m100) { return .few }
            return lang == "ru" ? .many : .other
        case "en", "de", "it":
            return a == 1 ? .one : .other
        case "fr", "hi":
            return a <= 1 ? .one : .other
        default:
            return .other
        }
    }

    /// Ključ u katalogu za datu osnovu i kategoriju: `"%lld dana zaredom#few"`.
    static func key(_ base: String, _ category: PluralCategory) -> String {
        "\(base)#\(category.rawValue)"
    }
}

enum LocalNumber {

    /// Lokal za BROJEVE. Srpski ide na latinicu (isti razlog kao datum na Androidu,
    /// `localeForDateFormatting`) — cifre su iste, ali je ovako sigurno.
    static func locale(for languageCode: String) -> Locale {
        languageCode == "sr" ? Locale(identifier: "sr-Latn") : Locale(identifier: languageCode)
    }

    /// Decimalni broj u lokalnom formatu: „−2,3" na srpskom, „-2.3" na engleskom.
    /// `signed` dodaje „+" ispred pozitivnih (ocena pozicije).
    static func decimal(_ value: Double, fractionDigits: Int = 1,
                        signed: Bool = false, languageCode: String) -> String {
        let f = NumberFormatter()
        f.locale = locale(for: languageCode)
        f.numberStyle = .decimal
        f.minimumFractionDigits = fractionDigits
        f.maximumFractionDigits = fractionDigits
        if signed { f.positivePrefix = f.plusSign }
        return f.string(from: NSNumber(value: value)) ?? String(value)
    }

    /// Procenat iz vrednosti 0…100 („41,9 %" na srpskom, „41.9%" na engleskom).
    static func percent(_ value0to100: Double, fractionDigits: Int = 1, languageCode: String) -> String {
        let f = NumberFormatter()
        f.locale = locale(for: languageCode)
        f.numberStyle = .percent
        f.minimumFractionDigits = fractionDigits
        f.maximumFractionDigits = fractionDigits
        return f.string(from: NSNumber(value: value0to100 / 100)) ?? "\(value0to100)%"
    }
}

// MARK: - Procena pozicije (dizajnerski pregled, spec § 5)

/// Procena u kartici igrača: „0,0" / „+1,2" / „M1" / „−M2". Znak nosi stranu
/// (+ beli, − crni). Ispod 0,05 piona je „0,0" (bez znaka). Mat nosi tipografski
/// minus U+2212 za crnog. Android: `EvaluationLabel` u `logic/LocalFormat.kt`.
struct EvaluationLabel: Equatable, Sendable {
    let text: String
    let isMate: Bool

    static func make(score: Double, mateIn: Int?, languageCode: String) -> EvaluationLabel {
        if let mate = mateIn {
            return EvaluationLabel(text: (mate < 0 ? "\u{2212}" : "") + "M\(abs(mate))", isMate: true)
        }
        // Zaokruživanje na desetinku „od nule" (isto na Androidu) PRE formatiranja:
        // `NumberFormatter` zaokružuje na parno, pa bi 0,05 dalo „+0,0".
        let tenths = (abs(score) * 10 + 0.5).rounded(.down) / 10
        if tenths == 0 {
            return EvaluationLabel(text: LocalNumber.decimal(0, languageCode: languageCode), isMate: false)
        }
        return EvaluationLabel(text: LocalNumber.decimal(score < 0 ? -tenths : tenths, signed: true,
                                                         languageCode: languageCode),
                               isMate: false)
    }
}

extension EvaluationLabel {
    /// Gubitak prelomnog poteza u pionima za početnika (§ 6): „−2,3" umesto „(−233)".
    /// Uvek tipografski minus U+2212 i lokalni decimalni zarez/tačka. Android:
    /// `EvaluationLabel.loss` u `logic/LocalFormat.kt`.
    static func loss(cpLoss: Int, languageCode: String) -> String {
        let pawns = (Double(abs(cpLoss)) / 10).rounded(.toNearestOrAwayFromZero) / 10
        return "\u{2212}" + LocalNumber.decimal(pawns, languageCode: languageCode)
    }
}

// MARK: - Naslov zadatka

/// Tema koja ide u naslov zadatka: prvo mat u N poteza, pa prva poznata po redu iz
/// zadatka. `nil` → ekran piše „Pronađi najbolji potez".
func puzzleTitleTheme(themes: [String], known: Set<String>) -> String? {
    for moves in 1...5 {
        let mate = "mateIn\(moves)"
        if known.contains(mate), themes.contains(mate) { return mate }
    }
    return themes.first { known.contains($0) }
}

/// Posle rešenog: „Sledeći dan" postoji samo na dnevnom zadatku iz prošlosti. U vežbanju
/// bi korisnika tiho izbacio u tuđi datum.
func showsNextDayButton(isDaily: Bool, canGoNext: Bool) -> Bool {
    isDaily && canGoNext
}

// MARK: - Koordinate table

enum CoordinateCorner: Equatable {
    case topLeading, bottomTrailing
}

/// Ugao polja u koji ide slovo linije odnosno broj reda. Okrenuta tabla se rotira cela
/// za 180°, pa ugao mora da bude suprotan da bi na ekranu ostao isti.
func coordinateCorner(isFileLetter: Bool, isFlipped: Bool) -> CoordinateCorner {
    isFileLetter != isFlipped ? .bottomTrailing : .topLeading
}

// MARK: - Zapis poteza po jeziku

/// Partija se u aplikaciji ČUVA sa srpskim slovima (K D T L S), zbog partija sačuvanih
/// starijim verzijama. Na ekran izlazi kroz `localized`, a u PGN kroz `english`.
/// Android: `MoveNotation` u `logic/LocalFormat.kt`, ista tabela.
enum MoveNotation {
    /// Slova za kralja, damu, topa, lovca i skakača. Kineski i hindi koriste
    /// međunarodna (engleska) slova, kao u njihovim lekcijama.
    static func letters(languageCode: String) -> [Character: String] {
        let set: [String]
        switch languageCode.split(separator: "-").first.map(String.init) ?? languageCode {
        case "sr", "de": set = ["K", "D", "T", "L", "S"]
        case "fr": set = ["R", "D", "T", "F", "C"]
        case "it": set = ["R", "D", "T", "A", "C"]
        case "ru": set = ["Кр", "Ф", "Л", "С", "К"]
        default: set = ["K", "Q", "R", "B", "N"]
        }
        return Dictionary(uniqueKeysWithValues: zip("KDTLS", set))
    }

    /// Velika slova iz `KDTLS` u zapisu su uvek figura (kolone su mala slova, rokada je `O`).
    static func localized(_ stored: String, languageCode: String) -> String {
        let map = letters(languageCode: languageCode)
        return stored.map { map[$0] ?? String($0) }.joined()
    }

    /// PGN je međunarodni format: slova su uvek engleska, bez obzira na jezik aplikacije.
    static func english(_ stored: String) -> String { localized(stored, languageCode: "en") }
}
