import SwiftUI

// MARK: - Jedna poznata partija
//
// Isti raspored od priče do pregleda: naslov, tabla, tekst, dugmad na dnu. Tabla se ne pomera
// između faza. Android: `ui/GreatGameView.kt`.

struct GreatGameView: View {
    /// Korak Puta koji ova partija zavrsava; `nil` kad je otvorena iz galerije.
    var stepId: String? = nil
    let onOpen: (GreatGame) -> Void
    let onClose: () -> Void

    @State private var viewModel: GreatGameViewModel
    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.verticalSizeClass) private var vSize

    init(game: GreatGame, text: GreatGameText, stepId: String? = nil,
         onOpen: @escaping (GreatGame) -> Void = { _ in }, onClose: @escaping () -> Void) {
        self.stepId = stepId
        self.onOpen = onOpen
        self.onClose = onClose
        _viewModel = State(initialValue: GreatGameViewModel(game: game, text: text))
    }

    private var isTablet: Bool { hSize == .regular && vSize == .regular }
    private var text: GreatGameText { viewModel.text }

    var body: some View {
        VStack(spacing: 0) {
            DSTitleBar(title: viewModel.phase == .intro ? Loc("Poznate partije") : text.title, onClose: onClose)
            GeometryReader { geo in
                if geo.size.width > geo.size.height { landscape(geo.size) } else { portrait(geo.size) }
            }
        }
        .background(DS.ground.ignoresSafeArea())
        .onDisappear { viewModel.close() }
        .onChange(of: viewModel.phase) {
            if let stepId, viewModel.phase == .finished { ProgressStore.shared.completeStep(stepId) }
            if let line = status?.text { AccessibilityNotification.Announcement(line).post() }
        }
    }

    // MARK: - Raspored

    private func portrait(_ size: CGSize) -> some View {
        // Iznad table naslov, ispod tekst u nekoliko redova i dugmad; ostatak uzima tabla.
        let fit = max(200, min(size.width, isTablet ? BoardSizing.tabletMaxSide : BoardSizing.phoneMaxSide, size.height - (isTablet ? 330 : 296)))
        // Tabla kojoj do pune sirine fali malo ide do ivica, a tekst se po potrebi skroluje.
        let side = !isTablet && size.width - fit < 40 ? size.width : fit
        let inset: CGFloat = side >= size.width || !isTablet ? 20 : 0
        return VStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    heading.padding(.horizontal, inset)
                    board(side: side)
                        .environment(\.boardIsFullBleed, side >= size.width)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                    message.padding(.horizontal, inset)
                    if isTablet { actions.padding(.horizontal, inset).padding(.top, DS.Space.xl) }
                }
                .frame(width: isTablet ? side : size.width)
                .frame(maxWidth: .infinity)
                .padding(.bottom, DS.Space.m)
            }
            .scrollBounceBehavior(.basedOnSize)
            // Telefon: dugmad su van skrola, pa se „Počni" vidi i uz dug ili uvećan tekst.
            if !isTablet { actions.padding(.horizontal, inset).padding(.vertical, DS.Space.s) }
        }
    }

    private func landscape(_ size: CGSize) -> some View {
        let side = max(200, min(size.height - DS.Space.l * 2, size.width * 0.6))
        return HStack(alignment: .top, spacing: DS.Space.xl) {
            board(side: side)
            ScrollView {
                VStack(alignment: .leading, spacing: DS.Space.l) {
                    heading
                    message
                    actions
                }
            }
            .scrollBounceBehavior(.basedOnSize)
            .frame(maxWidth: BoardSizing.tabletPanelWidth)
        }
        .padding(DS.Space.l)
        .frame(width: size.width, height: size.height, alignment: .top)
    }

    private func board(side: CGFloat) -> some View {
        BoardView(
            board: viewModel.state.board,
            isFlipped: viewModel.isFlipped,
            selectedPosition: viewModel.selected,
            legalMoves: viewModel.legalMoves,
            lastMove: viewModel.lastMove,
            animatingPiece: viewModel.animatingPiece,
            flyingCapture: nil,
            playerColor: viewModel.game.master,
            isPlayerTurn: viewModel.canMove,
            gameStatus: viewModel.state.status.isCheck ? viewModel.state.status : .playing,
            allowsStyleSwipe: false,
            onTap: { viewModel.tap($0) }
        )
        .frame(width: side, height: side)
        .overlay { if viewModel.phase == .intro { startOverlay } }
    }

    /// Pre početka tabla je korica: zatamnjena, sa dugmetom. Dodir bilo gde na njoj pokreće partiju.
    private var startOverlay: some View {
        Button { viewModel.begin() } label: {
            ZStack {
                Color.black.opacity(0.4)
                DSIcon("pusti", size: 34)
                    .foregroundStyle(DS.onAccent)
                    .frame(width: 76, height: 76)
                    .background(DS.accent, in: Circle())
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityHidden(true) // isto radi i dugme „Počni"
    }

    // MARK: - Naslov

    private var heading: some View {
        VStack(alignment: .leading, spacing: 8) {
            switch viewModel.phase {
            case .intro, .review:
                title(viewModel.phase == .intro ? text.title : "\(text.white) – \(text.black)",
                      font: viewModel.phase == .intro ? .dsScreen : .dsTitle)
                Text(verbatim: viewModel.phase == .intro
                     ? "\(text.white) – \(text.black) · \(text.place), \(viewModel.game.year)"
                     : "\(text.place), \(viewModel.game.year)")
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                    .fixedSize(horizontal: false, vertical: true)
            case .finished:
                progress
                title(LocF("Pogođeno iz prve: %lld od %lld", viewModel.hits, viewModel.total), font: .dsTitle)
            case .playing:
                progress
                title(Loc("Gledaj partiju"), font: .dsTitle)
            default:
                progress
                title(LocF("Šta bi odigrao %@?", text.master), font: .dsTitle)
            }
        }
        .frame(maxWidth: .infinity, minHeight: 66, alignment: .bottomLeading)
        .animation(.easeInOut(duration: 0.2), value: viewModel.phase)
    }

    private func title(_ string: String, font: Font) -> some View {
        Text(string)
            .font(font)
            .foregroundStyle(DS.ink)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isHeader)
    }

    /// Jedna crtica po pitanju: zelena iz prve, zlatna uz pomoć, plava tekuća.
    private var progress: some View {
        HStack(spacing: 5) {
            ForEach(0..<viewModel.total, id: \.self) { i in
                Capsule()
                    .fill(i < viewModel.marks.count
                          ? (viewModel.marks[i] == .hit ? DS.success : DS.warning)
                          : i == viewModel.index ? DS.accent : DS.line)
                    .frame(height: 4)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(LocF("Pitanje %lld od %lld", min(viewModel.index + 1, viewModel.total), viewModel.total))
    }

    // MARK: - Tekst ispod table

    private var side: String {
        viewModel.isFlipped ? Loc("Igraš crnim figurama.") : Loc("Igraš belim figurama.")
    }

    private var status: (text: String, tone: DSInstructionTone)? {
        switch viewModel.phase {
        case .intro:
            return (side + " " + Loc("Partija se igra sama. Kad tabla stane, odigraj potez umesto majstora."), .hint)
        case .asking:
            return (viewModel.hinted ? Loc("Igra označena figura.") : Loc("Ti si na potezu"), .hint)
        case .wrong: return (Loc("Pogrešno. Pokušaj ponovo."), .wrong)
        case .solved:
            return viewModel.foundAlternative
                ? (LocF("I to je dobar potez. U partiji je odigrano %@.", LocMove(viewModel.notation)), .solved)
                : (LocF("Tačno: %@.", LocMove(viewModel.notation)), .solved)
        case .shown: return (LocF("U partiji je odigrano %@.", LocMove(viewModel.notation)), .hint)
        default: return nil
        }
    }

    private var message: some View {
        VStack(alignment: .leading, spacing: 6) {
            if let status {
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    if let icon = status.tone.icon {
                        DSIcon(icon, size: 16).foregroundStyle(status.tone.iconColor)
                            .alignmentGuide(.firstTextBaseline) { $0[.bottom] - 3 }
                    }
                    Text(status.text)
                        .font(.appFont(.callout).weight(.semibold))
                        .foregroundStyle(DS.ink)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            if let body = bodyText {
                Text(body)
                    .font(.appFont(.callout))
                    .foregroundStyle(viewModel.phase == .playing || viewModel.phase == .asking ? DS.inkMuted : DS.ink)
                    .monospacedDigit()
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .frame(maxWidth: .infinity, minHeight: 88, alignment: .topLeading)
    }

    private var bodyText: String? {
        switch viewModel.phase {
        case .intro: return text.story
        case .solved, .shown: return viewModel.note
        case .finished: return text.ending
        case .review: return viewModel.reviewNote
        case .playing: return viewModel.moveLabel
        case .asking where !viewModel.hinted:
            return side + (viewModel.moveLabel.map { "\n" + LocF("Poslednji potez: %@", $0) } ?? "")
        default: return nil
        }
    }

    // MARK: - Dugmad

    @ViewBuilder
    private var actions: some View {
        switch viewModel.phase {
        case .intro:
            VStack(spacing: DS.Space.s) {
                primary(Loc("Počni"), "pusti") { viewModel.begin() }
                if stepId == nil && GreatGameLibrary.shared.best[viewModel.game.id] != nil { reviewButton }
            }
        case .playing:
            secondary(Loc("Preskoči"), "desno") { viewModel.skip() }
        case .asking, .checking, .wrong:
            secondary(viewModel.hinted ? Loc("Prikaži potez") : Loc("Pokaži figuru"),
                      viewModel.hinted ? "oko" : "savet") { viewModel.help() }
                .disabled(!viewModel.canMove)
        case .solved, .shown:
            primary(Loc("Dalje"), "desno") { viewModel.next() }
        case .finished:
            VStack(spacing: DS.Space.s) {
                if stepId != nil {
                    primary(Loc("Nazad na Put"), "put", action: onClose)
                } else if let next = GreatGameLibrary.shared.next(after: viewModel.game) {
                    primary(Loc("Sledeća partija"), "desno") { onOpen(next) }
                } else {
                    primary(Loc("Zatvori"), "kvacica", action: onClose)
                }
                reviewButton
            }
        case .review:
            reviewBar
        }
    }

    private var reviewButton: some View {
        secondary(Loc("Pregledaj partiju"), "oko") { viewModel.review() }
    }

    private func primary(_ title: String, _ icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { DSButtonLabel(title: title, icon: icon) }.buttonStyle(DSPrimaryButtonStyle())
    }

    private func secondary(_ title: String, _ icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { DSButtonLabel(title: title, icon: icon) }.buttonStyle(DSSecondaryButtonStyle())
    }

    /// Klizač kroz celu partiju i strelice za potez po potez.
    private var reviewBar: some View {
        VStack(spacing: DS.Space.xs) {
            HStack {
                arrow("levo", Loc("Prethodni"), enabled: viewModel.ply > 0) { viewModel.show(viewModel.ply - 1) }
                Spacer()
                Text(viewModel.moveLabel ?? Loc("Početna pozicija"))
                    .font(.dsSection)
                    .foregroundStyle(DS.ink)
                Spacer()
                arrow("desno", Loc("Sledeći"), enabled: viewModel.ply < viewModel.length) { viewModel.show(viewModel.ply + 1) }
            }
            Slider(value: Binding(get: { Double(viewModel.ply) }, set: { viewModel.show(Int($0.rounded())) }),
                   in: 0...Double(viewModel.length))
                .tint(DS.accent)
                .accessibilityLabel(Loc("Potezi"))
                .accessibilityValue(viewModel.moveLabel ?? Loc("Početna pozicija"))
        }
    }

    private func arrow(_ icon: String, _ label: String, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            DSIcon(icon)
                .foregroundStyle(DS.accent)
                .frame(width: 46, height: 46)
                .background(DS.surface, in: Circle())
                .opacity(enabled ? 1 : 0.38)
        }
        .buttonStyle(DSPressableButtonStyle())
        .disabled(!enabled)
        .accessibilityLabel(label)
    }
}
