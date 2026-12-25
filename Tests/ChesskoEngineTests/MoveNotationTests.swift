import Testing
@testable import ChesskoEngine

private func notation(_ fen: String, _ uci: String) throws -> String {
    let state = try #require(GameState.fromFEN(fen))
    let move = try #require(ChessMove.fromUCI(uci, in: state))
    return try #require(state.applying(move).moveNotations.last)
}

@Test func pieceLettersFollowTheAppLanguage() {
    let expected = ["sr": "Sf3", "en": "Nf3", "de": "Sf3", "fr": "Cf3", "it": "Cf3",
                    "ru": "Кf3", "zh-Hans": "Nf3", "hi": "Nf3"]
    for (code, text) in expected { #expect(MoveNotation.localized("Sf3", languageCode: code) == text) }
    let all = "Kd1 Dxd5+ Ta1 Lb5 e8=D# O-O-O"
    #expect(MoveNotation.localized(all, languageCode: "fr") == "Rd1 Dxd5+ Ta1 Fb5 e8=D# O-O-O")
    #expect(MoveNotation.localized(all, languageCode: "it") == "Rd1 Dxd5+ Ta1 Ab5 e8=D# O-O-O")
    #expect(MoveNotation.localized(all, languageCode: "ru") == "Крd1 Фxd5+ Лa1 Сb5 e8=Ф# O-O-O")
    #expect(MoveNotation.english(all) == "Kd1 Qxd5+ Ra1 Bb5 e8=Q# O-O-O")
    #expect(MoveNotation.localized(all, languageCode: "sr") == all)
}

@Test func twoPiecesForOneSquareAreToldApart() throws {
    #expect(try notation("4k3/8/8/8/8/5N2/8/1N2K3 w - - 0 1", "b1d2") == "Sbd2")
    #expect(try notation("4k3/8/8/8/8/5N2/3p4/1N2K3 w - - 0 1", "b1d2") == "Sbxd2")
    #expect(try notation("4k3/8/8/R7/8/8/8/R3K3 w - - 0 1", "a1a3") == "T1a3")
    #expect(try notation("8/2k5/8/8/4Q2Q/K7/8/7Q w - - 0 1", "h4e1") == "Dh4e1")
    #expect(try notation("4k3/8/8/8/8/8/8/1N2K3 w - - 0 1", "b1d2") == "Sd2")
}

@Test func pinnedTwinNeedsNoDisambiguation() throws {
    // Skakač na e2 je vezan za kralja (top e8), pa na d4 legalno može samo onaj sa f3.
    #expect(try notation("k3r3/8/8/8/8/5N2/4N3/4K3 w - - 0 1", "f3d4") == "Sd4")
}
