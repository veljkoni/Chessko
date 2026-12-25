import SwiftUI

// MARK: - Step Practice View (pokretac `practice` i `test` koraka Puta)
//
// Ekran je NAMERNO tanak. Ceo tok resavanja (tap, provera poteza, protivnikov
// odgovor, animacije, rejting) vec zivi u `PuzzleViewModel`-u i deli se sa
// tabom Zadaci; ovde se dodaje samo ono sto korak ima a pojedinacan zadatak
// nema — red zadataka, traka napretka i zavrsetak koraka.
//
// Dve stvari koje ovaj ekran svesno NE nudi:
//
// 1. „Prikazi resenje". Na tabu Zadaci to je izlaz iz zaglavljenog zadatka; u
//    koraku Puta bi bio izlaz iz PROVERE — korak bi se zavrsavao gledanjem.
// 2. „Sledeci zadatak". Red je fiksan i napunjen unapred; sledeci stize sam
//    kad se tekuci resi.
//
// Sopstveni `PuzzleViewModel` (a ne onaj iz `ContentView`-a) je bitan: deljeni
// model bi ulaskom u korak pregazio zadatak dana koji korisnik mozda ima
// zapocet na drugom tabu, i obrnuto.

struct StepPracticeView: View {

    let step: CurriculumStep

    @State private var viewModel = PuzzleViewModel()

    /// `onAppear` se okida i pri povratku sa drugog ekrana; bez ovoga bi svaki
    /// povratak nulirao napredak kroz korak i izvukao nove zadatke.
    @State private var started = false

