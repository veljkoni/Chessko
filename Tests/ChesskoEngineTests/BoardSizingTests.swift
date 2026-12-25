import Testing
import Foundation
@testable import ChesskoEngine

// Spec § 13 — tabela „Očekivane vrednosti". Tabela je zadata u veličini PROZORA,
// pa test zadaje i hrom koji formula oduzima. Te vrednosti spec ne navodi; ovde
// su one koje uz formulu daju tabelu (i odgovaraju stvarnom hromu):
//   Pixel Tablet: chromeTop 88 (status 24 + traka 64), chromeBottom 80 (donja
//     traka), railWidth 80 u pejzažu (M3 `NavigationRail` od 840 dp).
//   iPad: chromeTop 98, chromeBottom 20 (indikator). 98 je vrednost iz koje
//     formula daje 688 na iPad-u 11" u pejzažu (834 − 98 − 48); iPad Pro 13"
//     daje 800 za svaki chromeTop ≤ 184.

private func side(_ w: CGFloat, _ h: CGFloat, tablet: Bool = true, landscape: Bool,
                  top: CGFloat = 0, bottom: CGFloat = 0, rail: CGFloat = 0,
                  phoneReserve: CGFloat = 0, inset: CGFloat = 0) -> CGFloat {
    BoardSizing.boardSide(width: w, height: h, isTablet: tablet, isLandscape: landscape,
                          chromeTop: top, chromeBottom: bottom, railWidth: rail,
                          phoneHeightReserve: phoneReserve, phoneSideInset: inset)
}

@Test func pixelTabletPortraitIs760() {
    #expect(side(800, 1280, landscape: false, top: 88, bottom: 80) == 760)
}

@Test func pixelTabletLandscapeIs664() {
    #expect(side(1280, 800, landscape: true, top: 88, rail: 80) == 664)
}

@Test func iPadPro13PortraitAndLandscapeAre800() {
    #expect(side(1032, 1376, landscape: false, top: 98, bottom: 20) == 800)
    #expect(side(1376, 1032, landscape: true, top: 98) == 800)
}

@Test func iPad11PortraitIs794AndLandscapeIs688() {
    #expect(side(834, 1194, landscape: false, top: 98, bottom: 20) == 794)
    #expect(side(1194, 834, landscape: true, top: 98) == 688)
}

// Izgled „Veče": tabla na telefonu u portretu ide od ivice do ivice.
@Test func phonePortraitBoardIsAsWideAsTheScreen() {
    #expect(side(393, 852, tablet: false, landscape: false) == 393)
    #expect(side(440, 956, tablet: false, landscape: false) == 440)
    #expect(side(700, 1000, tablet: false, landscape: false) == BoardSizing.phoneMaxSide)
}

@Test func phoneSideInsetNarrowsTheBoardForTheEvalBar() {
    // Eval traka 12 (traka + razmak): pozivalac prosleđuje 6 po strani.
    #expect(side(393, 852, tablet: false, landscape: false, inset: 6) == 381)
    // Tablet inset ne koristi: traku već nosi `evalBarReserve`.
    #expect(side(800, 1280, landscape: false, top: 88, bottom: 80, inset: 6) == 760)
}

@Test func phoneLandscapeStaysBoundByHeight() {
    // Bez granice po visini tabla bi dobila 560 na ekranu visokom 390.
    #expect(side(844, 390, tablet: false, landscape: true, phoneReserve: 16) == 374)
}

@Test func phoneReserveKeepsOldStepGuard() {
    // Koraci Puta: zatečena rezerva 220 po visini i u portretu.
    #expect(side(375, 548, tablet: false, landscape: false, phoneReserve: 220) == 328)
    #expect(side(390, 760, tablet: false, landscape: false, phoneReserve: 220) == 390)
}

@Test func tabletNeverExceeds800AndNeverGoesNegative() {
    #expect(side(4000, 4000, landscape: false) == BoardSizing.tabletMaxSide)
    #expect(side(4000, 4000, landscape: true) == BoardSizing.tabletMaxSide)
    #expect(side(100, 100, landscape: true) == 0)
}

// MARK: - Igra, telefon u portretu (izgled „Veče")
//
// Red akcija (Vrati, Predaj, Više) mora da stane na ekran bez skrolovanja. Prostor
// ekrana = prozor − statusna traka − traka tabova (52) − indikator.

private func game(_ w: CGFloat, _ h: CGFloat, measured: CGFloat = 0, inset: CGFloat = 0,
                  enlarged: Bool = false) -> BoardSizing.GamePortrait {
    BoardSizing.gamePortrait(width: w, height: h, isTablet: false,
                             measuredBlocks: measured, enlargedText: enlarged, sideInset: inset)
}

