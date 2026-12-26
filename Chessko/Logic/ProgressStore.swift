import Foundation
import Observation

// MARK: - Stanje koraka

enum StepState: String, Codable, Equatable {
    case locked, available, completed
}

/// Stanje figure jednog poglavlja u sceni Puta.
enum FigureState: Equatable {
    case earned, current, locked
}

// MARK: - Cista logika Puta
//
// Sve sto se moze pogresiti oko otkljucavanja, dnevnog cilja i streak-a stoji
// OVDE, kao ciste funkcije bez fajlova i bez sata. Dan ulazi kao string
// ("yyyy-MM-dd") da test ne zavisi od vremenske zone ni od trenutka pokretanja.

enum PathProgress {

    /// Korak je dostupan ako je PRVI nezavrsen u redosledu; svi posle su
    /// zakljucani. Prazan skup zavrsenih znaci da je dostupan samo prvi.
    static func stepStates(stepIds: [String], completed: Set<String>) -> [String: StepState] {
        var result: [String: StepState] = [:]
        var foundAvailable = false
        for id in stepIds {
            if completed.contains(id) {
                result[id] = .completed
            } else if !foundAvailable {
                result[id] = .available
                foundAvailable = true
            } else {
                result[id] = .locked
            }
        }
        return result
    }

    /// Stanje figure po poglavlju: zavrseno = `earned`, prvo nezavrseno = `current`,
    /// ostala `locked`. Poglavlje bez koraka ne moze da se osvoji ni da bude trenutno.
    /// Kraci `chapterDone` znaci nula uradjenih koraka za ostatak.
    static func figures(chapterDone: [Int], chapterTotal: [Int]) -> [FigureState] {
        var foundCurrent = false
        return chapterTotal.enumerated().map { index, total in
            let done = index < chapterDone.count ? chapterDone[index] : 0
            guard total > 0 else { return .locked }
            if done >= total { return .earned }
            if foundCurrent { return .locked }
            foundCurrent = true
            return .current
        }
    }

    /// Figura poglavlja, vezana za `id`, ne za redosled: novo ili preimenovano
    /// poglavlje nema figuru (`nil`) i u sceni se izostavlja, umesto da dobije tudju.
    static func figure(forChapter id: String) -> PieceType? {
        switch id {
        case "basics":     return .pawn
        case "notation":   return .knight
        case "opening":    return .bishop
        case "tactics":    return .rook
        case "middlegame": return .queen
        case "endgame":    return .king
        case "mates":      return .pawn   // drugi deo: crne figure (`Chapter.part`)
        case "defenders":  return .knight
        case "king-attack":return .bishop
        case "pawn-endings":return .queen
        case "rook-endings":return .rook
        case "plan-defense":return .king
        default:           return nil
        }
    }

    /// Dnevni cilj: jedan zavrsen korak Puta ILI tri resena zadatka.
    static let stepGoal = 1
    static let puzzleGoal = 3

    static func goalMet(steps: Int, puzzles: Int) -> Bool {
        steps >= stepGoal || puzzles >= puzzleGoal
    }

    /// Sta kartica dnevnog cilja prikazuje (spec § 8: „Danas: 1 / 1 korak" sa
    /// trakom). Cilj ima DVA puta, a traka moze da prati samo jedan: koraci su
    /// podrazumevani (to je ekran Puta), a zadaci se prikazuju samo kad danas
    /// jos nema zavrsenog koraka a ima resenog zadatka — inace bi korisnik sa
    /// tri resena zadatka gledao „0 / 1 korak" pored „Cilj ispunjen".
    /// Invarijanta (test): `done >= goal` tacno kad je `goalMet`.
    struct DailyGoal: Equatable {
        let countsPuzzles: Bool
        let done: Int
        let goal: Int
        var fraction: Double { goal == 0 ? 0 : Double(done) / Double(goal) }
    }

    static func dailyGoal(steps: Int, puzzles: Int) -> DailyGoal {
        if steps == 0 && puzzles > 0 {
            return DailyGoal(countsPuzzles: true, done: min(puzzles, puzzleGoal), goal: puzzleGoal)
        }
        return DailyGoal(countsPuzzles: false, done: min(max(steps, 0), stepGoal), goal: stepGoal)
    }

