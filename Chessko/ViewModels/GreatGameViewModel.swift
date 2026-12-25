import Foundation
import Observation

// MARK: - Zbirka

/// Partije, tekstovi na jeziku aplikacije i najbolji rezultat po partiji.
@Observable
@MainActor
final class GreatGameLibrary {
    static let shared = GreatGameLibrary()

    let games: [GreatGame]
    /// Najviše poteza pogođenih iz prve; partija koje nema ovde još nije pređena.
    private(set) var best: [String: Int]

    @ObservationIgnored private var texts: [String: [String: GreatGameText]] = [:]
    @ObservationIgnored private var covers: [String: GameState] = [:]
    private static let key = "chessko.greatGames"

    init() {
        games = Self.load("index", as: GreatGameIndex.self)?.games ?? []
        best = UserDefaults.standard.dictionary(forKey: Self.key) as? [String: Int] ?? [:]
    }

    private static func load<T: Decodable>(_ name: String, as type: T.Type) -> T? {
        guard let url = Bundle.main.url(forResource: name, withExtension: "json", subdirectory: "Content/games") else { return nil }
        do { return try JSONDecoder().decode(type, from: Data(contentsOf: url)) } catch {
            print("[Chessko] GRESKA: games/\(name).json se ne dekodira: \(error)")
            assertionFailure("games/\(name).json se ne dekodira: \(error)")
            return nil
        }
    }

    func text(_ game: GreatGame) -> GreatGameText? {
        for code in [LocalizationManager.shared.effectiveCode, "en"] {
            if texts[code] == nil { texts[code] = Self.load(code, as: GreatGameTexts.self)?.games ?? [:] }
            if let text = texts[code]?[game.id] { return text }
        }
        return nil
    }

    func cover(_ game: GreatGame) -> GameState {
        if let state = covers[game.id] { return state }
        let state = game.replay(limit: game.cover).states.last ?? .initial()
        covers[game.id] = state
        return state
    }

    func record(_ game: GreatGame, hits: Int) {
        best[game.id] = max(hits, best[game.id] ?? 0)
        UserDefaults.standard.set(best, forKey: Self.key)
    }

    /// Prva nepređena partija posle ove, pa ispočetka; `nil` kad su sve pređene.
    func next(after game: GreatGame) -> GreatGame? {
        guard let i = games.firstIndex(where: { $0.id == game.id }) else { return nil }
        return (games[(i + 1)...] + games[..<i]).first { best[$0.id] == nil }
    }
}

// MARK: - Tok jedne partije
//
// Potezi između ključnih mesta igraju se sami; na ključnom mestu igrač traži potez majstora.
// Jednako dobar potez se prima. „Iz prve" je bez promašaja i bez pomoći.
// Android: `viewmodels/GreatGameViewModel.kt`.

@Observable
@MainActor
final class GreatGameViewModel {
    enum Phase: Equatable { case intro, playing, asking, checking, wrong, solved, shown, finished, review }
    enum Mark: Equatable { case hit, miss }

    let game: GreatGame
    let text: GreatGameText

    private(set) var phase: Phase = .intro
    /// Broj polupoteza na tabli.
    private(set) var ply: Int
    private(set) var index = 0
    private(set) var marks: [Mark] = []
    /// Igrač je našao drugi, jednako dobar potez.
    private(set) var foundAlternative = false
    private(set) var hinted = false
    private(set) var selected: Position?
    private(set) var legalMoves: [ChessMove] = []
    private(set) var animatingPiece: AnimatingPiece?
    /// Pokušaj koji se kratko vidi na tabli pre nego što se vrati.
    private var attempt: (state: GameState, move: ChessMove)?

    @ObservationIgnored private let states: [GameState]
    @ObservationIgnored private let moves: [ChessMove]
    @ObservationIgnored private let library: GreatGameLibrary
    @ObservationIgnored private var clean = true
    @ObservationIgnored private var task: Task<Void, Never>?

    init(game: GreatGame, text: GreatGameText, library: GreatGameLibrary = .shared) {
        self.game = game
        self.text = text
        self.library = library
        (states, moves) = game.replay()
        ply = game.cover
    }

    var state: GameState { attempt?.state ?? states[ply] }
    var lastMove: ChessMove? { attempt?.move ?? (ply > 0 ? moves[ply - 1] : nil) }
    var isFlipped: Bool { game.master == .black }
    var canMove: Bool { phase == .asking || phase == .wrong }
    var hits: Int { marks.filter { $0 == .hit }.count }
    var total: Int { game.moments.count }
    var length: Int { moves.count }
    var note: String { text.notes[index] }