    @Environment(\.dismiss) private var dismiss
    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.verticalSizeClass) private var vSize

    /// Spec § 13: tablet = `regular` u obe ose.
    private var isTablet: Bool { hSize == .regular && vSize == .regular }

    @Environment(\.dynamicTypeSize) private var typeSize
    /// Izmerene visine delova oko table (za `BoardSizing.portrait`).
    @State private var blockHeights: [Int: CGFloat] = [:]

    // MARK: - Body

    var body: some View {
        ZStack {
            AppBackgroundView()

            GeometryReader { geo in
                if isTablet && geo.size.width > geo.size.height {
                    // spec § 13: tabla + panel 400 centrirani kao par, vrhovi poravnati.
                    HStack(alignment: .top, spacing: DS.Space.xl) {
                        board(side: boardSide(in: geo.size))
                            .padding(.vertical, DS.Space.xl)
                        ScrollView {
                            VStack(spacing: DS.Space.l) {
                                heading()
                                progressHeader
                                stats
                                footer
                            }
                            .padding(.vertical, DS.Space.xl)
                        }
                        .scrollBounceBehavior(.basedOnSize)
                        .frame(width: BoardSizing.tabletPanelWidth)
                    }
                    .frame(width: geo.size.width, height: geo.size.height, alignment: .top)
                } else {
                    column(size: geo.size)
                }
            }
        }
        .navigationTitle(navigationTitle)
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(DS.ground, for: .navigationBar)
        .toolbarBackground(.visible, for: .navigationBar)
        .onAppear {
            guard !started else { return }
            started = true
            viewModel.startStepPractice(step: step)
        }
    }

    // MARK: - Raspored

    /// Isti raspored kao Zadaci, uz napredak; tabla se smanjuje samo koliko mora da
    /// dugme stane bez skrolovanja. Telefon u pejzažu zadržava rezervu po visini.
    private func column(size: CGSize) -> some View {
        let clearance = FloatingTabBar.clearance(hSize)
        let p = BoardSizing.portrait(width: size.width, height: size.height - clearance,
                                     isTablet: isTablet,
                                     regular: BoardSizing.PuzzleChrome.step, tight: .stepTight,
                                     measuredBlocks: blockHeights.values.reduce(0, +),
                                     enlargedText: typeSize > .large)
        let isLandscape = size.width > size.height
        let side = isLandscape ? boardSide(in: size) : p.side
        let chrome = p.chrome
        let columnWidth = isTablet || isLandscape ? side : size.width
        let inset: CGFloat = isTablet || isLandscape ? 0 : 20

        return ScrollView {
            VStack(spacing: 0) {
                measured(0) { heading(titleLines: isLandscape && !isTablet ? 2 : 1) }
                    .padding(.horizontal, inset)
                    .padding(.top, chrome.titleTop)
                measured(1) { progressHeader.padding(.top, DS.Space.s) }
                    .padding(.horizontal, inset)
                    .padding(.bottom, chrome.titleBottom)

                board(side: side)
                    .environment(\.boardIsFullBleed, side >= size.width)

                measured(2) { stats }
                    .padding(.horizontal, inset)
                    .padding(.top, chrome.statsTop)
                    .padding(.bottom, chrome.statsBottom)

                measured(3) { footer }
                    .padding(.horizontal, inset)
                    .padding(.top, chrome.actionsTop)
                    .padding(.bottom, chrome.actionsBottom)
            }
            .frame(width: columnWidth)
            .frame(maxWidth: .infinity)
        }
        .scrollBounceBehavior(.basedOnSize)
        .safeAreaPadding(.bottom, clearance)
        .frame(width: size.width, height: size.height)
    }

    private func measured(_ block: Int, @ViewBuilder content: () -> some View) -> some View {
        content().onGeometryChange(for: CGFloat.self) { $0.size.height } action: {
            blockHeights[block] = $0
        }
    }

    private func heading(titleLines: Int = 1) -> some View {
        let side = viewModel.playerColor == .white ? Loc("Beli je na potezu") : Loc("Crni je na potezu")
        let finished = DSPuzzleStatus(text: step.isThemePractice ? Loc("Vežba je završena") : Loc("Korak je završen"), tone: .solved)
        let status: DSPuzzleStatus
        if isStepFinished {
            status = finished
        } else if viewModel.phase == .playing {
            status = DSPuzzleStatus(text: side)
        } else {
            status = DSPuzzleStatus(text: viewModel.statusMessage, tone: viewModel.phase.instructionTone)
        }
        let title: String?
        if case .unavailable = viewModel.phase {
            title = nil
        } else {
            title = viewModel.currentPuzzle.map { dsPuzzleTitle(themes: $0.themeList) }
        }
        return DSPuzzleHeading(
            title: title,
            status: status,
            reserved: [
                DSPuzzleStatus(text: side),
                DSPuzzleStatus(text: Loc("Pogrešno. Pokušaj ponovo."), tone: .wrong),
                DSPuzzleStatus(text: Loc("Greška — test kreće ispočetka"), tone: .wrong),
                finished,
            ],
            titleLines: titleLines
        )
    }

    @ViewBuilder
    private var stats: some View {
        if let puzzle = viewModel.currentPuzzle {
            DSPuzzleStats(rating: puzzle.rating, difficulty: puzzle.difficultyLabel,
                          playerRating: StatsManager.shared.puzzleRating)
        }
    }

    /// Strana table u pejzažu — zajednička funkcija `BoardSizing.boardSide` (spec § 13).
    /// Na telefonu ostaje rezerva 220 po visini: bez nje bi tabla progutala ceo ekran.
    private func boardSide(in size: CGSize) -> CGFloat {
        BoardSizing.boardSide(width: size.width, height: size.height,
                              isTablet: isTablet, isLandscape: size.width > size.height,
                              phoneHeightReserve: BoardSizing.stepPhoneHeightReserve)
    }

    private func board(side: CGFloat) -> some View {
        BoardView(
            board:            viewModel.gameState.board,
            isFlipped:        viewModel.isFlipped,
            selectedPosition: viewModel.selectedPosition,
            legalMoves:       viewModel.legalMovesForSelected,
            lastMove:         viewModel.lastMove,
            animatingPiece:   viewModel.animatingPiece,
            flyingCapture:    viewModel.flyingCapture,
            playerColor:      viewModel.playerColor,
            isPlayerTurn:     viewModel.isPlayerTurn,
            gameStatus:       viewModel.gameState.status,
            onTap:            { viewModel.tap(position: $0) }
        )
        .frame(width: side, height: side)
    }

    // MARK: - Traka napretka

    private var progressHeader: some View {
        let progress = viewModel.stepProgress
        // Pre nego sto se red napuni total je 0; brojac tada ne sme da kaze
        // „Zadatak 1 od 0".
        let total = max(progress.total, 1)
        let current = min(progress.solved + 1, total)

        return VStack(alignment: .leading, spacing: DS.Space.s) {
            HStack(spacing: DS.Space.s) {
                Text(LocF("Zadatak %lld od %lld", current, total))
                    .font(.dsCaption.weight(.semibold))
                    .foregroundStyle(DS.inkMuted)
                    .monospacedDigit()
                Spacer(minLength: 0)
            }

            // Po jedna pilula za svaki zadatak u redu — isti obrazac kao vezbe
            // otvaranja u lekcijama.
            // spec § 7: rešeni `accent`, tekući `accent` 40 %, nerešeni `fill`.
            HStack(spacing: DS.Space.xs) {
                ForEach(0..<total, id: \.self) { index in
                    Capsule()
                        .fill(segmentColor(index: index, solved: progress.solved))
                        .frame(height: 6)
                }
            }

            if viewModel.stepRequiresFlawless {
                // Ostaje i posle kraja (nevidljivo), da tabla ne skoči.
                Text(Loc("Test mora biti rešen bez greške"))
                    .font(.dsCaption)
                    .foregroundStyle(DS.warning)
                    .opacity(isStepFinished ? 0 : 1)
                    .accessibilityHidden(isStepFinished)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    private func segmentColor(index: Int, solved: Int) -> Color {
        if index < solved { return DS.accent }
        if index == solved && !isStepFinished { return DS.accent.opacity(0.4) }
        return DS.fill
    }

    // MARK: - Zavrsetak koraka

    /// Korak je gotov kad je resen SVAKI zadatak iz reda. Za `test` ovo je
    /// dostizno samo bez greske — prva greska ga vrati na pocetak sa novim
    /// zadacima, pa `stepSolved` krene od nule.
    private var isStepFinished: Bool {
        // `!stepFailed` je drugi branik za isti slucaj koji `isPlayerTurn` sada
        // gasi na izvoru: pao test NIJE zavrsen korak, ma koliko zadataka bilo
        // reseno. Bez ovoga bi ekran napisao "Korak je zavrsen" i ponudio
        // "Nazad na Put", dok Put isti korak jos vodi kao nezavrsen.
        let progress = viewModel.stepProgress
        return !viewModel.stepFailed && progress.total > 0 && progress.solved >= progress.total
    }

    /// Dugme koraka: tek kad je korak gotov. Visina je stalna, da tabla ne skoči.
    private var footer: some View {
        VStack {
            if isStepFinished {
                Button {
                    dismiss()
                } label: {
                    Text(step.isThemePractice ? Loc("Zatvori") : Loc("Nazad na Put"))
                }
                .buttonStyle(DSPrimaryButtonStyle())
            }
        }
        .frame(maxWidth: .infinity, minHeight: 46)
    }

    // MARK: - Naslov

    /// Isti tekst koji red nosi na ekranu Puta, iz istih kljuceva — korisnik
    /// dolazi sa tog ekrana i mora da prepozna gde je usao.
    private var navigationTitle: String {
        switch step.kind {
        case .practice(_, let count, _): return LocF("Vežba · %lld", count)
        case .test(_, let count, _):     return LocF("Test · %lld", count)
        case .lesson, .game:             return Loc("Put")
        }
    }
}
