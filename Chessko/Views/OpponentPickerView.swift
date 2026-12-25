import SwiftUI

// MARK: - Izbor protivnika
//
// Jedan list za sve partije protiv telefona: šest likova (`HumanOpponent`), računar po
// nivoima, strana i „Igraj". Android: `ui/OpponentPickerView.kt`, isti redosled i tekst.

struct OpponentPickerView: View {
    let viewModel: GameViewModel
    /// Pita pre nego što prekine partiju u toku.
    let gameInProgress: Bool
    let onStart: () -> Void

    @State private var opponent: HumanOpponent?
    @State private var difficulty: GameDifficulty
    @State private var level: StockfishLevel
    /// `nil` = nasumična strana.
    @State private var side: PieceColor?
    @State private var confirming = false
    @Environment(\.dismiss) private var dismiss

    init(viewModel: GameViewModel, gameInProgress: Bool, onStart: @escaping () -> Void) {
        self.viewModel = viewModel
        self.gameInProgress = gameInProgress
        self.onStart = onStart
        _opponent = State(initialValue: viewModel.opponent)
        _difficulty = State(initialValue: viewModel.difficulty)
        _level = State(initialValue: viewModel.stockfishLevel)
        _side = State(initialValue: viewModel.gameMode == .vsComputer ? viewModel.playerColor : .white)
    }

    var body: some View {
        VStack(spacing: 0) {
            DSTitleBar(title: Loc("Izaberi protivnika"), onClose: { dismiss() })
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    Text(Loc("Igraju kao ljudi: razmišljaju i greše u skladu sa svojim rejtingom."))
                        .font(.dsBody)
                        .foregroundStyle(DS.inkMuted)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.bottom, DS.Space.s)
                    ForEach(HumanOpponent.allCases) { person in
                        row(isSelected: opponent == person, title: person.name,
                            detail: person.ratingText + " · " + person.about) {
                            OpponentAvatar(piece: person.piece)
                        } action: { opponent = person }
                    }

                    Text(verbatim: HumanOpponent.computerName)
                        .font(.dsSection)
                        .foregroundStyle(DS.ink)
                        .accessibilityAddTraits(.isHeader)
                        .padding(.top, DS.Space.xl)
                        .padding(.bottom, DS.Space.xs)
                    ForEach(GameDifficulty.allCases, id: \.self) { item in
                        row(isSelected: opponent == nil && difficulty == item, title: nil,
                            detail: item.title) { EmptyView() } action: {
                            opponent = nil
                            difficulty = item
                        }
                    }
                    if opponent == nil && difficulty == .stockfish {
                        Picker(Loc("Stockfish nivo"), selection: $level) {
                            ForEach(StockfishLevel.allCases, id: \.self) { Text($0.label).tag($0) }
                        }
                        .pickerStyle(.menu)
                        .tint(DS.accent)
                        .frame(minHeight: 44)
                    }
                }
                .padding(.horizontal, 20)
                .padding(.bottom, DS.Space.l)
                .frame(maxWidth: 560)
                .frame(maxWidth: .infinity)
            }
            footer
        }
        .background(DS.ground.ignoresSafeArea())
        .presentationSizing(.page)
        .alert(Loc("Napustiti partiju?"), isPresented: $confirming) {
            Button(Loc("Napusti"), role: .destructive, action: start)
            Button(Loc("Nastavi"), role: .cancel) {}
        } message: {
            Text(Loc("Partija je u toku. Sigurno želiš da počneš iznova?"))
        }
    }

    private func row<Leading: View>(isSelected: Bool, title: String?, detail: String,
                                    @ViewBuilder leading: () -> Leading,
                                    action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 13) {
                leading()
                VStack(alignment: .leading, spacing: 2) {
                    if let title {
                        Text(title).font(.dsSection).foregroundStyle(DS.ink)
                    }
                    Text(detail)
                        .font(title == nil ? .dsBody : .dsFootnote)
                        .foregroundStyle(title == nil ? DS.ink : DS.inkMuted)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                if isSelected {
                    DSIcon("kvacica", size: 22).foregroundStyle(DS.accent)
                }
            }
            .padding(.vertical, title == nil ? 6 : 10)
            .frame(minHeight: title == nil ? 48 : 64)
            .overlay(alignment: .bottom) { DS.line.frame(height: 1) }
            .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(isSelected ? [.isButton, .isSelected] : .isButton)
    }

    private var footer: some View {
        HStack(spacing: DS.Space.m) {
            HStack(spacing: DS.Space.s) {
                sideButton(.white)
                sideButton(nil)
                sideButton(.black)
            }
            Button(Loc("Igraj")) {
                if gameInProgress { confirming = true } else { start() }
            }
            .buttonStyle(DSPrimaryButtonStyle())
        }
        .padding(.horizontal, 20)
        .padding(.vertical, DS.Space.m)
        .frame(maxWidth: 560)
        .frame(maxWidth: .infinity)
        .overlay(alignment: .top) { DS.line.frame(height: 1) }
    }

    private func sideButton(_ color: PieceColor?) -> some View {
        Button { side = color } label: {
            Group {
                if let color {
                    OpponentAvatar(piece: .king, color: color, size: 48)
                } else {
                    DSIcon("nasumicno")
                        .foregroundStyle(DS.ink)
                        .frame(width: 48, height: 48)
                        .background(Circle().fill(DS.fill))
                }
            }
                .overlay(Circle().strokeBorder(side == color ? DS.accent : .clear, lineWidth: 3))
                .contentShape(Circle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Loc("Izaberi stranu") + ", " + (color?.srbAdjective ?? Loc("Nasumično")))
        .accessibilityAddTraits(side == color ? [.isButton, .isSelected] : .isButton)
    }

    private func start() {
        viewModel.setOpponent(opponent)
        if opponent == nil {
            viewModel.setDifficulty(difficulty)
            viewModel.setStockfishLevel(level)
        }
        viewModel.newGame(playerColor: side ?? (Bool.random() ? .white : .black))
        onStart()
        dismiss()
    }
}

/// Lik je figura u krugu boje tamnog polja izabrane table, kao na Putu.
struct OpponentAvatar: View {
    let piece: PieceType
    var color: PieceColor = .white
    var size: CGFloat = 44

    static var square: Color {
        (BoardTheme(rawValue: UserDefaults.standard.string(forKey: "boardTheme") ?? "") ?? .classic).darkSquareColor
    }

    var body: some View {
        PieceImageView(piece: ChessPiece(type: piece, color: color))
            .padding(size * 0.13)
            .frame(width: size, height: size)
            .background(Circle().fill(Self.square))
            .accessibilityHidden(true)
    }
}

// MARK: - Tekstovi likova

@MainActor extension HumanOpponent {
    var name: String {
        switch self {
        case .mila: return Loc("Mila")
        case .stojan: return Loc("Stojan")
        case .vera: return Loc("Vera")
        case .luka: return Loc("Luka")
        case .nina: return Loc("Nina")
        case .viktor: return Loc("Viktor")
        }
    }

    var ratingText: String { LocF("oko %@", String(rating)) }

    var about: String {
        switch self {
        case .mila: return Loc("Tek uči i često previdi figuru")
        case .stojan: return Loc("Voli napad, ponekad prenagli")
        case .vera: return Loc("Rano rokira i čvrsto se brani")
        case .luka: return Loc("Voli otvorene partije")
        case .nina: return Loc("Strpljiva, retko greši")
        case .viktor: return Loc("Napada i kažnjava greške")
        }
    }
}
