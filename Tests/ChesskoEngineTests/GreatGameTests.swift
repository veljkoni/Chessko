import Foundation
import Testing
@testable import ChesskoEngine

// Sadržaj poznatih partija je van dometa kompajlera: ovde se odigra svaka partija i proveri
// da svako pitanje ima svoje objašnjenje na svih osam jezika.

private let root = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
private let folder = root.appendingPathComponent("Chessko/Content/games")
private func games() throws -> [GreatGame] {
    try JSONDecoder().decode(GreatGameIndex.self, from: Data(contentsOf: folder.appendingPathComponent("index.json"))).games
}

@Test func greatGamesReplayAndAskOnlyTheMastersMoves() throws {
    let games = try games()
    #expect(games.count == 12)
    #expect(Set(games.map(\.id)).count == games.count)
    #expect(games.map(\.year) == games.map(\.year).sorted())
    for game in games {
        let (states, moves) = game.replay()
        #expect(moves.count == game.moves.count, "\(game.id): nelegalan potez na mestu \(moves.count)")
        #expect((5...8).contains(game.moments.count), "\(game.id)")
        #expect(game.moments.map(\.ply) == game.moments.map(\.ply).sorted())
        #expect(game.start <= game.moments[0].ply && game.cover < moves.count, "\(game.id)")
        for moment in game.moments {
            let state = states[moment.ply]
            #expect(state.currentTurn == game.master, "\(game.id) \(moment.ply)")
            for uci in moment.also {
                #expect(ChessMove.fromUCI(uci, in: state) != nil, "\(game.id) \(moment.ply) \(uci)")
                #expect(uci != game.moves[moment.ply], "\(game.id) \(moment.ply)")
            }
        }
    }
}

/// Partije koje su završene matom moraju i kod nas da završe matom.
@Test func greatGamesEndAsTheyDidOnTheBoard() throws {
    let mated = try games().filter { game in
        if case .checkmate = game.replay().states.last?.status { return true }
        return false
    }.map(\.id)
    #expect(Set(mated) == ["immortal", "evergreen", "opera", "reti", "lasker", "century"])
}

@Test func greatGameTextsCoverEveryMomentInEightLanguages() throws {
    let games = try games()
    for language in ["sr", "en", "fr", "de", "it", "ru", "zh-Hans", "hi"] {
        let texts = try JSONDecoder().decode(GreatGameTexts.self, from: Data(contentsOf: folder.appendingPathComponent("\(language).json"))).games
        #expect(Set(texts.keys) == Set(games.map(\.id)), "\(language)")
        for game in games {
            guard let text = texts[game.id] else { continue }
            #expect(text.notes.count == game.moments.count, "\(language) \(game.id)")
            for line in [text.title, text.white, text.black, text.master, text.place, text.story, text.ending] + text.notes {
                #expect(!line.trimmingCharacters(in: .whitespaces).isEmpty, "\(language) \(game.id)")
                #expect(!line.contains("**") && !line.contains("\u{FE0F}"), "\(language) \(game.id): \(line)")
            }
        }
    }
}

@Test func longStretchesPlayFasterButNeverTooLong() {
    #expect(GreatGame.stepInterval(gap: 1) == 0.75)
    #expect(abs(GreatGame.stepInterval(gap: 20) - 0.3) < 0.001)
    #expect(GreatGame.stepInterval(gap: 80) == 0.14)
}

/// Obe platforme isporučuju iste fajlove.
@Test func greatGamesAreIdenticalOnAndroid() throws {
    let android = root.appendingPathComponent("ChesskoAndroid/app/src/main/assets/games")
    let names = try FileManager.default.contentsOfDirectory(atPath: folder.path).sorted()
    #expect(try FileManager.default.contentsOfDirectory(atPath: android.path).sorted() == names)
    for name in names {
        #expect(try Data(contentsOf: folder.appendingPathComponent(name)) == Data(contentsOf: android.appendingPathComponent(name)), "\(name)")
    }
}
