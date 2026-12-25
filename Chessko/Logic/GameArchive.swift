import Foundation
import Observation

// MARK: - Arhiva partija i „Moje greške"
//
// Sve je na uređaju: završene partije i greške iz njih, sa rasporedom ponavljanja.
// Foundation-only, pod `swift test`. Android: `logic/GameArchive.kt`, isti oblik fajla.

/// Partija kao početna pozicija i potezi; sve ostalo (pozicije, zapis) se izvodi.
struct GameReplay: Sendable {
    let states: [GameState]
    let moves: [ChessMove]
    var notations: [String] { states.last?.moveNotations ?? [] }

    init(start: GameState = .initial(), moves: [ChessMove]) {
        // Partija nastavljena posle otvaranja aplikacije ume da ima zapis samo za deo
        // poteza; ponovno odigravanje ga pravi celog.
        var state = start
        state.moveNotations = []
        var all = [state]
        for move in moves {
            state = state.applying(move)
            all.append(state)
        }
        states = all
        self.moves = moves
    }

    /// Staje na prvom potezu koji se ne razrešava.
    init(uci: [String]) {
        var state = GameState.initial()
        var parsed: [ChessMove] = []
        for text in uci {
            guard let move = ChessMove.fromUCI(text, in: state) else { break }
            parsed.append(move)
            state = state.applyingForSearch(move)
        }
        self.init(moves: parsed)
    }
}

/// Ulaz ekrana analize, isti za partiju sa table i partiju iz arhive.
struct AnalysisInput: Sendable, Identifiable {
    let replay: GameReplay
    /// Čije greške ekran lista; `nil` u igri u dvoje (obe strane).
    let mine: PieceColor?
    /// Partija u arhivi, ako je tamo.
    let archiveId: String?
    var id: String { archiveId ?? "live" }
}

enum ArchivedOpponent: String, Codable, Sendable { case computer, friend, online }
enum ArchivedResult: String, Codable, Sendable { case win, loss, draw, whiteWon, blackWon }

struct ArchivedGame: Codable, Equatable, Identifiable, Sendable {
    let id: String
    /// „yyyy-MM-dd".
    let day: String
    let opponent: ArchivedOpponent
    /// Lik protiv kog je igrano; nema ga u partijama sa računarom i prijateljem.
    var person: HumanOpponent?
    /// `nil` u igri u dvoje.
    let playerIsWhite: Bool?
    let result: ArchivedResult
    let moves: [String]
    /// Tačnost igrača posle analize; `nil` dok nije analizirana ili je prekratka.
    var accuracy: Double?
    var analyzed: Bool

    var mine: PieceColor? { playerIsWhite.map { $0 ? .white : .black } }
}

struct SavedMistake: Codable, Equatable, Identifiable, Sendable {
    let id: String
    let fen: String
    let played: String
    let better: String
    let theme: MistakeTheme
    /// Ocena pozicije iz ugla igrača (cp), da vežba prizna i drugi dobar potez.
    let scoreBefore: Int
    /// Koliko je puta zaredom pogođena (0…5).
    var box: Int
    /// „yyyy-MM-dd".
    var due: String
    var learned: Bool
}

/// Raspored ponavljanja: posle tačnog odgovora 1, 3, 7, 14, 30 dana, pa naučeno.
enum MistakeSchedule {
    static let intervals = [1, 3, 7, 14, 30]

    static func answered(_ mistake: SavedMistake, correct: Bool, today: String) -> SavedMistake {
        var next = mistake
        if !correct {
            next.box = 1
            next.due = day(today, plus: intervals[0])
        } else if mistake.box >= intervals.count {
            next.learned = true
        } else {
            next.due = day(today, plus: intervals[max(0, mistake.box)])
            next.box = mistake.box + 1
        }
        return next
    }

    /// Računa se u UTC, pa letnje i zimsko vreme ne pomera dan.
    static func day(_ key: String, plus days: Int) -> String {
        let parts = key.split(separator: "-").compactMap { Int($0) }
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        guard parts.count == 3,
              let date = calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2])),
              let moved = calendar.date(byAdding: .day, value: days, to: date) else { return key }
        let c = calendar.dateComponents([.year, .month, .day], from: moved)
        return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
    }
}

struct ArchiveSnapshot: Codable, Equatable, Sendable {
    /// Najnovija partija je prva.
    var games: [ArchivedGame] = []
    var mistakes: [SavedMistake] = []
}

@Observable
@MainActor
final class GameArchive {
    static let shared = GameArchive()

    static let maxGames = 200
    /// Kraća partija nema šta da nauči.
    static let minOwnMoves = 5
    static let maxMistakesPerGame = 5

    private(set) var snapshot: ArchiveSnapshot
    @ObservationIgnored private let fileURL: URL

    static var defaultFileURL: URL {
        ProgressStore.defaultFileURL.deletingLastPathComponent().appendingPathComponent("archive.json")
    }

    init(fileURL: URL = GameArchive.defaultFileURL) {
        self.fileURL = fileURL
        snapshot = ArchiveSnapshot()
        guard let data = try? Data(contentsOf: fileURL) else { return }
        do {
            snapshot = try JSONDecoder().decode(ArchiveSnapshot.self, from: data)
        } catch {
            // Oštećen fajl se sklanja, ne briše; aplikacija kreće sa praznom arhivom.
            let backup = fileURL.appendingPathExtension("corrupt")
            try? FileManager.default.removeItem(at: backup)
            try? FileManager.default.moveItem(at: fileURL, to: backup)
            print("[Chessko] GRESKA: archive.json se ne dekodira (\(error))")
        }
    }

