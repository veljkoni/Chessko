import Foundation
import Testing
@testable import ChesskoEngine

private func reason(_ fen: String, played: String, better: String, reply: String?,
                    before: EngineScore = .cp(0), after: EngineScore = .cp(400)) throws -> MistakeReason? {
    let state = try #require(GameState.fromFEN(fen))
    let mine = try #require(ChessMove.fromUCI(played, in: state))
    let next = state.applyingForSearch(mine)
    return MistakeExplainer.reason(
        before: state, played: mine, better: try #require(ChessMove.fromUCI(better, in: state)),
        reply: try reply.map { try #require(ChessMove.fromUCI($0, in: next)) },
        scoreBefore: before, scoreAfter: after)
}

@Test func pieceLeftWithoutDefenderIsNamed() throws {
    // Skakač ide na e5, gde ga dama uzima bez ijedne odbrane.
    #expect(try reason("3qk3/8/8/8/8/5N2/PPP5/2K5 w - - 0 1", played: "f3d4", better: "c1b1", reply: "d8d4")
            == .undefended(.knight, square: "d4"))
}

@Test func defendedPieceStillLostInTheExchange() throws {
    // Dama na d4 jeste branjena pešakom, ali je napada top: razmena gubi damu za topa.
    #expect(try reason("3rk3/8/8/8/8/2P5/3Q4/K7 w - - 0 1", played: "d2d4", better: "d2d8", reply: "d8d4")
            == .underdefended(.queen, square: "d4"))
}

@Test func equalTradeIsNotAHangingPiece() throws {
    // Beli uzima skakača, crni uzima nazad: razmena, ne ostavljena figura.
    #expect(try reason("4k3/8/2p5/3n4/8/4N3/8/4K3 w - - 0 1", played: "e3d5", better: "e1d2", reply: "c6d5") == nil)
}

@Test func forkIsRecognisedOnBothSides() throws {
    // Crni skakač sa b4 na c2+ napada kralja e1 i topa a1.
    #expect(try reason("4k3/8/8/8/1n6/8/7P/R3K3 w - - 0 1", played: "h2h3", better: "e1d2", reply: "b4c2")
            == .allowedFork(reply: "Sc2+"))
    // Isti motiv kao propuštena prilika belog.
    #expect(try reason("r3k3/8/8/1N6/8/8/7P/4K3 w - - 0 1", played: "h2h3", better: "b5c7", reply: "e8d8", after: .cp(0))
            == .missedFork)
}

@Test func forkThatCanBeTakenIsNotAFork() throws {
    let state = try #require(GameState.fromFEN("r2qk3/8/8/1N6/8/8/8/4K3 w - - 0 1"))
    let move = try #require(ChessMove.fromUCI("b5c7", in: state))
    #expect(!MistakeExplainer.isFork(move, in: state))   // dama uzima na c7
}

@Test func freePieceThatWasNotTaken() throws {
    #expect(try reason("4k3/8/8/3b4/8/2N5/7P/4K3 w - - 0 1", played: "h2h3", better: "c3d5", reply: "e8d7", after: .cp(0))
            == .missedCapture(.bishop, square: "d5"))
}

@Test func mateComesBeforeEverythingElse() throws {
    let fen = "4k3/8/8/3b4/8/2N5/7P/4K3 w - - 0 1"
    #expect(try reason(fen, played: "h2h3", better: "c3d5", reply: "e8d7", after: .mate(2)) == .allowedMate(2))
    #expect(try reason(fen, played: "h2h3", better: "c3d5", reply: "e8d7", before: .mate(3), after: .cp(-200)) == .missedMate(3))
}

@Test func pinnedDefenderDoesNotDefend() throws {
    // Lovac d5 je „branjen" skakačem f6? ne: skakač e7 je vezan topom e1 za kralja e8.
    let state = try #require(GameState.fromFEN("4k3/4n3/8/3b4/8/2N5/8/2K1R3 w - - 0 1"))
    let move = try #require(ChessMove.fromUCI("c3d5", in: state))
    #expect(MistakeExplainer.captureGain(move, in: state) == PieceType.bishop.materialValue)
}

// MARK: - Raspored i arhiva

