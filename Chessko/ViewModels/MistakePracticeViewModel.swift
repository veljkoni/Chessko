import Foundation
import Observation

// MARK: - Vežba sopstvenih grešaka
//
// Pozicija pre greške; igrač traži bolji potez. Potez motora je tačan odmah, a drugi
// potez proverava motor i prima ga ako je skoro isto dobar. U raspored ulazi PRVI
// pokušaj; posle promašaja se i dalje traži rešenje, ali se ne broji ponovo.
// Android: `viewmodels/MistakePracticeViewModel.kt`.

@Observable
@MainActor
final class MistakePracticeViewModel {

    enum Phase: Equatable { case playing, checking, unverified, wrong, solved, shown, finished }

    /// Najveći gubitak (cp) sa kojim je i drugi potez dobar. Isti prag kao klasa „dobar".
    static let acceptedLoss = 50

    private(set) var queue: [SavedMistake] = []
    private(set) var index = 0
    private(set) var phase: Phase = .playing
    private(set) var state = GameState.initial()
    private(set) var lastMove: ChessMove?
    private(set) var selected: Position?
    private(set) var legalMoves: [ChessMove] = []
    /// Rešenje je bilo drugi dobar potez, ne potez motora.
    private(set) var foundAlternative = false
    private(set) var correctCount = 0

    @ObservationIgnored private var recorded = false
    @ObservationIgnored private var generation = 0
    @ObservationIgnored private let stockfish = StockfishBridge()
    @ObservationIgnored private let archive: GameArchive

    init(archive: GameArchive = .shared) { self.archive = archive }

    var current: SavedMistake? { queue.indices.contains(index) ? queue[index] : nil }
    var playerColor: PieceColor { start?.currentTurn ?? .white }
    var canMove: Bool { phase == .playing || phase == .wrong || phase == .unverified }

    private var start: GameState? { current.flatMap { GameState.fromFEN($0.fen) } }

    /// Zapis odigranog i boljeg poteza (srpska slova; prikaz ih prevodi).
    var playedNotation: String { notation(current?.played) }
    var betterNotation: String { notation(current?.better) }

    private func notation(_ uci: String?) -> String {
        guard let uci, let start, let move = ChessMove.fromUCI(uci, in: start) else { return "" }
        return start.applying(move).moveNotations.last ?? ""
    }

    func begin() {
        queue = archive.due().filter { mistake in
            guard let s = GameState.fromFEN(mistake.fen) else { return false }
            return ChessMove.fromUCI(mistake.better, in: s) != nil
        }
        index = 0
        correctCount = 0
        load()
    }

    private func load() {
        generation += 1
        selected = nil
        legalMoves = []
        lastMove = nil
        recorded = false
        foundAlternative = false
        guard let start else { phase = .finished; return }
        state = start
        phase = .playing
    }

    func next() {
        index += 1
        load()
    }

    func tap(_ position: Position) {
        guard canMove else { return }
        if let move = legalMoves.first(where: { $0.to == position && !isUnderpromotion($0) }) {
            attempt(move)
        } else if let piece = state.board[position.row][position.col], piece.color == state.currentTurn {
            phase = .playing
            selected = position
            legalMoves = MoveGenerator.legalMoves(for: piece.color, in: state).filter { $0.from == position }
            Haptics.selection()
        } else {
            selected = nil
            legalMoves = []
        }
    }

    /// Promocija ide u damu, osim kad je baš slabija promocija bolji potez.
    private func isUnderpromotion(_ move: ChessMove) -> Bool {
        guard case .promotion(let type) = move.flag else { return false }
        if let better = current?.better, better.hasPrefix(String(move.uci.prefix(4))) { return move.uci != better }
        return type != .queen
    }

    private func attempt(_ move: ChessMove) {
        guard let mistake = current else { return }
        let before = state
        state = before.applying(move)
        lastMove = move
        selected = nil
        legalMoves = []
        SoundManager.shared.playMove()

        if move.uci == mistake.better { finish(); return }
        if move.uci == mistake.played { reject(to: before); return }

        phase = .checking
        generation += 1
        let gen = generation
        let after = state
        Task {
            let eval = await stockfish.evaluate(state: after)
            guard gen == generation else { return }
            // Motor nije odgovorio: potez nije ni tačan ni pogrešan, pa se ništa ne upisuje.
            guard let eval else {
                state = before
                lastMove = nil
                phase = .unverified
                return
            }
            if GameAnalysis.cpLoss(before: .cp(mistake.scoreBefore), after: eval.score) < Self.acceptedLoss {
                foundAlternative = true
                finish()
            } else {
                reject(to: before)
            }
        }
    }

    private func finish() {
        if !recorded { correctCount += 1 }
        record(correct: true)
        phase = .solved
        Haptics.notification(.success)
    }

    private func reject(to before: GameState) {
        record(correct: false)
        phase = .checking           // potez se kratko vidi, pa se vraća
        Haptics.notification(.error)
        generation += 1
        let gen = generation
        Task {
            try? await Task.sleep(for: .milliseconds(650))
            guard gen == generation else { return }
            state = before
            lastMove = nil
            phase = .wrong
        }
    }

    private func record(correct: Bool) {
        guard !recorded, let id = current?.id else { return }
        archive.answer(id, correct: correct)
        recorded = true
    }

    func showSolution() {
        guard canMove, let start, let mistake = current, let move = ChessMove.fromUCI(mistake.better, in: start) else { return }
        record(correct: false)
        generation += 1
        selected = nil
        legalMoves = []
        state = start.applying(move)
        lastMove = move
        SoundManager.shared.playMove()
        phase = .shown
    }

    /// Zove se kad se ekran zatvori: zakasnela provera ne sme ništa da upiše.
    func cancel() { generation += 1 }
}
