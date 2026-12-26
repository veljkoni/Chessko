import Foundation

// MARK: - Kurikulum (Put)
//
// Okosnica v2: niz koraka koje igrac prolazi redom. Zivi u
// `Chessko/Content/curriculum.json`, van koda, kao i lekcije.
//
// Kao i kod `LessonBlock`-a, nepoznat `type` koraka BACA gresku umesto da se
// tiho preskoci — preskocen korak bi napravio rupu u putu koju niko ne vidi.

struct Curriculum: Codable, Hashable {
    let version: Int
    let chapters: [Chapter]

    /// Redosled svih koraka kroz sva poglavlja. `ProgressStore` ga koristi za
    /// otkljucavanje, a ekran Puta za redni broj koraka.
    var allStepIds: [String] { chapters.flatMap { $0.steps.map(\.id) } }

    func step(id: String) -> CurriculumStep? {
        chapters.lazy.flatMap(\.steps).first { $0.id == id }
    }
}

struct Chapter: Codable, Hashable {
    let id: String
    /// Naslov po jeziku. Kurikulum je mali, pa naslovi stoje ovde umesto u
    /// odvojenim fajlovima po jeziku kao kod lekcija.
    let title: [String: String]
    /// Deo Puta: prvi ima bele figure na polici, drugi crne.
    let part: Int
    let steps: [CurriculumStep]

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        title = try c.decode([String: String].self, forKey: .title)
        part = try c.decodeIfPresent(Int.self, forKey: .part) ?? 1
        steps = try c.decode([CurriculumStep].self, forKey: .steps)
    }
}

enum StepKind: Hashable {
    /// Teorija; zavrsava se kad korisnik dodje do kraja i potvrdi.
    case lesson(lessonId: String)
    /// N zadataka filtriranih po temi; zavrsava se kad su svi reseni.
    case practice(themes: [String], count: Int, ratingRange: ClosedRange<Int>)
    /// Partija protiv racunara; zavrsava se kad partija dodje do kraja.
    /// `opponent` je jedan od likova; bez njega igra Chessko na zadatoj tezini.
    /// Sa `startFEN` (zavrsnica) partija mora da se DOBIJE.
    case game(difficulty: String, startFEN: String?, opponent: HumanOpponent?)
    /// Poznata partija (`Content/games`); zavrsava se kad je odigrana do kraja.
    case greatGame(gameId: String)
    /// Kao `practice`, ali se zavrsava SAMO bez ijedne greske — zakljucava poglavlje.
    case test(themes: [String], count: Int, ratingRange: ClosedRange<Int>)
}

/// `Hashable` (ne samo `Equatable`) jer `PathView` gura korak kao VREDNOST kroz
/// `navigationDestination(for:)` — tako gurnuti ekran ostaje isti i kad se
/// lista ispod osvezi.
struct CurriculumStep: Codable, Hashable {
    let id: String
    let kind: StepKind

    /// Vežba na temu grešaka („Moje greške") koristi ekran koraka, ali nije deo Puta.
    static let themePrefix = "theme-"
    var isThemePractice: Bool { id.hasPrefix(Self.themePrefix) }

    /// Sirove vrednosti `GameDifficulty`-ja iz aplikacije. Stoje kao literali,
    /// a ne kao referenca na sam enum, jer `GameDifficulty` zivi u app target-u
    /// (uvozi SwiftUI) a ovaj fajl mora da ostane na nivou Foundation-a zbog
    /// testnog paketa.
    ///
    /// Postoji zato sto bi tipfeler ("begginer") inace prosao SVAKI test i
    /// isplivao tek kao korak koji se ne moze odigrati — ista klasa greske
    /// protiv koje kurikulum vec stiti kod lekcija i tema.
    static let knownDifficulties: Set<String> = ["beginner", "easy", "medium", "hard", "stockfish"]

