import SwiftUI

// MARK: - Izbor protivnika
//
// Kartice umesto spiska: šest likova (`HumanOpponent`) i Chessko sa klizačem jačine, pa strana
// i „Igraj". Isti ekran otvaraju kartica protivnika, „Nova igra" i Podešavanja.
// Android: `ui/OpponentPickerView.kt`, isti redosled i tekst.

struct OpponentPickerView: View {
    let viewModel: GameViewModel
    /// Pita pre nego što prekine partiju u toku.
    let gameInProgress: Bool
    let onStart: () -> Void

    @State private var opponent: HumanOpponent?
    @State private var strength: Int
    /// `nil` = nasumična strana.
    @State private var side: PieceColor?
    @State private var confirming = false
    /// Visina prostora za kartice: na većem telefonu kartice rastu da ga popune.
    @State private var areaHeight: CGFloat = 0
    @State private var chesskoHeight: CGFloat = 0
    @Environment(\.dismiss) private var dismiss
    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.dynamicTypeSize) private var typeSize

    init(viewModel: GameViewModel, gameInProgress: Bool, onStart: @escaping () -> Void) {
        self.viewModel = viewModel
        self.gameInProgress = gameInProgress
        self.onStart = onStart
        _opponent = State(initialValue: viewModel.opponent)
        _strength = State(initialValue: ComputerStrength.index(difficulty: viewModel.difficulty,
                                                               level: viewModel.stockfishLevel))
        _side = State(initialValue: viewModel.gameMode == .vsComputer ? viewModel.playerColor : .white)
    }

    private var isWide: Bool { hSize == .regular }
    private var columns: Int { typeSize.isAccessibilitySize ? 1 : isWide ? 3 : 2 }
    private var spacing: CGFloat { isWide ? DS.Space.l : 10 }

    private var cardHeight: CGFloat {
        guard !isWide, columns == 2 else { return isWide ? 168 : 0 }
        let free = areaHeight - chesskoHeight - 3 * spacing - DS.Space.m
        return min(150, max(112, free / 3))
    }

    var body: some View {
        VStack(spacing: 0) {
            DSTitleBar(title: Loc("Izaberi protivnika"), onClose: { dismiss() })
            ScrollView {
                VStack(spacing: spacing) {
                    Grid(horizontalSpacing: spacing, verticalSpacing: spacing) {
                        ForEach(rows, id: \.first) { row in
                            GridRow {
                                ForEach(row) { personCard($0) }
                            }
                        }
                    }
                    chesskoCard
                        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { chesskoHeight = $0 }
                }
                .padding(.horizontal, isWide ? 32 : DS.Space.l)
                .padding(.vertical, DS.Space.s)
            }
            .scrollBounceBehavior(.basedOnSize)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { areaHeight = $0 }
            footer
        }
        .background(DS.ground.ignoresSafeArea())
        .alert(Loc("Napustiti partiju?"), isPresented: $confirming) {
            Button(Loc("Napusti"), role: .destructive) { start() }
            Button(Loc("Nastavi"), role: .cancel) {}
        } message: {
            Text(Loc("Partija je u toku. Sigurno želiš da počneš iznova?"))
        }
        // iPad: list visok koliko sadržaj, bez praznog dna.
        .frame(idealWidth: 760, idealHeight: 730)
        .presentationSizing(.fitted)
    }

    private var rows: [[HumanOpponent]] {
        let all = HumanOpponent.allCases
        return stride(from: 0, to: all.count, by: columns).map { Array(all[$0..<min($0 + columns, all.count)]) }
    }

    private func personCard(_ person: HumanOpponent) -> some View {
        Button { opponent = person } label: {
            VStack(alignment: .leading, spacing: 6) {
                HStack(alignment: .top, spacing: 4) {
                    VStack(alignment: .leading, spacing: 1) {
                        Text(person.name)
                            .font(.dsSection)
                            .foregroundStyle(DS.ink)
                            .lineLimit(1)
                            .minimumScaleFactor(0.7)
                        Text(person.ratingText)
                            .font(.dsFootnote)
                            .monospacedDigit()
                            .foregroundStyle(DS.warning)
                    }
                    Spacer(minLength: 0)
                    CardPiece(person.piece, size: isWide ? 80 : cardHeight > 134 ? 60 : 46)
                }
                Text(person.about)
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 0)
            }
            .multilineTextAlignment(.leading)
            .padding(isWide ? DS.Space.l : 13)
            .frame(maxWidth: .infinity, minHeight: cardHeight, maxHeight: .infinity, alignment: .topLeading)
            .choiceCard(isSelected: opponent == person)
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(opponent == person ? [.isButton, .isSelected] : .isButton)
    }

    /// Klizač i bira jačinu i prebacuje na Chesska.
    private var chesskoCard: some View {
        let current = ComputerStrength.all[strength]
        return VStack(spacing: DS.Space.s) {
            Button { opponent = nil } label: {
                HStack(spacing: DS.Space.m) {
                    ChesskoMark(size: isWide ? 56 : 46)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(verbatim: HumanOpponent.computerName)
                            .font(.dsSection)
                            .foregroundStyle(DS.ink)
                        Text(Loc("Ti biraš jačinu"))
                            .font(.dsFootnote)
                            .foregroundStyle(DS.inkMuted)
                    }
                    Spacer(minLength: DS.Space.s)
                    Text(current.text)
                        .font(.dsBody.weight(.medium))
                        .monospacedDigit()
                        .foregroundStyle(DS.warning)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(DSPressableButtonStyle())
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(opponent == nil ? [.isButton, .isSelected] : .isButton)

            Slider(value: Binding(get: { Double(strength) },
                                  set: { strength = Int($0.rounded()); opponent = nil }),
                   in: 0...Double(ComputerStrength.all.count - 1), step: 1)
                .tint(DS.accent)
                .accessibilityLabel(Loc("Jačina"))
                .accessibilityValue(current.text)
        }
        .padding(isWide ? DS.Space.l : 13)
        .choiceCard(isSelected: opponent == nil)
    }

    private var footer: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(Loc("Igraš kao"))
                .font(.dsFootnote)
                .foregroundStyle(DS.inkMuted)
                .padding(.leading, 2)
                .accessibilityAddTraits(.isHeader)
            HStack(spacing: 0) {
                sideButton(.white)
                sideButton(nil)
                sideButton(.black)
            }
            .padding(3)
            .background(DS.fill, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            Button(Loc("Igraj")) {
                if gameInProgress { confirming = true } else { start() }
            }
            .buttonStyle(DSPrimaryButtonStyle())
            .padding(.top, DS.Space.s)
        }
        .padding(.horizontal, DS.Space.l)
        .padding(.top, DS.Space.s)
        .padding(.bottom, DS.Space.m)
        .frame(maxWidth: 560)
        .frame(maxWidth: .infinity)
    }

    private func sideButton(_ color: PieceColor?) -> some View {
        let isSelected = side == color
        let name = color?.srbAdjective.capitalized ?? Loc("Nasumično")
        return Button { side = color } label: {
            HStack(spacing: 5) {
                if let color {
                    PieceImageView(piece: ChessPiece(type: .king, color: color)).frame(width: 26, height: 26)
                } else {
                    DSIcon("nasumicno", size: 20)
                }
                Text(name)
                    .font(.dsBody.weight(isSelected ? .semibold : .regular))
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
            }
            .foregroundStyle(isSelected ? DS.ink : DS.inkMuted)
            .padding(.horizontal, 4)
            .frame(maxWidth: .infinity, minHeight: 44)
            .background {
                if isSelected {
                    RoundedRectangle(cornerRadius: 11, style: .continuous)
                        .fill(DS.ground)
                        .strokeBorder(DS.accent, lineWidth: 1.5)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Loc("Izaberi stranu") + ", " + name)
        .accessibilityAddTraits(isSelected ? [.isButton, .isSelected] : .isButton)
    }

    private func start() {
        viewModel.setOpponent(opponent)
        if opponent == nil {
            let choice = ComputerStrength.all[strength]
            viewModel.setDifficulty(choice.difficulty)
            if let level = choice.level { viewModel.setStockfishLevel(level) }
        }
        viewModel.newGame(playerColor: side ?? (Bool.random() ? .white : .black))
        onStart()
        dismiss()
    }
}

// MARK: - Nova igra

/// List iza dugmeta „+": protivnik kao velika kartica, pa prijatelj na dva načina i sat.
/// Android: `ui/NewGameSheet.kt`.
struct NewGameSheet: View {
    let onSelect: (GameView.PendingSelection) -> Void

    @State private var contentHeight: CGFloat = 420
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        VStack(spacing: 0) {
            DSTitleBar(title: Loc("Nova igra"), onClose: { dismiss() })
            ScrollView {
                VStack(spacing: 10) {
                    card(.computer, title: Loc("Izaberi protivnika"),
                         detail: Loc("Šest likova koji igraju kao ljudi, ili Chessko")) {
                        HStack(spacing: -16) {
                            CardPiece(.knight, size: 50)
                            CardPiece(.queen, size: 60)
                            CardPiece(.bishop, size: 50)
                        }
                    }
                    let pair = typeSize >= .xxLarge
                        ? AnyLayout(VStackLayout(spacing: 10)) : AnyLayout(HStackLayout(spacing: 10))
                    pair {
                        tile(.localFriend, title: Loc("Igraj sa prijateljem"), detail: Loc("Na istom uređaju"),
                             icon: "prijatelj")
                        tile(.online, title: Loc("Igraj preko interneta"), detail: Loc("Svako na svom uređaju"),
                             icon: "online")
                    }
                    .fixedSize(horizontal: false, vertical: true)
                    card(.chessClock, title: Loc("Šahovski sat"), detail: Loc("Za partiju na pravoj tabli")) {
                        DSIcon("sat", size: 30).foregroundStyle(DS.accent)
                    }
                }
                .padding(.horizontal, DS.Space.l)
                .padding(.top, DS.Space.xs)
                .padding(.bottom, DS.Space.l)
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { contentHeight = $0 }
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .background(DS.ground.ignoresSafeArea())
        .frame(idealWidth: 560, idealHeight: contentHeight + 64)
        .presentationSizing(.fitted)
        .presentationDetents([.height(contentHeight + 64)])
    }

    private func choose(_ selection: GameView.PendingSelection) {
        onSelect(selection)
        dismiss()
    }

    private func card(_ selection: GameView.PendingSelection, title: String, detail: String,
                      @ViewBuilder visual: () -> some View) -> some View {
        let visual = visual()
        return Button { choose(selection) } label: {
            HStack(spacing: DS.Space.m) {
                labels(title, detail)
                Spacer(minLength: 0)
                visual
            }
            .padding(DS.Space.l)
            .choiceCard(isSelected: false)
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .combine)
    }

    private func tile(_ selection: GameView.PendingSelection, title: String, detail: String,
                      icon: String) -> some View {
        Button { choose(selection) } label: {
            VStack(alignment: .leading, spacing: DS.Space.m) {
                DSIcon(icon, size: 30).foregroundStyle(DS.accent)
                labels(title, detail)
                Spacer(minLength: 0)
            }
            .padding(DS.Space.l)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .choiceCard(isSelected: false)
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .combine)
    }

    private func labels(_ title: String, _ detail: String) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(title).font(.dsSection).foregroundStyle(DS.ink)
            Text(detail).font(.dsFootnote).foregroundStyle(DS.inkMuted)
        }
        .multilineTextAlignment(.leading)
        .fixedSize(horizontal: false, vertical: true)
    }
}