@Test func gameOnUsualPhoneKeepsTheFullWidthBoard() {
    // 393 × 852: status 59, tabovi 52, indikator 34.
    let g = game(393, 852 - 59 - 52 - 34)
    #expect(g.side == 393)
    #expect(g.chrome == .regular)
}

@Test func gameOnShortPhoneKeepsTheActionsOnScreen() {
    // 375 × 667: status 20, tabovi 52, bez indikatora.
    let space: CGFloat = 667 - 20 - 52
    let g = game(375, space)
    #expect(g.chrome == .tight)
    #expect(g.side + g.chrome.contentHeight <= space)
    // Popušta samo koliko mora: ništa visine ne ostaje neiskorišćeno.
    #expect(g.side + g.chrome.contentHeight == space)
    #expect(g.side > 375 * 0.85)
}

@Test func gameTightChromeAloneCanSaveTheFullWidth() {
    // 375 × 812 (status 50): običan razmak ne staje za 1 pt, zbijen staje.
    let g = game(375, 812 - 50 - 52 - 34)
    #expect(g.side == 375)
    #expect(g.chrome == .tight)
}

@Test func gameTwoLineStatusShrinksTheBoardNotTheActions() {
    // Dvoredna poruka o kraju partije: izmereni sadržaj je viši za jedan red (27).
    let space: CGFloat = 667 - 20 - 52
    let measured = BoardSizing.GameChrome.blocks + 27
    for inset: CGFloat in [0, 7] {
        let g = game(375, space, measured: measured, inset: inset)
        #expect(g.side + g.chrome.spacing + measured == space)
        #expect(g.side > 375 * 0.8)
    }
}

@Test func gameTallerLettersUseTightSpacingBeforeTheBoardGivesUp() {
    // Ruski naslovi su viši (Literata): na 393 × 852 tabla ostaje puna.
    let g = game(393, 852 - 59 - 52 - 34, measured: BoardSizing.GameChrome.blocks + 16)
    #expect(g.side == 393)
    #expect(g.chrome == .tight)
}

@Test func gameWithHugeTextScrollsInsteadOfATinyBoard() {
    #expect(game(375, 595, measured: 420, enlarged: true).side == 375)
}

@Test func gameAtDefaultTextSizeKeepsTheActionsBelowTheShare() {
    // Između 200 i 55 % širine: uvećan tekst skroluje, običan smanjuje tablu.
    let measured = 595 - BoardSizing.GameChrome.tight.spacing - 203
    #expect(game(375, 595, measured: measured).side == 203)
    #expect(game(375, 595, measured: measured, enlarged: true).side == 375)
}

@Test func gameInALowWindowScrollsWithTheFullBoard() {
    #expect(game(412, 440).side == 412)
    // Granica: 200 još staje, ispod toga ekran skroluje.
    let chrome = BoardSizing.GameChrome.tight.contentHeight
    #expect(game(412, chrome + 200).side == 200)
    #expect(game(412, chrome + 199).side == 412)
}

@Test func gameTwoLineStatusOnTheShortestPhoneDoesNotScroll() {
    // 360 × 640, traka 56, navigacija 48 (Android): isti prostor, iste akcije na ekranu.
    let measured = BoardSizing.GameChrome.blocks + 27
    let space: CGFloat = 640 - 24 - 56 - 48
    let g = game(360, space, measured: measured)
    #expect(g.side >= BoardSizing.gameMinBoardSide)
    #expect(g.side + g.chrome.spacing + measured == space)
}

@Test func gameEvalBarNarrowsTheBoardOnUsualPhone() {
    #expect(game(393, 707, inset: 7).side == 379)
}

@Test func gameOnTabletFollowsTheTable() {
    let g = BoardSizing.gamePortrait(width: 834, height: 1100, isTablet: true,
                                     measuredBlocks: 0, enlargedText: false, sideInset: 7)
    #expect(g.side == 794)
    #expect(g.chrome == .regular)
}

// MARK: - Zadaci i koraci, telefon u portretu (izgled „Veče")

private func column<C: BoardChrome>(_ regular: C, _ tight: C, width: CGFloat, height: CGFloat,
                                    measured: CGFloat = 0) -> (side: CGFloat, chrome: C) {
    BoardSizing.portrait(width: width, height: height, isTablet: false, regular: regular, tight: tight,
                         measuredBlocks: measured, enlargedText: false)
}

@Test func puzzleOnShortPhoneKeepsTheSolutionButtonOnScreen() {
    // 375 × 667: status 20, tabovi 52.
    let space: CGFloat = 667 - 20 - 52
    let p = column(BoardSizing.PuzzleChrome.puzzle, .puzzleTight, width: 375, height: space)
    #expect(p.chrome == .puzzleTight)
    #expect(p.side + p.chrome.spacing + p.chrome.blocks <= space)
    #expect(p.side > 375 * 0.9)
}