    private enum CodingKeys: String, CodingKey {
        case id, type, lessonId, themes, count, ratingRange, difficulty, startFEN, opponent, gameId
    }

    init(id: String, kind: StepKind) {
        self.id = id
        self.kind = kind
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decode(String.self, forKey: .id)
        let type = try c.decode(String.self, forKey: .type)

        /// `ClosedRange` sa donjom granicom vecom od gornje RUSI proces pri
        /// kreiranju. Zato se opseg proverava ovde, gde greska jos moze da se
        /// prijavi kao neispravan JSON.
        func range(_ raw: [Int]) throws -> ClosedRange<Int> {
            guard raw.count == 2, raw[0] <= raw[1] else {
                throw DecodingError.dataCorruptedError(
                    forKey: .ratingRange, in: c,
                    debugDescription: "ratingRange mora biti [donja, gornja] sa donja <= gornja, dobijeno \(raw)")
            }
            return raw[0]...raw[1]
        }

        switch type {
        case "lesson":
            self.kind = .lesson(lessonId: try c.decode(String.self, forKey: .lessonId))
        case "practice":
            self.kind = .practice(themes: try c.decode([String].self, forKey: .themes),
                                  count: try c.decode(Int.self, forKey: .count),
                                  ratingRange: try range(c.decode([Int].self, forKey: .ratingRange)))
        case "test":
            self.kind = .test(themes: try c.decode([String].self, forKey: .themes),
                              count: try c.decode(Int.self, forKey: .count),
                              ratingRange: try range(c.decode([Int].self, forKey: .ratingRange)))
        case "game":
            // Nepoznato ime lika baca gresku (enum), isto kao nepoznata tezina.
            let opponent = try c.decodeIfPresent(HumanOpponent.self, forKey: .opponent)
            let difficulty = opponent == nil ? try c.decode(String.self, forKey: .difficulty) : "medium"
            guard CurriculumStep.knownDifficulties.contains(difficulty) else {
                throw DecodingError.dataCorruptedError(
                    forKey: .difficulty, in: c,
                    debugDescription: "Nepoznata tezina '\(difficulty)'. Dozvoljeno: \(CurriculumStep.knownDifficulties.sorted().joined(separator: ", ")).")
            }
            self.kind = .game(difficulty: difficulty,
                              startFEN: try c.decodeIfPresent(String.self, forKey: .startFEN),
                              opponent: opponent)
        case "greatGame":
            self.kind = .greatGame(gameId: try c.decode(String.self, forKey: .gameId))
        default:
            throw DecodingError.dataCorruptedError(
                forKey: .type, in: c,
                debugDescription: "Nepoznat tip koraka '\(type)'. Dodaj ga u StepKind ili ispravi JSON.")
        }
    }

    func encode(to encoder: any Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(id, forKey: .id)
        switch kind {
        case .lesson(let lessonId):
            try c.encode("lesson", forKey: .type)
            try c.encode(lessonId, forKey: .lessonId)
        case .practice(let themes, let count, let r):
            try c.encode("practice", forKey: .type)
            try c.encode(themes, forKey: .themes); try c.encode(count, forKey: .count)
            try c.encode([r.lowerBound, r.upperBound], forKey: .ratingRange)
        case .test(let themes, let count, let r):
            try c.encode("test", forKey: .type)
            try c.encode(themes, forKey: .themes); try c.encode(count, forKey: .count)
            try c.encode([r.lowerBound, r.upperBound], forKey: .ratingRange)
        case .game(let difficulty, let startFEN, let opponent):
            try c.encode("game", forKey: .type)
            if let opponent { try c.encode(opponent, forKey: .opponent) } else { try c.encode(difficulty, forKey: .difficulty) }
            try c.encodeIfPresent(startFEN, forKey: .startFEN)
        case .greatGame(let gameId):
            try c.encode("greatGame", forKey: .type)
            try c.encode(gameId, forKey: .gameId)
        }
    }
}
