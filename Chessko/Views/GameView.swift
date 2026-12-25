import SwiftUI

// MARK: - Game View

struct GameView: View {
    var viewModel: GameViewModel
    var localization: LocalizationManager = .shared
    @AppStorage("showEvalBar") private var showEvalBar: Bool = false
    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.verticalSizeClass) private var vSize
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var showColorPicker = false
    @State private var showNewGameConfirm = false
    @State private var showResignConfirm = false
    @State private var showSettings = false
    @State private var showAnalysis = false
    @State private var dismissGameOverOverlay = false
    @State private var showMoveList = false
    /// Izmerene visine blokova u portretu (bez razmaka), da red akcija ostane na ekranu i
    /// kad je tekst viši nego što je računato.
    @State private var blockHeights: [PortraitBlock: CGFloat] = [:]
    private enum PortraitBlock { case opponent, turn, ribbon, actions }
    /// Panel u pejzažu: visina dela iznad liste; lista dobija ostatak.
    @State private var panelTopHeight: CGFloat = 0

    enum PendingSelection {
        case computer
        case localFriend
        case chessClock
        /// „Nova partija" iz menija „Više" — isti protivnik i ista boja.
        case restart
    }
    @State private var pendingSelection: PendingSelection? = nil
    @State private var showChessClock = false
    @State private var showOnline = false

    /// Širina panela u pejzažu.
    private static let landscapePanelWidth: CGFloat = 400
    /// Bočna margina teksta u portretu.
    private static let sideMargin: CGFloat = 20

    var body: some View {
        // Bez sistemske navigacione trake: ekran crta svoju (`DSScreenBar`).
        GeometryReader { geo in
            if geo.size.width > geo.size.height {
                landscapeLayout(size: geo.size)
            } else {
                portraitLayout(size: geo.size)
            }
        }
        .background(AppBackgroundView())
        .overlay(gameOverOverlay)
        .overlay(promotionOverlay)
        .overlay(colorPickerOverlay)
        .alert(Loc("Napustiti partiju?"), isPresented: $showNewGameConfirm) {
            Button(Loc("Napusti"), role: .destructive) {
                if let selection = pendingSelection {
                    executeNewGameSelection(selection)
                    pendingSelection = nil
                }
            }
            Button(Loc("Nastavi"), role: .cancel) {
                pendingSelection = nil
            }
        } message: {
            Text(Loc("Partija je u toku. Sigurno želiš da počneš iznova?"))
        }
        // spec § 5: „Predati partiju?" · „Nastavi" (otkazivanje) · „Predaj"
        // (destruktivno). Bez teksta na „Vi" — obraćanje je „ti" svuda.
        .alert(Loc("Predati partiju?"), isPresented: $showResignConfirm) {
            Button(Loc("Predaj"), role: .destructive) {
                viewModel.resign()
            }
            Button(Loc("Nastavi"), role: .cancel) {}
        }
        .sheet(isPresented: $showMoveList) {
            MoveListSheet(notations: viewModel.gameState.moveNotations,
                          selectedMoveIndex: viewModel.viewingMoveIndex,
                          canStepBackward: viewModel.canStepBackward,
                          canStepForward: viewModel.canStepForward,
                          onStart: { viewModel.goToStart() },
                          onEnd: { viewModel.goToEnd() },
                          onSelectMove: { viewModel.goToMove($0) })
        }
        .sheet(isPresented: $showSettings) {
            SettingsSheet(gameViewModel: viewModel, localization: localization)
        }
        .fullScreenCover(isPresented: $showChessClock) {
            ChessClockView()
        }
        .fullScreenCover(isPresented: $showOnline) {
            OnlineGameView()
        }
        .sheet(isPresented: $showAnalysis) {
            AnalysisView(input: viewModel.analysisInput)
        }
    }

    // MARK: - Raspored

    /// Spec § 13: tablet = `regular` u obe ose (iPhone Max u pejzažu je `regular`
    /// samo po širini — telefon). Split View / Slide Over = `compact` = telefon.
    private var isTablet: Bool { hSize == .regular && vSize == .regular }

    private var evalBarWidth: CGFloat { showEvalBar ? EvalBarView.width + DS.Space.xs : 0 }

    // MARK: Traka na vrhu

    private var newGameMenu: some View {
        Menu {
            Button {
                handleNewGameSelection(.computer)
            } label: {
                Label(Loc("Igraj protiv računara"), image: "ui.racunar")
            }

            Button {
                handleNewGameSelection(.localFriend)
            } label: {
                Label(Loc("Igraj sa prijateljem"), image: "ui.prijatelj")
            }

            Button {
                handleNewGameSelection(.chessClock)
            } label: {
                Label(Loc("Šahovski sat"), image: "ui.sat")
            }

            Button {
                showOnline = true
            } label: {
                Label(Loc("Igraj preko interneta"), image: "ui.online")
            }
        } label: {
            DSIcon("plus")
                .foregroundStyle(DS.ink)
                .frame(minWidth: 44, minHeight: 44, alignment: .leading)
                .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityLabel(Loc("Nova igra"))
    }

    private var settingsButton: some View {
        Button {
            showSettings = true
        } label: {
            DSIcon("podesavanja")
                .foregroundStyle(DS.ink)
                .frame(minWidth: 44, minHeight: 44, alignment: .trailing)
                .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityLabel(Loc("Podešavanja"))
    }

    private var stepControls: some View {
        MoveStepControls(
            canStepBackward: viewModel.canStepBackward,
            canStepForward: viewModel.canStepForward,
            onStart: { viewModel.goToStart() },
            onBack: { viewModel.stepBackward() },
            onForward: { viewModel.stepForward() },
            onEnd: { viewModel.goToEnd() }
        )
    }

    // MARK: Portret

    /// Od vrha: traka, protivnik, tabla, ko je na potezu, red poteza, akcije. Traka
    /// stoji, ostalo skroluje samo kad ne staje (vrlo velik tekst). Veličinu table i
    /// razmake daje `BoardSizing.gamePortrait`.
    private func portraitLayout(size: CGSize) -> some View {
        let clearance = FloatingTabBar.clearance(hSize)
        let layout = BoardSizing.gamePortrait(
            width: size.width, height: size.height - clearance, isTablet: isTablet,
            measuredBlocks: blockHeights.values.reduce(0, +),
            enlargedText: typeSize > .large,
            sideInset: evalBarWidth / 2)
        let chrome = layout.chrome
        // Tablet: kolona široka kao tabla (sa eval trakom).
        let columnWidth = isTablet ? layout.side + evalBarWidth : size.width
        let margin = isTablet ? 0 : Self.sideMargin

        return VStack(spacing: 0) {
            DSScreenBar(height: chrome.bar, horizontalPadding: isTablet ? 0 : 18) {
                newGameMenu
            } title: {
                EmptyView()
            } trailing: {
                settingsButton
            }
            .frame(maxWidth: columnWidth)

            ScrollView {
                VStack(spacing: 0) {
                    measured(.opponent, opponentRow)
                        .padding(.top, chrome.opponentTop)
                        .padding(.bottom, chrome.opponentBottom)
                        .padding(.horizontal, margin)

                    boardRow(side: layout.side)

                    measured(.turn, turnHeader(large: false))
                        .padding(.top, chrome.turnTop)
                        .padding(.bottom, chrome.turnBottom)
                        .padding(.horizontal, margin)

                    measured(.ribbon, MoveRibbon(
                        notations: viewModel.gameState.moveNotations,
                        selectedMoveIndex: viewModel.viewingMoveIndex,
                        canStepBackward: viewModel.canStepBackward,
                        canStepForward: viewModel.canStepForward,
                        onBack: { viewModel.stepBackward() },
                        onForward: { viewModel.stepForward() },
                        onOpenList: { showMoveList = true }
                    ))

                    measured(.actions, actionBar)
                        .padding(.top, chrome.actionsTop)
                        .padding(.bottom, chrome.actionsBottom)
                        .padding(.horizontal, isTablet ? 0 : DS.Space.l)
                }
                .frame(maxWidth: columnWidth)
                .frame(maxWidth: .infinity)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .frame(maxWidth: .infinity)
        .safeAreaPadding(.bottom, clearance)
    }

    private func measured(_ block: PortraitBlock, _ content: some View) -> some View {
        content.onGeometryChange(for: CGFloat.self) { $0.size.height } action: { blockHeights[block] = $0 }
    }

    // MARK: Pejzaž

    /// Tabla i panel 400 kao par, vrhovi poravnati. U panelu: traka, protivnik, ko je
    /// na potezu, cela lista, akcije na dnu table. Kad gornji deo ne staje (nizak
    /// telefon), skroluje on, a akcije ostaju. Pregled partije: na tabletu ispod liste,
    /// na telefonu u traci, da listi ne uzima visinu.
    private func landscapeLayout(size: CGSize) -> some View {
        let side = BoardSizing.boardSide(width: size.width, height: size.height,
                                         isTablet: isTablet, isLandscape: true,
                                         phoneHeightReserve: DS.Space.s * 2)
        let gap = isTablet ? 28 : DS.Space.l
        let panelWidth = max(0, min(Self.landscapePanelWidth,
                                    size.width - side - evalBarWidth - gap * 3))
        let chrome = isTablet ? BoardSizing.GameChrome.regular : .tight
        let hasMoves = viewModel.totalReviewMoves > 0

        return HStack(alignment: .top, spacing: gap) {
            boardRow(side: side)

            VStack(spacing: 0) {
                DSScreenBar(height: chrome.bar, horizontalPadding: 0) {
                    newGameMenu
                } title: {
                    if !isTablet && hasMoves {
                        stepControls.frame(maxWidth: 220)
                    }
                } trailing: {
                    settingsButton
                }

                GeometryReader { area in
                    ScrollView {
                        VStack(spacing: 0) {
                            VStack(spacing: 0) {
                                opponentRow
                                    .padding(.top, isTablet ? DS.Space.l : 0)
                                    .padding(.bottom, isTablet ? 26 : chrome.opponentBottom)
                                turnHeader(large: isTablet)
                                    .padding(.bottom, isTablet ? 20 : chrome.turnBottom)
                            }
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { panelTopHeight = $0 }

                            MoveHistoryView(
                                notations: viewModel.gameState.moveNotations,
                                selectedMoveIndex: viewModel.viewingMoveIndex,
                                onSelectMove: { viewModel.goToMove($0) }
                            )
                            .frame(height: max(MoveHistoryView.rowHeight * 2, area.size.height - panelTopHeight))
                        }
                    }
                    .scrollBounceBehavior(.basedOnSize)
                }

                if isTablet && hasMoves {
                    stepControls
                        .padding(.top, DS.Space.s)
                }
                actionBar
                    .padding(.top, isTablet ? DS.Space.l : DS.Space.xs)
            }
            .frame(width: panelWidth, height: side)
        }
        .padding(.vertical, isTablet ? DS.Space.xl : DS.Space.s)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
    }

    private func boardRow(side: CGFloat) -> some View {
        HStack(spacing: DS.Space.xs) {
            if showEvalBar {
                EvalBarView(
                    evaluation: viewModel.evaluationScore,
                    mateIn: viewModel.evaluationMateIn,
                    isFlipped: viewModel.isFlipped
                )
                .frame(height: side)
            }

            BoardView(
                board:            viewModel.displayState.board,
                isFlipped:        viewModel.isFlipped,
                selectedPosition: viewModel.isReviewing ? nil : viewModel.selectedPosition,
                legalMoves:       viewModel.isReviewing ? [] : viewModel.legalMovesForSelected,
                lastMove:         viewModel.displayLastMove,
                animatingPiece:   viewModel.animatingPiece,
                flyingCapture:    viewModel.flyingCapture,
                playerColor:      viewModel.activePlayerColor,
                isPlayerTurn:     viewModel.isPlayerTurn,
                gameStatus:       viewModel.displayState.status,
                onTap:            { viewModel.tap(position: $0) }
            )
            .frame(width: side, height: side)
            // Ravna tabla bez uglova i senke na svakom rasporedu ovog ekrana.
            .environment(\.boardIsFullBleed, true)
        }
    }

    // MARK: - Akciona traka

    private var canAnalyze: Bool {
        viewModel.isGameOver && !viewModel.gameState.moveNotations.isEmpty
    }

    private var actionBar: some View {
        GameActionBar(
            canUndo: viewModel.canUndo,
            canResign: viewModel.canResign,
            onUndo: { viewModel.undo() },
            onResign: { showResignConfirm = true }
        ) {
            // „Više": Podeli, Nova partija, Analiza. Analiza je ovde u OBA
            // rasporeda (portret i pejzaž dele traku) i u dijalogu kraja partije.
            ShareLink(item: viewModel.generatePGN()) {
                Label(Loc("Podeli"), image: "ui.podeli")
            }
            .disabled(viewModel.gameState.moveNotations.isEmpty)

            Button {
                handleNewGameSelection(.restart)
            } label: {
                Label(Loc("Nova partija"), image: "ui.ponovo")
            }

            Button {
                showAnalysis = true
            } label: {
                Label(Loc("Analiza"), image: "ui.analiza")
            }
            .disabled(!canAnalyze)
        }
    }

    // MARK: - Igrači i ko je na potezu

    private var topColor: PieceColor { viewModel.isFlipped ? .white : .black }
    private var bottomColor: PieceColor { viewModel.isFlipped ? .black : .white }

    private func captured(by color: PieceColor) -> [ChessPiece] {
        color == .white ? viewModel.gameState.capturedByWhite : viewModel.gameState.capturedByBlack
    }

    private func isActive(_ color: PieceColor) -> Bool {
        viewModel.gameState.currentTurn == color && !viewModel.isGameOver && !viewModel.isReviewing
    }

    private func isComputer(_ color: PieceColor) -> Bool {
        viewModel.gameMode == .vsComputer && color != viewModel.playerColor
    }

    /// Protivnik (gore): ime, drugi red „Srednje, oko 1300" i strelica; tap otvara
    /// izbor protivnika i nivoa. Ko je na potezu piše u `turnHeader`-u.
    private var opponentRow: some View {
        let color = topColor
        return Menu {
            opponentMenu
        } label: {
            DSPlayerRow(
                color: color,
                name: headerLabel(for: color),
                isComputer: isComputer(color),
                subtitle: isComputer(color) ? opponentSubtitle : nil,
                subtitleAccessibility: isComputer(color)
                    ? opponentSubtitle + ", " + (color == .black ? Loc("igra crnima") : Loc("igra belima"))
                    : nil,
                isActive: isActive(color),
                materialAdvantage: materialAdvantage(for: color),
                capturedPieces: captured(by: color),
                flyingCapture: viewModel.flyingCapture,
                showsChevron: true
            )
        }
        .buttonStyle(DSPressableButtonStyle())
    }

    /// Izbor protivnika i nivoa (spec § 5 — „Računar" i „Srednje" iz stare
    /// Android trake prelaze ovde). Promena protivnika pokreće novu partiju
    /// (uz potvrdu ako je partija u toku); promena nivoa važi odmah.
    @ViewBuilder
    private var opponentMenu: some View {
        if viewModel.gameMode == .vsComputer {
            Picker(Loc("Težina"), selection: Binding(
                get: { viewModel.difficulty },
                set: { viewModel.setDifficulty($0) }
            )) {
                ForEach(GameDifficulty.allCases, id: \.self) { diff in
                    Text(diff.title).tag(diff)
                }
            }
            .pickerStyle(.inline)

            if viewModel.difficulty == .stockfish {
                Picker(Loc("Stockfish nivo"), selection: Binding(
                    get: { viewModel.stockfishLevel },
                    set: { viewModel.setStockfishLevel($0) }
                )) {
                    ForEach(StockfishLevel.allCases, id: \.self) { level in
                        Text(level.label).tag(level)
                    }
                }
                .pickerStyle(.menu)
            }

            Divider()

            Button {
                handleNewGameSelection(.localFriend)
            } label: {
                Label(Loc("Igraj sa prijateljem"), image: "ui.prijatelj")
            }
        } else {
            Button {
                handleNewGameSelection(.computer)
            } label: {
                Label(Loc("Igraj protiv računara"), image: "ui.racunar")
            }
        }
    }

    /// „Srednje, oko 1300". Rejting se izostavlja kad ga nema (Stockfish „Maksimalno").
    private var opponentSubtitle: String {
        guard let elo = opponentElo else { return viewModel.difficulty.label }
        return viewModel.difficulty.label + ", "
            + LocF("oko %@", elo.trimmingCharacters(in: CharacterSet(charactersIn: "~")))
    }

    private var opponentElo: String? {
        switch viewModel.difficulty {
        case .beginner:  return "500"
        case .easy:      return "900"
        case .medium:    return "1300"
        case .hard:      return "1700"
        case .stockfish: return viewModel.stockfishLevel.elo
        }
    }

    /// Ko je na potezu; u pregledu „Potez N od M", na kraju ishod.
    private var turnTitle: String {
        if viewModel.isReviewing {
            return viewModel.currentReviewMoveIndex == 0
                ? Loc("Početna pozicija")
                : String(format: Loc("Potez %d od %d"), viewModel.currentReviewMoveIndex, viewModel.totalReviewMoves)
        }
        if viewModel.isGameOver { return viewModel.statusMessage }
        if viewModel.gameMode == .localFriend {
            return viewModel.gameState.currentTurn == .white ? Loc("Beli je na potezu") : Loc("Crni je na potezu")
        }
        return viewModel.gameState.currentTurn == viewModel.playerColor ? Loc("Ti si na potezu") : Loc("Računar razmišlja")
    }

    /// „Poslednji potez: La7" — za poziciju koja je na tabli; prazno na početnoj.
    private var lastMoveText: String {
        let index = viewModel.currentReviewMoveIndex
        let notations = viewModel.gameState.moveNotations
        guard index > 0, index <= notations.count else { return "" }
        return LocF("Poslednji potez: %@", LocMove(notations[index - 1]))
    }

    private var showsCheck: Bool {
        guard !viewModel.isReviewing, case .check = viewModel.gameState.status else { return false }
        return true
    }

    /// Naslov ispod table i podaci igrača na dnu: uzete figure, prednost, procena
    /// (kad je eval uključen).
    private func turnHeader(large: Bool) -> some View {
        let color = bottomColor
        return DSTurnHeader(
            title: turnTitle,
            subtitle: lastMoveText,
            inCheck: showsCheck,
            isThinking: viewModel.isThinking && !viewModel.isReviewing,
            large: large,
            color: color,
            capturedPieces: captured(by: color),
            flyingCapture: viewModel.flyingCapture,
            materialAdvantage: materialAdvantage(for: color),
            evaluation: showEvalBar
                ? DSEvaluation.make(score: viewModel.evaluationScore, mateIn: viewModel.evaluationMateIn)
                : nil
        )
    }

    private func headerLabel(for color: PieceColor) -> String {
        if viewModel.gameMode == .localFriend {
            // NE `Loc("Beli")`/`Loc("Crni")`: kljucevi "beli"/"crni" vec postoje,
            // a `STRING_CATALOG_GENERATE_SYMBOLS` im pravi ISTI simbol pa se
            // build ruši na duplikatu. Zato isti obrazac kao birac boje —
            // postojeci kljuc pa `capitalized`. (Ista greska je vec napravljena
            // i ispravljena 2026-06-26.)
            return color.srbAdjective.capitalized
        } else {
            return color == viewModel.playerColor ? Loc("Ti") : Loc("Računar")
        }
    }

    /// Razlika u vrednosti uzetih figura za datog igrača (0 ako je negativna).
    private func materialAdvantage(for color: PieceColor) -> Int {
        let w = viewModel.gameState.capturedByWhite.reduce(0) { $0 + $1.type.materialValue / 100 }
        let b = viewModel.gameState.capturedByBlack.reduce(0) { $0 + $1.type.materialValue / 100 }
        return max(0, color == .white ? w - b : b - w)
    }

    // MARK: - Color Picker Overlay

    @ViewBuilder
    private var colorPickerOverlay: some View {
        if showColorPicker {
            DSDialogCard(onDismiss: closeColorPicker) {
                DSDialogTitle(Loc("Izaberi stranu"))

                HStack(spacing: DS.Space.l) {
                    colorButton(color: .white)
                    colorButton(color: .black)
                }

                Button(Loc("Zatvori"), action: closeColorPicker)
                    .buttonStyle(DSTextButtonStyle())
            }
            .transition(.opacity.combined(with: .scale(scale: 0.95)))
        }
    }

    private func closeColorPicker() {
        withAnimation(.spring(duration: 0.25)) { showColorPicker = false }
    }

    private func handleNewGameSelection(_ selection: PendingSelection) {
        let gameInProgress = !viewModel.isGameOver && !viewModel.gameState.moveHistory.isEmpty
        if gameInProgress {
            pendingSelection = selection
            showNewGameConfirm = true
        } else {
            executeNewGameSelection(selection)
        }
    }

    private func executeNewGameSelection(_ selection: PendingSelection) {
        dismissGameOverOverlay = false
        switch selection {
        case .computer:
            withAnimation(.spring(duration: 0.25)) {
                showColorPicker = true
            }
        case .localFriend:
            viewModel.newGame(gameMode: .localFriend, playerColor: .white)
        case .chessClock:
            showChessClock = true
        case .restart:
            viewModel.newGame(gameMode: viewModel.gameMode, playerColor: viewModel.playerColor)
        }
    }

    private func colorButton(color: PieceColor) -> some View {
        Button {
            dismissGameOverOverlay = false
            withAnimation(.spring(duration: 0.25)) { showColorPicker = false }
            viewModel.newGame(playerColor: color)
        } label: {
            VStack(spacing: DS.Space.s) {
                DSPieceTile(piece: ChessPiece(type: .king, color: color))
                Text(color.srbAdjective.capitalized)
                    .font(.dsBody.weight(.semibold))
                    .foregroundStyle(DS.ink)
            }
            .frame(maxWidth: 120)
            .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(color.srbAdjective.capitalized)
        .accessibilityAddTraits(.isButton)
    }

    // MARK: - Promotion Overlay

    @ViewBuilder
    private var promotionOverlay: some View {
        if viewModel.showPromotion {
            // Birac deli sa ekranom `game` koraka Puta i igrom preko interneta.
            PromotionOverlay(color: viewModel.playerColor) { type in
                viewModel.confirmPromotion(type)
            }
        }
    }

    // MARK: - Game Over Overlay

    /// Kraj partije: ishod kao naslov, primarno „Nova igra", sporedno „Analiziraj
    /// partiju", „Zatvori" kao tekst-dugme (bez njega se završna pozicija ne bi mogla
    /// pogledati). Poruka je rodno neutralna.
    @ViewBuilder
    private var gameOverOverlay: some View {
        if viewModel.isGameOver && !dismissGameOverOverlay {
            DSDialogCard(onDismiss: closeGameOver) {
                DSDialogTitle(viewModel.statusMessage)

                VStack(spacing: DS.Space.s) {
                    Button(Loc("Nova igra")) {
                        withAnimation(.spring(duration: 0.3)) { showColorPicker = true }
                    }
                    .buttonStyle(DSPrimaryButtonStyle())

                    if canAnalyze {
                        Button(Loc("Analiziraj partiju")) {
                            dismissGameOverOverlay = true
                            showAnalysis = true
                        }
                        .buttonStyle(DSSecondaryButtonStyle(onSurface: true))
                    }

                    Button(Loc("Zatvori"), action: closeGameOver)
                        .buttonStyle(DSTextButtonStyle())
                }
            }
            .transition(.opacity)
        }
    }

    private func closeGameOver() {
        withAnimation(.easeInOut(duration: 0.25)) { dismissGameOverOverlay = true }
    }
}

// MARK: - Thinking Indicator

struct ThinkingIndicator: View {
    let isActive: Bool
    @State private var animating = false

    var body: some View {
        HStack(spacing: 3) {
            ForEach(0..<3, id: \.self) { i in
                Circle()
                    .fill(DS.inkMuted)
                    .frame(width: 5, height: 5)
                    .scaleEffect(animating ? 1.0 : 0.4)
                    .animation(
                        isActive
                            ? .easeInOut(duration: 0.5).repeatForever().delay(Double(i) * 0.15)
                            : .default,
                        value: animating
                    )
            }
        }
        .onAppear { if isActive { animating = true } }
        .onChange(of: isActive) { _, newVal in animating = newVal }
    }
}

#Preview {
    GameView(viewModel: GameViewModel())
}
