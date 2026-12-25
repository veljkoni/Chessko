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

@Test func bookFollowsTheGameAndStopsOutsideIt() {
    #expect(book.move(after: ["e2e4", "e7e5", "g1f3", "b8c6"], temper: .open, roll: 0.5) != nil)
    #expect(book.move(after: ["a2a3"], temper: .open, roll: 0.5) == nil)
}

@Test func everyOpponentPlaysALegalGame() throws {
    let net = try #require(net)
    var seed = 7.0
    func roll() -> Double { seed = (seed * 16807).truncatingRemainder(dividingBy: 2147483647); return seed / 2147483647 }
    for opponent in HumanOpponent.allCases {
        var state = GameState.initial(), played: [String] = []
        for _ in 0..<20 {
            guard let move = opponent.move(for: state, played: played, net: net, book: book, roll: roll()) else { break }
            #expect(MoveGenerator.legalMoves(for: state.currentTurn, in: state).contains(move))
            state = state.applying(move)
            played.append(move.uci)
        }
        #expect(played.count >= 10)
    }
}