@Test func puzzleOnUsualPhoneKeepsTheFullWidthBoard() {
    let p = column(BoardSizing.PuzzleChrome.puzzle, .puzzleTight, width: 393, height: 852 - 59 - 52 - 34)
    #expect(p.side == 393)
    #expect(p.chrome == .puzzle)
}

@Test func practiceStepOnShortPhoneKeepsTheActionsOnScreen() {
    // Korak ima i sistemsku navigacionu traku (44).
    let space: CGFloat = 667 - 20 - 44 - 52
    let p = column(BoardSizing.PuzzleChrome.step, .stepTight, width: 375, height: space)
    #expect(p.side + p.chrome.spacing + p.chrome.blocks <= space)
    #expect(p.side > 375 * 0.8)
}

@Test func gameStepOnShortPhoneKeepsTheFooterOnScreen() {
    let space: CGFloat = 667 - 20 - 44 - 52
    let g = column(BoardSizing.StepGameChrome.regular, .tight, width: 375, height: space)
    #expect(g.side + g.chrome.spacing + g.chrome.blocks <= space)
    #expect(g.side > 375 * 0.85)
}

@Test func onlineGameOnShortPhoneKeepsTheActionsOnScreen() {
    // 375 × 667, celoekranski prikaz bez trake tabova.
    let space: CGFloat = 667 - 20
    let g = column(BoardSizing.OnlineChrome.regular, .tight, width: 375, height: space)
    #expect(g.chrome == .tight)
    #expect(g.side + g.chrome.spacing + g.chrome.blocks <= space)
    #expect(g.side > 375 * 0.85)
}

@Test func onlineGameOnUsualPhoneKeepsTheFullWidthBoard() {
    let g = column(BoardSizing.OnlineChrome.regular, .tight, width: 393, height: 852 - 59 - 34)
    #expect(g.side == 393)
    #expect(g.chrome == .regular)
}

// Visine SADRŽAJA (bez razmaka rasporeda): dva reda igrača, stanje, red poteza, akcije.
private let onlineContent: CGFloat = 2 * 52 + 56 + 46 + 52

private func onlineLayout(_ height: CGFloat, _ measured: CGFloat) -> (side: CGFloat, chrome: BoardSizing.OnlineChrome) {
    column(BoardSizing.OnlineChrome.regular, .tight, width: 375, height: height, measured: measured)
}

/// Visina sadržaja se meri PRE razmaka: sa njima bi izbor rasporeda zavisio od sebe i
/// menjao se pri svakom prolazu. Čita izvor, isto kao Android `OnlineGameMeasureTest`.
@Test func onlineContentIsMeasuredWithoutItsPadding() throws {
    let root = URL(fileURLWithPath: #filePath)
        .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
    let lines = try String(contentsOf: root.appendingPathComponent("Chessko/Views/OnlineGameView.swift"), encoding: .utf8)
        .components(separatedBy: "\n").map { $0.trimmingCharacters(in: .whitespaces) }
    for name in ["opponentHeight", "playerHeight", "endHeight", "actionsHeight"] {
        let line = try #require(lines.firstIndex { $0.hasPrefix(".onGeometryChange") && $0.contains("{ \(name) = $0 }") })
        #expect(!lines[line - 1].hasPrefix(".padding"), "\(name) meri i razmak")
        #expect(lines[line + 1].hasPrefix(".padding"), "\(name): razmak ide posle merenja")
    }
}

@Test(arguments: [CGSize(width: 375, height: 647), CGSize(width: 360, height: 616)])
func onlineEndBlockFitsShortPhonesWithoutResizingTheBoard(size: CGSize) {
    let g = column(BoardSizing.OnlineChrome.regular, .tight, width: size.width, height: size.height,
                   measured: onlineContent)
    let c = g.chrome
    let buttons: CGFloat = 2 * 48 + 8
    let rows: CGFloat = 2 * 52
    let ribbon = BoardSizing.onlineEndShowsRibbon(height: size.height, side: g.side, chrome: c,
                                                  rows: rows, buttons: buttons)
    let top = c.bar + c.opponentTop + c.opponentBottom + c.playerTop + c.playerBottom
    let end = (ribbon ? BoardSizing.OnlineChrome.ribbonHeight : 0) + BoardSizing.onlineEndTop + buttons + c.actionsBottom
    #expect(top + rows + g.side + end <= size.height)
}

@Test func onlineEndKeepsTheMoveRowWhereThereIsRoom() {
    let height: CGFloat = 852 - 59 - 34
    let g = onlineLayout(height, onlineContent)
    #expect(BoardSizing.onlineEndShowsRibbon(height: height, side: g.side, chrome: g.chrome,
                                             rows: 104, buttons: 104))
}
