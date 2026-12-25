import SwiftUI
import Network

// MARK: - Igra preko interneta (celoekranski prikaz)
//
// Jedan prikaz za ceo tok: lobi (`OnlineLobbyView`) dok nema partije, tabla dok
// traje, rezultat posle kraja. Otvaranje poziva `open()`, zatvaranje `close()`.
// Mašina i veza žive u `OnlineViewModel`; ovde se samo crta. Ovaj ekran je
// jedino mesto (uz `ContentView` kad postoji sačuvana partija) koje sme da
// dodirne `OnlineViewModel.shared`.

/// Prati da li uređaj uopšte ima mrežu (sistemski `Network`, bez zavisnosti).
@Observable
@MainActor
final class NetworkReachability {
    private(set) var isOnline = true
    @ObservationIgnored private let monitor = NWPathMonitor()

    init() {
        monitor.pathUpdateHandler = { [weak self] path in
            let ok = path.status == .satisfied
            Task { @MainActor in self?.isOnline = ok }
        }
        monitor.start(queue: DispatchQueue(label: "chessko.online.path"))
    }

    deinit { monitor.cancel() }
}

struct OnlineGameView: View {
    private var vm: OnlineViewModel { .shared }

    @State private var reachability: NetworkReachability?
    @State private var showCloseConfirm = false
    /// Varijanta potvrde zatvaranja, zamrznuta pri otvaranju dijaloga.
    @State private var closeConfirm: OnlineCloseConfirm = .gameWaits
    @State private var showResignConfirm = false
    @State private var showAnalysis = false

    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.verticalSizeClass) private var vSize
    @Environment(\.dynamicTypeSize) private var typeSize

    /// Izmerene visine reda protivnika i akcija (veći tekst).
    @State private var opponentHeight: CGFloat = 0
    @State private var playerHeight: CGFloat = 0
    /// Dugmad na kraju partije (Nova partija; Analiziraj i Zatvori).
    @State private var endHeight: CGFloat = 2 * 48 + DS.Space.s
    @State private var actionsHeight: CGFloat = 0
    /// Red igrača ima stalnu najmanju visinu: „Na potezu" dolazi i odlazi, tabla stoji.
    @ScaledMetric(relativeTo: .title3) private var rowHeight = BoardSizing.OnlineChrome.rowHeight
    /// Traka stanja: poruke o vezi i ponuda remija ne pomeraju ništa ispod.
    @ScaledMetric(relativeTo: .subheadline) private var statusHeight = BoardSizing.OnlineChrome.statusHeight
    /// Visina gornjeg dela panela u pejzažu.
    @State private var panelTopHeight: CGFloat = 0

    private var isTablet: Bool { hSize == .regular && vSize == .regular }
    private var hasNetwork: Bool { reachability?.isOnline ?? true }

    private var game: GameViewModel { vm.game }

    /// Tabla je na ekranu (partija traje, ili je završena, ili se nastavlja
    /// sačuvana dok se veza ne uspostavi).
    private var showsBoard: Bool {
        switch vm.state {
        case .playing, .ended: return true
        case .idle, .connecting: return vm.hasActiveGame
        default: return false
        }
    }

    private var isPlaying: Bool {
        if case .playing = vm.state { return true }
        return false
    }

    // MARK: Telo

    var body: some View {
        ZStack {
            AppBackgroundView()
            if showsBoard {
                gameContent
            } else {
                VStack(spacing: 0) {
                    titleBar()
                    OnlineLobbyView(vm: vm, hasNetwork: hasNetwork)
                }
            }
        }
        .overlay(promotionOverlay)
        // Zatvaranje usred partije: ista potvrda kao „Predaj" (spec § 5).
        // Predaja se nudi samo dok je veza živa; inače bi `resign` bio tihi
        // no-op a ekran bi se zatvorio. Bez veze partija čeka (sačuvana je i
        // otvara se pri sledećem pokretanju; prijatelj vidi „izgubio vezu").
        // Varijanta je zamrznuta pri otvaranju: veza koja se vrati dok je
        // dijalog otvoren ne sme pretvoriti „Zatvori" u „Predaj" pod prstom.
        // U partiji na vreme „Partija će te čekati." nije tačno: sat i dalje teče.
        .alert(closeConfirmTitle,
               isPresented: $showCloseConfirm) {
            if closeConfirm == .resign {
                Button(Loc("Predaj"), role: .destructive) {
                    // Veza je u međuvremenu pala: bez predaje, partija čeka.
                    if closeConfirm.resignsOnConfirm(canActNow: game.onlineCanMove) { vm.resign() }
                    closeNow()
                }
            } else {
                Button(Loc("Zatvori")) { closeNow() }
            }
            Button(Loc("Nastavi"), role: .cancel) {}
        }
        .alert(Loc("Predati partiju?"), isPresented: $showResignConfirm) {
            Button(Loc("Predaj"), role: .destructive) { vm.resign() }
            Button(Loc("Nastavi"), role: .cancel) {}
        }
        .sheet(isPresented: $showAnalysis) {
            AnalysisView(viewModel: game, opensBoard: false)
        }
        .onAppear {
            if reachability == nil { reachability = NetworkReachability() }
            vm.open()
        }
        .onChange(of: scenePhase) { _, phase in vm.scenePhaseChanged(phase) }
        .task(id: vm.notice) {
            guard vm.notice != nil, showsBoard else { return }
            try? await Task.sleep(for: .seconds(4))
            if !Task.isCancelled { vm.notice = nil }
        }
    }

    private var closeConfirmTitle: String {
        switch closeConfirm {
        case .resign: return Loc("Predati partiju?")
        case .gameWaits: return Loc("Partija će te čekati.")
        case .clockRuns: return Loc("Sat i dalje teče.")
        }
    }

    private func requestClose() {
        if isPlaying {
            closeConfirm = OnlineCloseConfirm(canAct: game.onlineCanMove, timed: vm.isTimedGame)
            showCloseConfirm = true
        } else {
            closeNow()
        }
    }

    private func closeNow() {
        vm.close()
        dismiss()
    }

    // MARK: Partija

    private func titleBar(height: CGFloat = 48, topPadding: CGFloat = DS.Space.s) -> some View {
        DSTitleBar(title: Loc("Igraj preko interneta"), onClose: { requestClose() },
                   height: height, topPadding: topPadding)
    }

    private var gameContent: some View {
        GeometryReader { geo in
            if geo.size.width > geo.size.height {
                landscapeLayout(size: geo.size)
            } else {
                portraitLayout(size: geo.size)
            }
        }
    }

    /// Isti raspored kao Igra: traka, protivnik, tabla, ti, stanje, potezi, akcije.
    private func portraitLayout(size: CGSize) -> some View {
        let measured = 2 * max(rowHeight, opponentHeight) + statusHeight
            + BoardSizing.OnlineChrome.ribbonHeight + actionsHeight
        let layout = BoardSizing.portrait(
            width: size.width, height: size.height, isTablet: isTablet,
            regular: BoardSizing.OnlineChrome.regular, tight: .tight,
            measuredBlocks: measured, enlargedText: typeSize > .large)
        let chrome = layout.chrome
        // Kraj na kratkom telefonu: red poteza ustupa mesto dugmadima, tabla ostaje.
        let showsEndRibbon = BoardSizing.onlineEndShowsRibbon(
            height: size.height, side: layout.side, chrome: chrome,
            rows: max(rowHeight, opponentHeight) + max(rowHeight, playerHeight),
            buttons: endHeight)
        let columnWidth = isTablet ? layout.side : size.width
        let margin: CGFloat = isTablet ? 0 : 20

        return VStack(spacing: 0) {
            titleBar(height: chrome.bar - 4, topPadding: 4)
                .frame(maxWidth: isTablet ? max(columnWidth, 480) : .infinity)

            ScrollView {
                VStack(spacing: 0) {
                    opponentRow
                        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { opponentHeight = $0 }
                        .padding(.top, chrome.opponentTop)
                        .padding(.bottom, chrome.opponentBottom)
                        .padding(.horizontal, margin)

                    board(side: layout.side)
                        .environment(\.boardIsFullBleed, true)

                    playerRow
                        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { playerHeight = $0 }
                        .padding(.top, chrome.playerTop)
                        .padding(.bottom, chrome.playerBottom)
                        .padding(.horizontal, margin)

                    if case .ended = vm.state {
                        if showsEndRibbon { ribbon }
                        endedArea
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { endHeight = $0 }
                            .padding(.top, BoardSizing.onlineEndTop)
                            .padding(.bottom, chrome.actionsBottom)
                            .padding(.horizontal, isTablet ? 0 : DS.Space.l)
                    } else {
                        // Traka stanja i red poteza su jedan prostor stalne visine; ponuda
                        // remija ga zauzme ceo, pa ni tabla ni akcije ne skaču.
                        if showsDrawOffer {
                            statusArea
                                .frame(maxWidth: .infinity, minHeight: statusHeight + BoardSizing.OnlineChrome.ribbonHeight)
                                .padding(.horizontal, margin)
                        } else {
                            statusArea
                                .frame(maxWidth: .infinity, minHeight: statusHeight)
                                .padding(.horizontal, margin)
                            ribbon
                        }
                        actions
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { actionsHeight = $0 }
                            .padding(.top, chrome.actionsTop)
                            .padding(.bottom, chrome.actionsBottom)
                            .padding(.horizontal, isTablet ? 0 : DS.Space.l)
                    }
                }
                .frame(maxWidth: columnWidth)
                .frame(maxWidth: .infinity)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .frame(width: size.width, height: size.height, alignment: .top)
    }

    /// Tabla levo, panel desno sa celom listom poteza (spec, ekran 10).
    private func landscapeLayout(size: CGSize) -> some View {
        let side = BoardSizing.boardSide(width: size.width, height: size.height,
                                         isTablet: isTablet, isLandscape: true,
                                         phoneHeightReserve: DS.Space.s * 2)
        let gap = isTablet ? 28 : DS.Space.l
        let panelWidth = max(0, min(BoardSizing.tabletPanelWidth, size.width - side - gap * 3))
        let ended: Bool = { if case .ended = vm.state { return true } else { return false } }()

        return HStack(alignment: .top, spacing: gap) {
            board(side: side)
                .environment(\.boardIsFullBleed, true)

            VStack(spacing: 0) {
                DSTitleBar(title: Loc("Igraj preko interneta"), onClose: { requestClose() },
                           height: 44, topPadding: 0)
                    .padding(.horizontal, -18)

                GeometryReader { area in
                    ScrollView {
                        VStack(spacing: 0) {
                            VStack(spacing: DS.Space.s) {
                                opponentRow
                                playerRow
                                if ended {
                                    endedArea
                                } else {
                                    statusArea
                                        .frame(maxWidth: .infinity, minHeight: statusHeight)
                                }
                            }
                            .padding(.bottom, DS.Space.s)
                            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { panelTopHeight = $0 }

                            MoveHistoryView(notations: game.gameState.moveNotations)
                            .frame(height: max(MoveHistoryView.rowHeight * 2, area.size.height - panelTopHeight))
                        }
                    }
                    .scrollBounceBehavior(.basedOnSize)
                }

                if !ended {
                    actions
                        .padding(.top, DS.Space.s)
                }
            }
            .frame(width: panelWidth, height: side)
        }
        .padding(.vertical, isTablet ? DS.Space.xl : DS.Space.s)
        .frame(width: size.width, height: size.height, alignment: .top)
    }

    /// Ponuda remija je na ekranu (veza živa i protivnik tu — inače prednost ima poruka o vezi).
    private var showsDrawOffer: Bool {
        guard case .playing(_, let link, let away, let drawByOpp, _, _) = vm.state else { return false }
        return drawByOpp && !vm.updateRequired && connectionText(link: link, away: away) == nil
    }

    private var ribbon: some View {
        MoveRibbon(notations: game.gameState.moveNotations)
    }

    private var interactive: Bool {
        game.onlineCanMove && game.onlineResult == nil && !game.isGameOver
    }

    private func board(side: CGFloat) -> some View {
        BoardView(
            board:            game.gameState.board,
            isFlipped:        game.isFlipped,
            selectedPosition: game.selectedPosition,
            legalMoves:       game.legalMovesForSelected,
            lastMove:         game.lastMove,
            animatingPiece:   game.animatingPiece,
            flyingCapture:    game.flyingCapture,
            playerColor:      game.activePlayerColor,
            isPlayerTurn:     game.isPlayerTurn,
            gameStatus:       game.gameState.status,
            onTap:            { game.tap(position: $0) }
        )
        .frame(width: side, height: side)
        .opacity(interactive || game.isGameOver ? 1 : 0.6)
        .allowsHitTesting(interactive)
    }

    // MARK: Kartice

    private var friendColor: PieceColor { game.playerColor == .white ? .black : .white }

    private func isActive(_ color: PieceColor) -> Bool {
        game.gameState.currentTurn == color && !game.isGameOver && game.onlineResult == nil
    }

    private func isInCheck(_ color: PieceColor) -> Bool {
        if case .check(let c) = game.gameState.status { return c == color }
        return false
    }

    private func captured(by color: PieceColor) -> [ChessPiece] {
        color == .white ? game.gameState.capturedByWhite : game.gameState.capturedByBlack
    }

    private func materialAdvantage(for color: PieceColor) -> Int {
        let w = game.gameState.capturedByWhite.reduce(0) { $0 + $1.type.materialValue / 100 }
        let b = game.gameState.capturedByBlack.reduce(0) { $0 + $1.type.materialValue / 100 }
        return max(0, color == .white ? w - b : b - w)
    }

    /// Sat za karticu; osvežava se `TimelineView`-om samo u partiji na vreme. `TimelineView`
    /// je samo okidač za ponovno crtanje — vreme se čita iz monotonog izvora u VM-u, ne iz
    /// `timeline.date` (zidni sat), da ručna promena sata ne pomeri prikaz.
    private func clockInfo(_ color: PieceColor) -> (text: String, isLow: Bool)? {
        guard let ms = vm.displayedMs(for: color) else { return nil }
        return (OnlineViewModel.clockText(ms: ms), ms < 10_000)
    }

    private func row(color: PieceColor, name: String, status: PlayerCardStatus?) -> some View {
        TimelineView(.periodic(from: .now, by: vm.isTimedGame ? 0.1 : 3600)) { _ in
            DSPlayerRow(
                color: color,
                name: name,
                status: status,
                isActive: isActive(color),
                materialAdvantage: materialAdvantage(for: color),
                capturedPieces: captured(by: color),
                flyingCapture: game.flyingCapture,
                clock: clockInfo(color)
            )
        }
        .frame(minHeight: rowHeight)
    }

    private var opponentRow: some View {
        let color = friendColor
        return row(color: color, name: Loc("Prijatelj"),
                   status: isActive(color) ? .toMove(inCheck: isInCheck(color)) : nil)
    }

    private var playerRow: some View {
        let color = game.playerColor
        let status: PlayerCardStatus? = {
            if let text = resultText { return .result(text) }
            guard isActive(color) else { return nil }
            return .toMove(inCheck: isInCheck(color))
        }()
        return row(color: color, name: Loc("Ti"), status: status)
    }

    /// Rezultat posle kraja; do tada `nil`.
    private var resultText: String? {
        guard case .ended(let result) = vm.state else { return nil }
        switch result {
        case .iResigned, .opponentResigned, .board: return game.statusMessage
        case .drawAgreed: return Loc("Remi – dogovor.")
        case .aborted: return Loc("Partija je prekinuta.")
        case .firstMoveExpired: return Loc("Partija je prekinuta jer prvi potez nije odigran.")
        case .iFlagged: return Loc("Isteklo ti je vreme.")
        case .opponentFlagged: return Loc("Prijatelju je isteklo vreme.")
        }
    }

    // MARK: Traka stanja

    @ViewBuilder
    private var statusArea: some View {
        switch vm.state {
        case .ended:
            EmptyView() // kraj partije crta `endedArea`
        case .playing where vm.updateRequired:
            statusLine(Loc("Za igru preko interneta potrebna je novija verzija aplikacije."), showsProgress: false)
        case .playing(_, let link, let away, let drawByOpp, _, _):
            VStack(spacing: 6) {
                firstMoveLine
                if let text = connectionText(link: link, away: away) {
                    statusLine(text, showsProgress: true)
                } else if drawByOpp {
                    drawOfferBox
                } else if let notice = vm.notice {
                    statusLine(OnlineNoticeText.text(for: notice), showsProgress: false)
                } else {
                    Text(game.statusMessage)
                        .font(.dsSection)
                        .foregroundStyle(DS.ink)
                        .lineLimit(1)
                        .minimumScaleFactor(0.6)
                        .accessibilityAddTraits(.isHeader)
                }
            }
        default:
            // Sačuvana partija, veza se još uspostavlja (ili server traži noviju verziju).
            if vm.updateRequired {
                statusLine(Loc("Za igru preko interneta potrebna je novija verzija aplikacije."), showsProgress: false)
            } else {
                statusLine(hasNetwork ? Loc("Povezujem…") : Loc("Nema veze sa internetom."),
                           showsProgress: hasNetwork)
            }
        }
    }

    private var showsFirstMove: Bool {
        vm.isTimedGame && game.gameState.currentTurn == game.playerColor && vm.firstMoveMsLeft() != nil
    }

    /// „Odigraj prvi potez: 0:25“ — samo igraču na potezu dok važi rok za prvi potez.
    @ViewBuilder
    private var firstMoveLine: some View {
        if vm.isTimedGame, game.gameState.currentTurn == game.playerColor {
            TimelineView(.periodic(from: .now, by: 0.1)) { _ in
                // `TimelineView` samo okida crtanje; vreme je monotono (VM).
                if let ms = vm.firstMoveMsLeft() {
                    Text(LocF("Odigraj prvi potez: %@", OnlineViewModel.clockText(ms: ms)))
                        .font(.dsBody.weight(.semibold))
                        .foregroundStyle(ms < 10_000 ? DS.danger : DS.ink)
                        .monospacedDigit()
                        .lineLimit(1)
                        .minimumScaleFactor(0.6)
                        .frame(maxWidth: .infinity)
                }
            }
        }
    }

    private func connectionText(link: OnlineLink, away: Bool) -> String? {
        if link == .reconnecting {
            return hasNetwork ? Loc("Ponovo se povezujem…") : Loc("Nema veze sa internetom.")
        }
        if away { return Loc("Prijatelj je izgubio vezu, čekam…") }
        return nil
    }

    private func statusLine(_ text: String, showsProgress: Bool) -> some View {
        HStack(spacing: DS.Space.s) {
            if showsProgress { ProgressView() }
            Text(text)
                .font(.dsBody)
                .foregroundStyle(DS.inkMuted)
                .multilineTextAlignment(.center)
                // Uz red za prvi potez samo jedan red, da akcije ostanu na ekranu.
                .lineLimit(showsFirstMove ? 1 : 2)
                .minimumScaleFactor(0.6)
        }
        .frame(maxWidth: .infinity)
    }

    private var drawOfferBox: some View {
        VStack(spacing: 6) {
            Text(Loc("Prijatelj nudi remi."))
                .font(.dsBody.weight(.semibold))
                .foregroundStyle(DS.ink)
            HStack(spacing: DS.Space.s) {
                Button(Loc("Prihvati")) { vm.answerDraw(true) }
                    .buttonStyle(DSPrimaryButtonStyle())
                Button(Loc("Odbij")) { vm.answerDraw(false) }
                    .buttonStyle(DSSecondaryButtonStyle())
            }
        }
        .frame(maxWidth: 480)
    }

    private var endedArea: some View {
        VStack(spacing: DS.Space.s) {
            Button(Loc("Nova partija")) { vm.backToLobby() }
                .buttonStyle(DSPrimaryButtonStyle())
            HStack(spacing: DS.Space.s) {
                if !game.gameState.moveNotations.isEmpty {
                    Button(Loc("Analiziraj partiju")) { showAnalysis = true }
                        .buttonStyle(DSSecondaryButtonStyle())
                }
                Button(Loc("Zatvori")) { closeNow() }
                    .buttonStyle(DSSecondaryButtonStyle())
            }
            .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: 480)
    }

    // MARK: Akcije

    @ViewBuilder
    private var actions: some View {
        if case .playing(_, _, _, let drawByOpp, let drawByMe, _) = vm.state {
            let canAct = game.onlineCanMove
            let drawEnabled = canAct && !drawByMe && !drawByOpp
            HStack(alignment: .top, spacing: 0) {
                Button { showResignConfirm = true } label: {
                    DSActionLabel(icon: "predaj", title: Loc("Predaj"))
                }
                .buttonStyle(DSPressableButtonStyle())
                .disabled(!canAct)
                .opacity(canAct ? 1 : 0.38)

                Button { vm.offerDraw() } label: {
                    DSActionLabel(icon: "remi", title: Loc("Ponudi remi"))
                }
                .buttonStyle(DSPressableButtonStyle())
                .disabled(!drawEnabled)
                .opacity(drawEnabled ? 1 : 0.38)
            }
        }
    }

    // MARK: Promocija

    @ViewBuilder
    private var promotionOverlay: some View {
        if game.showPromotion {
            PromotionOverlay(color: game.playerColor) { type in
                game.confirmPromotion(type)
            }
        }
    }
}
