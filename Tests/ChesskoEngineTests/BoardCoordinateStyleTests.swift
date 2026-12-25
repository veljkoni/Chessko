import Testing
@testable import ChesskoEngine

/// Koordinate moraju da se čitaju: veličina prati polje, a boja je ona sa većim kontrastom.
@Test func coordinatesGrowWithTheSquare() {
    #expect(BoardCoordinateStyle.fontSize(squareSide: 40) == 11)
    #expect(abs(BoardCoordinateStyle.fontSize(squareSide: 50.25) - 11.5575) < 0.001)
    #expect(BoardCoordinateStyle.fontSize(squareSide: 94) == 18)
}

@Test func coordinateInkAlwaysHasEnoughContrast() {
    // Kontrast izabrane boje za svaku osvetljenost podloge; najgori slučaj je na samoj granici.
    let ink = 0.0053
    for step in 0...1000 {
        let l = Double(step) / 1000
        let contrast = BoardCoordinateStyle.prefersWhite(luminance: l)
            ? 1.05 / (l + 0.05) : (l + 0.05) / (ink + 0.05)
        #expect(contrast >= 4.3, "osvetljenost \(l): \(contrast)")
    }
}