private func sample(box: Int = 0) -> SavedMistake {
    SavedMistake(id: "g:1", fen: "x", played: "a2a3", better: "a2a4", theme: .fork, scoreBefore: 0,
                 box: box, due: "2026-12-25", learned: false)
}

@Test func correctAnswersSpreadOutAndThenItIsLearned() {
    var m = sample()
    var today = "2026-12-25"
    for expected in ["2026-12-26", "2026-12-29", "2027-01-05", "2027-01-19", "2027-02-18"] {
        m = MistakeSchedule.answered(m, correct: true, today: today)
        #expect(m.due == expected)
        today = m.due
    }
    #expect(!m.learned)
    #expect(MistakeSchedule.answered(m, correct: true, today: today).learned)
}

@Test func aMissComesBackTomorrow() {
    let m = MistakeSchedule.answered(sample(box: 4), correct: false, today: "2026-12-31")
    #expect(m.due == "2027-01-01" && m.box == 1 && !m.learned)
}

@MainActor
@Test func archiveKeepsGamesOnceAndCollectsOnlyMyMistakes() throws {
    let url = FileManager.default.temporaryDirectory.appendingPathComponent("archive-\(UUID().uuidString).json")
    defer { try? FileManager.default.removeItem(at: url) }
    let archive = GameArchive(fileURL: url)
    // Legalov mat: crni greši sa 6…Lxd1.
    let uci = ["e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "d7d6", "b1c3", "c8g4", "h2h3", "g4h5", "f3e5", "h5d1", "c4f7", "e8e7", "c3d5"]
    archive.add(opponent: .computer, playerIsWhite: true, result: .win, moves: Array(uci.prefix(4)), day: "2026-12-25")
    #expect(archive.snapshot.games.isEmpty)   // prekratka
    for _ in 0..<2 { archive.add(opponent: .computer, playerIsWhite: false, result: .loss, moves: uci, day: "2026-12-25") }
    #expect(archive.snapshot.games.count == 1)

    let id = try #require(archive.snapshot.games.first?.id)
    let replay = GameReplay(uci: uci)
    #expect(replay.moves.count == uci.count && replay.notations.last == "Sd5#")
    var scores = Array(repeating: EngineScore.cp(0), count: uci.count + 1)
    scores[10] = .cp(300)                    // 5…Lh5 (crni) je dozvolio, ali i 6.Sxe5 (beli) vredi
    scores[12] = .mate(2)                    // posle 6…Lxd1 beli matira u dva
    let best = replay.states.indices.map { i -> ChessMove? in
        i == 11 ? ChessMove.fromUCI("d6e5", in: replay.states[11]) : (i < uci.count ? MoveGenerator.legalMoves(for: replay.states[i].currentTurn, in: replay.states[i]).first : nil)
    }
    let analysis = GameAnalysis.build(notations: replay.notations, scores: scores,
                                      engineBestMatched: Array(repeating: false, count: uci.count))
    let details = MistakeExplainer.details(for: analysis, states: replay.states, played: replay.moves, best: best)
    let queen = try #require(details.first { $0.ply == 11 })
    #expect(queen.reason == .allowedMate(2) && queen.betterNotation == "dxe5")

    archive.record(analysis, details: details, replay: replay, gameId: id, today: "2026-12-25")
    #expect(archive.snapshot.games[0].analyzed)
    #expect(!archive.snapshot.mistakes.isEmpty)
    #expect(archive.snapshot.mistakes.allSatisfy { $0.fen.contains(" b ") })   // samo crni
    let count = archive.snapshot.mistakes.count
    archive.record(analysis, details: details, replay: replay, gameId: id, today: "2026-12-25")
    #expect(archive.snapshot.mistakes.count == count)

    let first = try #require(archive.due(today: "2026-12-25").first)
    archive.answer(first.id, correct: true, today: "2026-12-25")
    #expect(!archive.due(today: "2026-12-25").contains { $0.id == first.id })
    #expect(archive.due(today: "2026-12-26").contains { $0.id == first.id })

    #expect(GameArchive(fileURL: url).snapshot == archive.snapshot)   // preživi gašenje
    archive.delete(gameId: id)
    #expect(archive.snapshot == ArchiveSnapshot())
}