    /// Dani zaredom sa ispunjenim ciljem, zakljucno sa danas.
    ///
    /// Ako cilj DANAS jos nije ispunjen, brojanje krece od juce — dan jos
    /// traje, pa niz ne sme da se prekine. Prekida ga tek propusten dan.
    static func currentStreak(goalDays: Set<String>, today: String,
                              calendar: Calendar = .current) -> Int {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        fmt.timeZone = calendar.timeZone
        fmt.locale = Locale(identifier: "en_US_POSIX")
        guard var day = fmt.date(from: today) else { return 0 }

        if !goalDays.contains(today) {
            guard let yesterday = calendar.date(byAdding: .day, value: -1, to: day) else { return 0 }
            day = yesterday
        }

        var count = 0
        while goalDays.contains(fmt.string(from: day)) {
            count += 1
            guard let previous = calendar.date(byAdding: .day, value: -1, to: day) else { break }
            day = previous
        }
        return count
    }
}

// MARK: - Snimak napretka na disku

struct ProgressSnapshot: Codable, Equatable {
    var version: Int = 1

    // Put
    var completedSteps: Set<String> = []
    var stepCompletionDates: [String: String] = [:]   // stepId -> "yyyy-MM-dd"

    // Dnevni cilj i streak
    var stepsCompletedByDay: [String: Int] = [:]
    var puzzlesSolvedByDay: [String: Int] = [:]

    // Preneto iz `UserDefaults` pri prvom pokretanju
    var gamesPlayed = 0, gamesWon = 0, gamesLost = 0, gamesDrawn = 0
    var currentWinStreak = 0, bestWinStreak = 0
    var puzzlesSolved = 0, currentPuzzleStreak = 0, bestPuzzleStreak = 0
    var puzzleRating = 800

    init() {}

    /// RUCNO napisan dekoder, i to je vazno.
    ///
    /// Sintetisani `Decodable` IGNORISE podrazumevane vrednosti i baca
    /// `keyNotFound` za svaki kljuc kog nema u fajlu (provereno, ne
    /// pretpostavljeno). Da je ostao sintetisani, prvo sledece polje dodato u
    /// ovu strukturu razbilo bi `progress.json` svakog postojeceg korisnika:
    /// dekodiranje pukne → `init` padne na migraciju iz `UserDefaults`-a →
    /// odmah upise preko fajla. Ceo napredak na Putu, cela istorija streak-a i
    /// sva statistika stecena posle Faze 4a nestali bi bez ijedne poruke, a
    /// vratile bi se samo zamrznute `stats_*` vrednosti od pre 4a.
    ///
    /// Sa `decodeIfPresent` stariji fajl se cita, nova polja dobiju
    /// podrazumevanu vrednost, i shema sme da raste.
    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        version               = try c.decodeIfPresent(Int.self, forKey: .version) ?? 1
        completedSteps        = try c.decodeIfPresent(Set<String>.self, forKey: .completedSteps) ?? []
        stepCompletionDates   = try c.decodeIfPresent([String: String].self, forKey: .stepCompletionDates) ?? [:]
        stepsCompletedByDay   = try c.decodeIfPresent([String: Int].self, forKey: .stepsCompletedByDay) ?? [:]
        puzzlesSolvedByDay    = try c.decodeIfPresent([String: Int].self, forKey: .puzzlesSolvedByDay) ?? [:]
        gamesPlayed           = try c.decodeIfPresent(Int.self, forKey: .gamesPlayed) ?? 0
        gamesWon              = try c.decodeIfPresent(Int.self, forKey: .gamesWon) ?? 0
        gamesLost             = try c.decodeIfPresent(Int.self, forKey: .gamesLost) ?? 0
        gamesDrawn            = try c.decodeIfPresent(Int.self, forKey: .gamesDrawn) ?? 0
        currentWinStreak      = try c.decodeIfPresent(Int.self, forKey: .currentWinStreak) ?? 0
        bestWinStreak         = try c.decodeIfPresent(Int.self, forKey: .bestWinStreak) ?? 0
        puzzlesSolved         = try c.decodeIfPresent(Int.self, forKey: .puzzlesSolved) ?? 0
        currentPuzzleStreak   = try c.decodeIfPresent(Int.self, forKey: .currentPuzzleStreak) ?? 0
        bestPuzzleStreak      = try c.decodeIfPresent(Int.self, forKey: .bestPuzzleStreak) ?? 0
        puzzleRating          = try c.decodeIfPresent(Int.self, forKey: .puzzleRating) ?? 800
    }
}