    /// „14. Td1" / „14… De6" za polupotez na tabli.
    var moveLabel: String? {
        guard ply > 0 else { return nil }
        let n = ply - 1
        return "\(n / 2 + 1)\(n.isMultiple(of: 2) ? "." : "…") \(LocMove(notation))"
    }
    /// Zapis poslednjeg poteza partije (srpska slova; prikaz ih prevodi).
    var notation: String { ply > 0 ? states[ply].moveNotations.last ?? "" : "" }

    /// Objašnjenje uz potez koji se gleda u pregledu.
    var reviewNote: String? {
        if ply == length { return text.ending }
        return game.moments.firstIndex { $0.ply + 1 == ply }.map { text.notes[$0] }
    }

    // MARK: Tok

    func begin() {
        ply = game.start
        index = 0
        marks = []
        run()
    }

    func next() {
        index += 1
        run()
    }

    private var target: Int { index < total ? game.moments[index].ply : length }

    private func run() {
        clearSelection()
        foundAlternative = false
        hinted = false
        clean = true
        phase = .playing
        let interval = GreatGame.stepInterval(gap: target - ply)
        task?.cancel()
        task = Task {
            try? await Task.sleep(for: .seconds(0.35))
            while !Task.isCancelled, ply < target {
                step(slides: interval > 0.3)
                try? await Task.sleep(for: .seconds(interval))
            }
            if !Task.isCancelled { arrive() }
        }
    }

    func skip() {
        guard phase == .playing else { return }
        task?.cancel()
        animatingPiece = nil
        ply = target
        arrive()
    }

    private func arrive() {
        if index < total {
            phase = .asking
        } else {
            library.record(game, hits: hits)
            phase = .finished
            Haptics.notification(.success)
        }
    }

    /// Sledeći potez partije na tabli.
    private func step(slides: Bool) {
        let move = moves[ply]
        if slides, let piece = states[ply].board[move.from.row][move.from.col] {
            animatingPiece = AnimatingPiece(piece: piece, from: move.from, to: move.to)
            Task {
                try? await Task.sleep(for: .milliseconds(260))
                if animatingPiece?.to == move.to { animatingPiece = nil }
            }
            if states[ply].board[move.to.row][move.to.col] == nil { SoundManager.shared.playMove() } else { SoundManager.shared.playCapture() }
        }
        ply += 1
    }

    // MARK: Pogađanje

    func tap(_ position: Position) {
        guard canMove else { return }
        if let move = legalMoves.first(where: { $0.to == position }) {
            guess(move)
        } else if let piece = state.board[position.row][position.col], piece.color == game.master {
            select(position)
            Haptics.selection()
        } else {
            clearSelection()
        }
    }

    private func select(_ position: Position) {
        selected = position
        legalMoves = MoveGenerator.legalMoves(for: game.master, in: states[ply]).filter { $0.from == position }
    }

    private func clearSelection() {
        selected = nil
        legalMoves = []
    }

    private func guess(_ move: ChessMove) {
        clearSelection()
        if move.uci == moves[ply].uci {
            // Figura je već pod prstom igrača, pa bez klizanja.
            SoundManager.shared.playMove()
            step(slides: false)
            settle(clean ? .hit : .miss, as: .solved)
            return
        }
        let isGood = game.moments[index].also.contains(move.uci)
        attempt = (states[ply].applying(move), move)
        phase = .checking
        SoundManager.shared.playMove()
        if !isGood {
            clean = false
            Haptics.notification(.error)
        }
        task?.cancel()
        task = Task {
            try? await Task.sleep(for: .milliseconds(650))
            guard !Task.isCancelled else { return }
            attempt = nil
            if isGood {
                foundAlternative = true
                step(slides: true)
                settle(clean ? .hit : .miss, as: .solved)
            } else {
                phase = .wrong
            }
        }
    }

    private func settle(_ mark: Mark, as phase: Phase) {
        marks.append(mark)
        self.phase = phase
        if phase == .solved { Haptics.notification(.success) }
    }

    /// Prvo pokaže koja figura igra, pa tek onda ceo potez.
    func help() {
        guard canMove else { return }
        clean = false
        if hinted {
            clearSelection()
            step(slides: true)
            settle(.miss, as: .shown)
        } else {
            hinted = true
            select(moves[ply].from)
        }
    }

    // MARK: Pregled

    func review() {
        task?.cancel()
        animatingPiece = nil
        clearSelection()
        phase = .review
        ply = 0
    }

    func show(_ newPly: Int) {
        guard phase == .review else { return }
        ply = min(max(newPly, 0), length)
    }

    func close() { task?.cancel() }
}