    private func mutate(_ change: (inout ArchiveSnapshot) -> Void) {
        change(&snapshot)
        do {
            try JSONEncoder().encode(snapshot).write(to: fileURL, options: .atomic)
        } catch {
            print("[Chessko] GRESKA: arhiva nije sacuvana: \(error)")
        }
    }

    // MARK: Partije

    /// Ista partija (isti potezi, ista strana) ima isti `id`, pa ponovno otvaranje
    /// završene partije ne pravi duplikat.
    static func gameId(opponent: ArchivedOpponent, playerIsWhite: Bool?, moves: [String]) -> String {
        let side = playerIsWhite.map { $0 ? "w" : "b" } ?? "-"
        var hash: UInt64 = 0xcbf2_9ce4_8422_2325
        for byte in "\(opponent.rawValue) \(side) \(moves.joined(separator: " "))".utf8 {
            hash = (hash ^ UInt64(byte)) &* 0x100_0000_01b3
        }
        return String(hash, radix: 16)
    }

    func add(opponent: ArchivedOpponent, person: HumanOpponent? = nil, playerIsWhite: Bool?, result: ArchivedResult,
             moves: [String], day: String = ProgressStore.dayKey()) {
        let own = playerIsWhite == false ? moves.count / 2 : (moves.count + 1) / 2
        guard own >= Self.minOwnMoves else { return }
        let id = Self.gameId(opponent: opponent, playerIsWhite: playerIsWhite, moves: moves)
        guard game(id) == nil else { return }
        mutate {
            $0.games.insert(ArchivedGame(id: id, day: day, opponent: opponent, person: person, playerIsWhite: playerIsWhite,
                                         result: result, moves: moves, accuracy: nil, analyzed: false), at: 0)
            $0.games = Array($0.games.prefix(Self.maxGames))
        }
    }

    func game(_ id: String) -> ArchivedGame? { snapshot.games.first { $0.id == id } }

    func delete(gameId: String) {
        mutate {
            $0.games.removeAll { $0.id == gameId }
            $0.mistakes.removeAll { $0.id.hasPrefix("\(gameId):") }
        }
    }

    // MARK: Greške

    /// Upisuje rezultat analize: tačnost i najviše pet najgorih grešaka igrača.
    /// Pozicija koja je već na spisku se ne duplira; ponovljena greška kreće ispočetka.
    func record(_ analysis: GameAnalysis, details: [MistakeDetail], replay: GameReplay,
                gameId: String, today: String = ProgressStore.dayKey()) {
        guard let game = game(gameId), let mine = game.mine else {
            mutate { s in
                if let i = s.games.firstIndex(where: { $0.id == gameId }) { s.games[i].analyzed = true }
            }
            return
        }
        let white = mine == .white
        let worst = analysis.moves
            .filter { $0.byWhite == white && ($0.moveClass == .mistake || $0.moveClass == .blunder) }
            .sorted { ($0.cpLoss, $1.ply) > ($1.cpLoss, $0.ply) }
            .prefix(Self.maxMistakesPerGame)
        let isNew = !game.analyzed
        mutate { s in
            for move in worst {
                guard let detail = details.first(where: { $0.ply == move.ply }) else { continue }
                let fen = replay.states[move.ply].fen
                if let i = s.mistakes.firstIndex(where: { Self.samePosition($0.fen, fen) }) {
                    if isNew && !s.mistakes[i].id.hasPrefix("\(gameId):") {
                        s.mistakes[i].box = 0
                        s.mistakes[i].due = today
                        s.mistakes[i].learned = false
                    }
                    continue
                }
                s.mistakes.append(SavedMistake(
                    id: "\(gameId):\(move.ply)", fen: fen, played: detail.played.uci, better: detail.better.uci,
                    theme: detail.theme, scoreBefore: move.scoreBefore.centipawns, box: 0, due: today, learned: false))
            }
            if let i = s.games.firstIndex(where: { $0.id == gameId }) {
                s.games[i].analyzed = true
                s.games[i].accuracy = analysis.reliableAccuracy(white: white)
            }
        }
    }

    /// Raspored, strana na potezu, rokade i en passant; brojači poteza ne menjaju poziciju.
    private static func samePosition(_ a: String, _ b: String) -> Bool {
        a.split(separator: " ").prefix(4) == b.split(separator: " ").prefix(4)
    }

    func due(today: String = ProgressStore.dayKey()) -> [SavedMistake] {
        snapshot.mistakes.filter { !$0.learned && $0.due <= today }.sorted { ($0.due, $0.id) < ($1.due, $1.id) }
    }

    var learnedCount: Int { snapshot.mistakes.filter(\.learned).count }

    func answer(_ id: String, correct: Bool, today: String = ProgressStore.dayKey()) {
        mutate { s in
            guard let i = s.mistakes.firstIndex(where: { $0.id == id }) else { return }
            s.mistakes[i] = MistakeSchedule.answered(s.mistakes[i], correct: correct, today: today)
        }
    }

    /// Najčešći razlog, tek od tri ista; „ostalo" se ne prikazuje jer ništa ne govori.
    var topTheme: (theme: MistakeTheme, count: Int)? {
        let counts = Dictionary(grouping: snapshot.mistakes, by: \.theme).mapValues(\.count)
        let best = MistakeTheme.allCases.filter { $0 != .other }
            .map { (theme: $0, count: counts[$0] ?? 0) }
            .max { $0.count < $1.count }
        guard let best, best.count >= 3 else { return nil }
        return best
    }
}