// MARK: - Skladiste
//
// JSON u Application Support, ne `UserDefaults`: napredak je struktura, ne
// sacica skalara. `UserDefaults` kljucevi se NAMERNO ne brisu posle migracije —
// tako povratak na stariju verziju aplikacije i dalje radi (spec 5.4).

/// `@Observable` jer je napredak stanje koje EKRAN Puta crta: kad se korak
/// zavrsi u lekciji (drugi ekran, na navigacionom steku), lista koraka mora sama
/// da se prekrsti. Bez toga bi svaki potrosac morao da nosi sopstveni okidac za
/// osvezavanje — a Faze 4b i 5 dodaju jos dva takva potrosaca.
@Observable
@MainActor
final class ProgressStore {
    static let shared = ProgressStore()

    private(set) var snapshot: ProgressSnapshot

    private let fileURL: URL
    private let defaults: UserDefaults

    static var defaultFileURL: URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory,
                                           in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("progress.json")
    }

    /// Putanja i `UserDefaults` se UBRIZGAVAJU, ne uzimaju iz okruzenja.
    /// Pod `swift test` se `.applicationSupportDirectory` razresava u STVARNI
    /// `~/Library/Application Support` korisnika — test koji dodirne skladiste
    /// bez ovoga upisao bi pravi fajl u home, migrirao iz `UserDefaults`-a test
    /// procesa, i davao rezultat zavisan od prethodnih pokretanja. Ovako
    /// migracija i perzistencija postaju testabilne u privremenom direktorijumu.
    init(fileURL: URL = ProgressStore.defaultFileURL,
         defaults: UserDefaults = .standard) {
        self.fileURL = fileURL
        self.defaults = defaults
        let existing = try? Data(contentsOf: fileURL)
        if let existing {
            do {
                snapshot = try JSONDecoder().decode(ProgressSnapshot.self, from: existing)
                return
            } catch {
                // Fajl POSTOJI ali se ne cita. Migracija bi ga u sledecem redu
                // pregazila i time trajno unistila napredak koji je mozda samo
                // delimicno ostecen. Zato se odlaze u stranu, pa postoji sansa
                // da se spasi rucno.
                let backup = fileURL.appendingPathExtension("corrupt")
                try? FileManager.default.removeItem(at: backup)
                try? FileManager.default.moveItem(at: fileURL, to: backup)
                // NAMERNO bez `assertionFailure`, za razliku od lekcija: lekcije
                // se isporucuju u bundle-u pa je njihov pokvaren JSON greska u
                // kodu, a `progress.json` je KORISNIKOV fajl na uredjaju i sme
                // da se osteti prekinutim upisom ili kvarom diska. To je stanje
                // okruzenja, i aplikacija iz njega mora da se oporavi, ne da
                // padne.
                print("[Chessko] GRESKA: progress.json se ne dekodira (\(error)); odlozen u \(backup.lastPathComponent)")
            }
        }
        snapshot = Self.migrated(from: defaults)
        save()
    }

    /// Prvo pokretanje posle nadogradnje: statistika se preuzima iz
    /// `UserDefaults`-a i ostavlja tamo netaknuta.
    private static func migrated(from d: UserDefaults) -> ProgressSnapshot {
        var s = ProgressSnapshot()
        s.gamesPlayed = d.integer(forKey: "stats_gamesPlayed")
        s.gamesWon = d.integer(forKey: "stats_gamesWon")
        s.gamesLost = d.integer(forKey: "stats_gamesLost")
        s.gamesDrawn = d.integer(forKey: "stats_gamesDrawn")
        s.currentWinStreak = d.integer(forKey: "stats_currentWinStreak")
        s.bestWinStreak = d.integer(forKey: "stats_bestWinStreak")
        s.puzzlesSolved = d.integer(forKey: "stats_puzzlesSolved")
        s.currentPuzzleStreak = d.integer(forKey: "stats_currentPuzzleStreak")
        s.bestPuzzleStreak = d.integer(forKey: "stats_bestPuzzleStreak")
        s.puzzleRating = d.object(forKey: "stats_puzzleRating") == nil
            ? 800 : d.integer(forKey: "stats_puzzleRating")
        return s
    }

    /// Upis nikad ne baca dalje — napredak ne sme da obori aplikaciju. Ali NE
    /// sme ni da cuti:
    ///
    /// - Neuspelo kodiranje je greska u kodu (ceo snimak su Codable primitivi),
    ///   pa puca u debug build-u umesto da se tiho preskoci.
    /// - Neuspeo upis je stanje okruzenja (pun disk, zakljucan uredjaj pa
    ///   zasticeni podaci nisu dostupni), pa se samo prijavljuje.
    ///
    /// Gubitak je uzak jer je snimak u memoriji CEO: sledeca uspesna izmena
    /// upisuje i ono sto je ranije palo. Zato `mutate` upisuje po svakoj izmeni
    /// i ne sme da se "optimizuje" u grupno snimanje — time bi se ovaj oporavak
    /// izgubio.
    func save() {
        let data: Data
        do {
            data = try JSONEncoder().encode(snapshot)
        } catch {
            print("[Chessko] GRESKA: napredak se ne moze kodirati: \(error)")
            assertionFailure("ProgressSnapshot se ne kodira: \(error)")
            return
        }
        do {
            try data.write(to: fileURL, options: .atomic)
        } catch {
            print("[Chessko] GRESKA: napredak nije sacuvan: \(error)")
        }
    }

    /// Mutira snimak pa odmah upisuje. Napredak se menja retko (jednom po
    /// koraku ili zadatku), pa upis po izmeni ne kosta nista, a gasenje
    /// aplikacije u bilo kom trenutku ne gubi vise od poslednje akcije.
    private func mutate(_ change: (inout ProgressSnapshot) -> Void) {
        change(&snapshot)
        save()
    }

    static func dayKey(_ date: Date = Date(), calendar: Calendar = .current) -> String {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        fmt.timeZone = calendar.timeZone
        fmt.locale = Locale(identifier: "en_US_POSIX")
        return fmt.string(from: date)
    }

    // MARK: Put

    func stepStates(for curriculum: Curriculum) -> [String: StepState] {
        PathProgress.stepStates(stepIds: curriculum.allStepIds,
                                completed: snapshot.completedSteps)
    }

    func completeStep(_ id: String) {
        guard !snapshot.completedSteps.contains(id) else { return }
        let day = Self.dayKey()
        mutate {
            $0.completedSteps.insert(id)
            $0.stepCompletionDates[id] = day
            $0.stepsCompletedByDay[day, default: 0] += 1
        }
    }

    func recordPuzzleSolvedToday() {
        let day = Self.dayKey()
        mutate { $0.puzzlesSolvedByDay[day, default: 0] += 1 }
    }

    // MARK: Cilj i streak

    var goalMetToday: Bool {
        let day = Self.dayKey()
        return PathProgress.goalMet(steps: snapshot.stepsCompletedByDay[day] ?? 0,
                                    puzzles: snapshot.puzzlesSolvedByDay[day] ?? 0)
    }

    var dailyGoal: PathProgress.DailyGoal {
        let day = Self.dayKey()
        return PathProgress.dailyGoal(steps: snapshot.stepsCompletedByDay[day] ?? 0,
                                      puzzles: snapshot.puzzlesSolvedByDay[day] ?? 0)
    }

    var currentStreak: Int {
        let days = Set(Set(snapshot.stepsCompletedByDay.keys)
            .union(snapshot.puzzlesSolvedByDay.keys)
            .filter { PathProgress.goalMet(steps: snapshot.stepsCompletedByDay[$0] ?? 0,
                                           puzzles: snapshot.puzzlesSolvedByDay[$0] ?? 0) })
        return PathProgress.currentStreak(goalDays: days, today: Self.dayKey())
    }

    // MARK: Pristup statistici (koristi fasada `StatsManager`)

    func updateStats(_ change: (inout ProgressSnapshot) -> Void) { mutate(change) }
}
