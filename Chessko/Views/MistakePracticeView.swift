import SwiftUI

// MARK: - Vežba sopstvenih grešaka
//
// Isti raspored kao zadatak: naslov i red ispod, tabla, dugme. Android:
// `ui/MistakePracticeView.kt`.

struct MistakePracticeView: View {
    let onClose: () -> Void

    @State private var viewModel = MistakePracticeViewModel()
    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.verticalSizeClass) private var vSize

    private var isTablet: Bool { hSize == .regular && vSize == .regular }

    var body: some View {
        VStack(spacing: 0) {
            DSTitleBar(title: Loc("Moje greške"), onClose: onClose)
            if viewModel.phase == .finished {
                finished
            } else {
                GeometryReader { geo in
                    if geo.size.width > geo.size.height { landscape(geo.size) } else { portrait(geo.size) }
                }
            }
        }
        .background(DS.ground.ignoresSafeArea())
        .onAppear { if viewModel.queue.isEmpty { viewModel.begin() } }
        .onDisappear { viewModel.cancel() }
    }

    // MARK: - Raspored

    private func portrait(_ size: CGSize) -> some View {
        // Ispod table moraju da stanu objašnjenje i dugme; ostatak uzima tabla.
        let side = max(200, min(size.width, isTablet ? 640 : BoardSizing.phoneMaxSide, size.height - 230))
        return ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                heading.padding(.horizontal, side >= size.width ? 20 : 0)
                board(side: side)
                    .environment(\.boardIsFullBleed, side >= size.width)
                    .padding(.vertical, DS.Space.l)
                actions.padding(.horizontal, side >= size.width ? 20 : 0)
            }
            .frame(width: side)
            .frame(maxWidth: .infinity)
            .padding(.bottom, DS.Space.l)
        }
        .scrollBounceBehavior(.basedOnSize)
    }

    private func landscape(_ size: CGSize) -> some View {
        let side = max(200, min(size.height - DS.Space.l * 2, size.width * 0.6))
        return HStack(alignment: .top, spacing: DS.Space.xl) {
            board(side: side)
            ScrollView {
                VStack(alignment: .leading, spacing: DS.Space.l) {
                    heading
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
            isFlipped: viewModel.playerColor == .black,
            selectedPosition: viewModel.selected,
            legalMoves: viewModel.legalMoves,
            lastMove: viewModel.lastMove,
            animatingPiece: nil,
            flyingCapture: nil,
            playerColor: viewModel.playerColor,
            isPlayerTurn: viewModel.canMove,
            gameStatus: viewModel.state.status.isCheck ? viewModel.state.status : .playing,
            allowsStyleSwipe: false,
            onTap: { viewModel.tap($0) }
        )
        .frame(width: side, height: side)
    }

    // MARK: - Naslov

    private var heading: some View {
        let played = LocF("U partiji je odigrano %@.", LocMove(viewModel.playedNotation))
        return VStack(alignment: .leading, spacing: 6) {
            Text(LocF("Greška %lld od %lld", viewModel.index + 1, viewModel.queue.count))
                .font(.dsFootnote)
                .foregroundStyle(DS.inkMuted)
                .monospacedDigit()
            Text(Loc("Nađi bolji potez"))
                .font(.dsScreen)
                .foregroundStyle(DS.ink)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                if let icon = status.tone.icon {
                    DSIcon(icon, size: 16).foregroundStyle(status.tone.iconColor)
                }
                Text(status.text ?? played)
                    .font(.appFont(.callout))
                    .foregroundStyle(status.text == nil ? DS.inkMuted : DS.ink)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .frame(maxWidth: .infinity, minHeight: 84, alignment: .topLeading)
        .onChange(of: viewModel.phase) {
            if let text = status.text { AccessibilityNotification.Announcement(text).post() }
        }
    }

    private var status: (text: String?, tone: DSInstructionTone) {
        switch viewModel.phase {
        case .playing, .finished: return (nil, .hint)
        case .checking: return (Loc("Proveravam…"), .hint)
        case .unverified: return (Loc("Provera nije uspela. Pokušaj ponovo."), .hint)
        case .wrong: return (Loc("Pogrešno. Pokušaj ponovo."), .wrong)
        case .solved:
            return viewModel.foundAlternative
                ? (LocF("I to je dobar potez. Motor bi igrao %@.", LocMove(viewModel.betterNotation)), .solved)
                : (LocF("Tačno: %@.", LocMove(viewModel.betterNotation)), .solved)
        case .shown: return (LocF("Bolje: %@", LocMove(viewModel.betterNotation)), .hint)
        }
    }

    // MARK: - Dugmad

    @ViewBuilder
    private var actions: some View {
        switch viewModel.phase {
        case .solved, .shown:
            Button { viewModel.next() } label: { DSButtonLabel(title: Loc("Dalje"), icon: "desno") }
                .buttonStyle(DSPrimaryButtonStyle())
        default:
            Button { viewModel.showSolution() } label: { DSButtonLabel(title: Loc("Prikaži rešenje"), icon: "oko") }
                .buttonStyle(DSSecondaryButtonStyle())
                .disabled(!viewModel.canMove)
        }
    }

    private var finished: some View {
        VStack(spacing: DS.Space.l) {
            Spacer()
            DSIcon("kvacica", size: 40).foregroundStyle(DS.success)
            Text(Loc("Gotovo za danas"))
                .font(.dsScreen)
                .foregroundStyle(DS.ink)
                .multilineTextAlignment(.center)
            Text(LocF("Iz prvog pokušaja: %lld od %lld.", viewModel.correctCount, viewModel.queue.count))
                .font(.dsBody)
                .foregroundStyle(DS.inkMuted)
                .multilineTextAlignment(.center)
            Button(action: onClose) { DSButtonLabel(title: Loc("Zatvori"), icon: "kvacica") }
                .buttonStyle(DSPrimaryButtonStyle())
                .frame(maxWidth: 280)
            Spacer()
        }
        .padding(.horizontal, 20)
        .frame(maxWidth: .infinity)
    }
}
