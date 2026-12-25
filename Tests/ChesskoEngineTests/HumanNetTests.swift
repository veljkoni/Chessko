import Foundation
import Testing
@testable import ChesskoEngine

private let root = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
private let net = HumanNet(url: root.appendingPathComponent("Chessko/human.bin"))
private let book = OpeningBook(data: (try? Data(contentsOf: root.appendingPathComponent("Chessko/Content/openings.json"))) ?? Data())

/// Vrednosti iz nezavisnog računa u numpy-ju nad istim (sažetim) težinama.
@Test(arguments: [
    ("r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQK2R b KQkq - 0 5", 1000, ["d7d6": 0.3787, "e8g8": 0.2422, "f6g4": 0.1358, "h7h6": 0.1339]),
    ("r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQK2R w KQkq - 0 5", 1500, ["c1g5": 0.3932, "c1e3": 0.1435, "e1g1": 0.1303, "h2h3": 0.1181]),
    ("8/P5k1/8/8/8/8/6K1/8 w - - 0 1", 1900, ["a7a8q": 0.8624, "a7a8r": 0.1219, "g2f3": 0.0068]),
    ("rnbqkbnr/ppp2ppp/4p3/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3", 1300, ["d2d4": 0.5433, "e5d6": 0.208, "g1f3": 0.0983]),
    ("4k2r/8/8/8/8/8/3p4/R3K3 b k - 0 1", 2100, ["h8h1": 0.3024, "d2d1q": 0.2644, "h8h2": 0.124, "e8f7": 0.0467]),
] as [(String, Int, [String: Double])])
func humanNetMatchesTheReference(fen: String, rating: Int, expected: [String: Double]) throws {
    let state = try #require(GameState.fromFEN(fen))
    let result = try #require(net).probabilities(for: state, rating: rating, opponent: rating)
    #expect(result.count == MoveGenerator.legalMoves(for: state.currentTurn, in: state).count)
    #expect(abs(result.reduce(0) { $0 + $1.p } - 1) < 1e-6)
    for (uci, p) in expected {
        let mine = try #require(result.first { $0.move.uci == uci }).p
        #expect(abs(mine - p) < 0.003, "\(uci): \(mine) umesto \(p)")
    }
}

@Test func everyBookLineIsLegal() throws {
    #expect(!book.isEmpty)
    for line in book.allLines { #expect(GameReplay(uci: line).moves.count == line.count, "\(line)") }
}

private func position(_ uci: String) -> GameState { GameReplay(uci: uci.split(separator: " ").map(String.init)).states.last! }

@Test func bookKnowsPositionsNotMoveOrder() {
    #expect(book.move(in: position("e2e4 e7e5 g1f3 b8c6"), temper: .open, roll: 0.5) != nil)
    // Isti raspored, drugi redosled poteza.
    #expect(book.move(in: position("g1f3 b8c6 e2e4 e7e5"), temper: .open, roll: 0.5) != nil)
    #expect(book.move(in: position("a2a3"), temper: .open, roll: 0.5) == nil)
}

/// Pet poteza lika protiv čudnih otvaranja: razvija se, ne vraća figure kući i ne šeta damu.
@Test(arguments: ["a2a3 b2b4 c1b2 e2e3 g2g3", "b1c3 e2e4 f1c4 g1f3 d2d3", "e2e3 d2d4 c2c4 b1c3 f1d3",
                  "e2e4 g1f3 f1c4 d2d3 b1c3", "d2d4 g1f3 g2g3 f1g2 c2c4", "c2c3 d2d4 g1f3 c1f4 e2e3"])
func opponentsOpenSensibly(white: String) throws {
    let net = try #require(net)
    for (index, opponent) in HumanOpponent.allCases.enumerated() {
        var state = GameState.initial(), line: [String] = [], home = 0
        for (i, uci) in white.split(separator: " ").enumerated() {
            guard let mine = ChessMove.fromUCI(String(uci), in: state) else { break }
            state = state.applying(mine)
            let roll = Double((index * 7 + i * 3) % 10) / 10
            let move = try #require(opponent.move(for: state, ply: state.moveHistory.count, net: net, book: book, roll: roll))
            let piece = try #require(state.board[move.from.row][move.from.col])
            if piece.type != .pawn, move.to.row == 0, move.flag == .normal { home += 1 }
            state = state.applying(move)
            line.append(state.moveNotations.last!)
        }
        print("OTV", opponent, white, "|", line.joined(separator: " "))
        #expect(home == 0, "\(opponent): \(line)")
    }
}

@Test func everyOpponentPlaysALegalGame() throws {
    let net = try #require(net)
    var seed = 7.0
    func roll() -> Double { seed = (seed * 16807).truncatingRemainder(dividingBy: 2147483647); return seed / 2147483647 }
    for opponent in HumanOpponent.allCases {
        var state = GameState.initial()
        for ply in 0..<24 {
            guard let move = opponent.move(for: state, ply: ply, net: net, book: book, roll: roll()) else { break }
            #expect(MoveGenerator.legalMoves(for: state.currentTurn, in: state).contains(move))
            state = state.applying(move)
        }
        #expect(state.moveHistory.count >= 10)
    }
}