// MARK: - Delovi

extension View {
    /// Kartica za izbor: izabrana ima ivicu i tintu u `accent`.
    func choiceCard(isSelected: Bool) -> some View {
        let shape = RoundedRectangle(cornerRadius: 18, style: .continuous)
        return self
            .background(isSelected ? DS.accent.opacity(0.12) : .clear, in: shape)
            .background(DS.surface, in: shape)
            .overlay(shape.strokeBorder(isSelected ? DS.accent : DS.line, lineWidth: isSelected ? 2 : 1))
            .contentShape(shape)
    }
}

/// Figura slobodno na kartici: bela na tamnoj, crna na svetloj, da se uvek vidi.
private struct CardPiece: View {
    let type: PieceType
    let size: CGFloat
    @Environment(\.colorScheme) private var colorScheme

    init(_ type: PieceType, size: CGFloat) { self.type = type; self.size = size }

    var body: some View {
        PieceImageView(piece: ChessPiece(type: type, color: colorScheme == .dark ? .white : .black))
            .frame(width: size, height: size)
            .accessibilityHidden(true)
    }
}

/// Chesskov znak: skakač iz ikonice aplikacije u krugu.
private struct ChesskoMark: View {
    let size: CGFloat

    var body: some View {
        DSIcon("igra_fill", size: size * 0.72)
            .foregroundStyle(DS.onAccent)
            .frame(width: size, height: size)
            .background(Circle().fill(DS.accent))
    }
}

/// Lik je figura u krugu. Boja je stalna: ranije je pratila temu table, pa je uz Ugalj bila siva.
struct OpponentAvatar: View {
    let piece: PieceType
    var color: PieceColor = .white
    var size: CGFloat = 44

    var body: some View {
        PieceImageView(piece: ChessPiece(type: piece, color: color))
            .padding(size * 0.13)
            .frame(width: size, height: size)
            .background(Circle().fill(Color(hex: "#5A6C9A")))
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
