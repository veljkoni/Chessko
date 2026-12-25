import SwiftUI

// MARK: - Board Theme Definition

enum BoardTheme: String, CaseIterable, Identifiable, Sendable {
    // Redosled = redosled u mreži Podešavanja i u prečici prevlačenjem (spec § 11 + odluka
    // vlasnika: Polarna/Smaragd/Pesak/Sajber obrisane, Žalfija i Glina dodate na kraj, ravna boja).
    // Sačuvana obrisana vrednost se pri startu prepisuje na `classic` —
    // `GameViewModel.migrateRemovedAppearance()`.
    case classic
    case forest
    case wood
    case charcoal
    case sage
    case clay

    var id: String { rawValue }

    var label: String {
        switch self {
        case .classic:  return Loc("Klasična")
        case .forest:   return Loc("Šumska")
        case .wood:     return Loc("Drvo")
        case .charcoal: return Loc("Ugalj")
        case .sage:     return Loc("Žalfija")
        case .clay:     return Loc("Glina")
        }
    }

    var lightSquareColor: Color {
        switch self {
        // Jedina tema koja prati svetlu/tamnu temu; ostale su iste u obe.
        case .classic:  return Color.adaptive(light: "#E4E9F3", dark: "#B9C3DB")
        case .forest:   return Color(hex: "#ececd7")
        case .wood:     return Color(hex: "#f0d9b5")
        case .charcoal: return Color(hex: "#e8e8e8")
        case .sage:     return Color(hex: "#E7EAE5")
        case .clay:     return Color(hex: "#EEEAE8")
        }
    }

    var darkSquareColor: Color {
        switch self {
        case .classic:  return Color.adaptive(light: "#7E8FB8", dark: "#5A6C9A")
        case .forest:   return Color(hex: "#739552")
        case .wood:     return Color(hex: "#b58863")
        case .charcoal: return Color(hex: "#646464")
        case .sage:     return Color(hex: "#87927F")
        case .clay:     return Color(hex: "#9A8A87")
        }
    }
}

// MARK: - Settings Sheet (hamburger menu)
//
// Presented from the game screen's top-left hamburger button.
// Lets the player pick the opponent, choose the app language, customize the board, and configure sound/haptics.
//
// Izgled „Veče": bez kartica — serif naslov grupe, redovi razdvojeni linijom `line`,
// tema i stil kao redovi pločica. Redosled grupa je isti na Androidu
// (`ChesskoAndroid/.../ui/SettingsView.kt`): Statistika, Protivnik, Tabla, Figure,
// Igra i pravila, Jezik (jedan red), Izgled, Ostalo, O aplikaciji.

struct SettingsSheet: View {

    var gameViewModel: GameViewModel
    var localization: LocalizationManager
    var gameInProgress = false
    /// Nova partija počinje iz izbora protivnika; Podešavanja se tada zatvaraju.
    var onNewGame: () -> Void = {}
    @State private var showOpponents = false
    @Environment(\.dismiss) private var dismiss

    @AppStorage("soundEnabled")          private var soundEnabled:          Bool   = true
    @AppStorage("hapticsEnabled")        private var hapticsEnabled:        Bool   = true
    @AppStorage("appColorScheme")        private var colorScheme:           String = "system"
    @AppStorage("boardTheme")            private var boardTheme:            String = "classic"
    @AppStorage("showCoordinates")       private var showCoordinates:       Bool   = true
    @AppStorage("showLastMoveHighlight") private var showLastMoveHighlight: Bool   = true
    @AppStorage("showLegalMoves")        private var showLegalMoves:        Bool   = true
    @AppStorage("autoPromoteToQueen")    private var autoPromoteToQueen:    Bool   = false
    @AppStorage("pieceStyle")            private var pieceStyle:            String = PieceStyle.defaultStyle.rawValue
    @AppStorage("rotateBoardInLocalPlay") private var rotateBoardInLocalPlay: Bool   = true
    @AppStorage("swipeToChangeBoardTheme") private var swipeToChangeBoardTheme: Bool = true
    @AppStorage("swipeToChangePieceStyle") private var swipeToChangePieceStyle: Bool = true
    @AppStorage("showEvalBar")           private var showEvalBar:           Bool   = false
    @State private var showResetStatsConfirm: Bool = false

    private var preferredColorScheme: ColorScheme? {
        switch colorScheme {
        case "light": return .light
        case "dark":  return .dark
        default:      return nil
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                DSTitleBar(title: Loc("Podešavanja"), onClose: { dismiss() })
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        statisticsGroup
                        opponentGroup
                        boardGroup
                        piecesGroup
                        gameplayGroup
                        languageGroup
                        appearanceGroup
                        otherGroup
                        aboutGroup
                    }
                    .settingsColumn()
                }
            }
            .background(DS.ground.ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
            .sheet(isPresented: $showOpponents) {
                OpponentPickerView(viewModel: gameViewModel, gameInProgress: gameInProgress) {
                    onNewGame()
                    dismiss()
                }
            }
            .alert(Loc("Potvrda"), isPresented: $showResetStatsConfirm) {
                Button(Loc("Resetuj"), role: .destructive) {
                    StatsManager.shared.resetStats()
                }
                Button(Loc("Otkaži"), role: .cancel) {}
            } message: {
                Text(Loc("Da li želiš da resetuješ celu statistiku?"))
            }
        }
        .tint(DS.accent)
        .preferredColorScheme(preferredColorScheme)
    }

    // MARK: Groups

    private var statisticsGroup: some View {
        let stats = StatsManager.shared
        return VStack(alignment: .leading, spacing: 0) {
            SettingsHeading(Loc("Statistika igranja"))
            SettingsRowDivider()
            StatGrid(items: [
                .init(label: Loc("Odigrano"), value: "\(stats.gamesPlayed)", color: DS.ink),
                .init(label: Loc("Pobede"), value: "\(stats.gamesWon)", color: DS.success),
                .init(label: Loc("Porazi"), value: "\(stats.gamesLost)", color: DS.danger),
                // „Remi" nije upozorenje — `ink`.
                .init(label: Loc("Remi"), value: "\(stats.gamesDrawn)", color: DS.ink),
            ])
            SettingsRowDivider()
            StatGrid(items: [
                .init(label: Loc("Uspešnost"), value: LocPercent(Double(stats.winRate), fractionDigits: 0), color: DS.ink),
                .init(label: Loc("Najbolji niz"), value: "\(stats.bestWinStreak)", color: DS.warning),
                .init(label: Loc("Rešeno zadataka"), value: "\(stats.puzzlesSolved)", color: DS.ink),
                .init(label: Loc("Rejting zadataka"), value: "\(stats.puzzleRating)", color: DS.ink),
            ])
            if stats.gamesPlayed > 0 || stats.puzzlesSolved > 0 {
                Button(role: .destructive) {
                    showResetStatsConfirm = true
                } label: {
                    Text(Loc("Resetuj statistiku"))
                        .font(.appFont(.callout))
                        .foregroundStyle(DS.danger)
                        .settingsRow()
                }
                .buttonStyle(DSPressableButtonStyle())
            }
        }
    }

    /// Jedan red kao „Jezik": svi protivnici su na istom ekranu kao kod nove igre.
    private var opponentGroup: some View {
        Button {
            showOpponents = true
        } label: {
            SettingsValueLabel(title: Loc("Protivnik"), value: gameViewModel.opponentSummary)
        }
        .buttonStyle(DSPressableButtonStyle())
        .padding(.top, DS.Space.xl)
    }

    private var boardGroup: some View {
        VStack(alignment: .leading, spacing: 0) {
            SettingsHeading(Loc("Tabla"))
            // Podaci iz `BoardTheme.allCases` — brisanje/dodavanje teme je izmena enum-a.
            SettingsTiles(items: BoardTheme.allCases, minTile: 48, label: \.label,
                          isSelected: { boardTheme == $0.rawValue },
                          select: { boardTheme = $0.rawValue }) { theme in
                VStack(spacing: 0) {
                    HStack(spacing: 0) {
                        theme.lightSquareColor
                        theme.darkSquareColor
                    }
                    HStack(spacing: 0) {
                        theme.darkSquareColor
                        theme.lightSquareColor
                    }
                }
            }
            toggleRow(Loc("Prikaži koordinate"), isOn: $showCoordinates)
            toggleRow(Loc("Prikaži poslednji potez"), isOn: $showLastMoveHighlight)
            toggleRow(Loc("Prikaži moguća polja"), isOn: $showLegalMoves)
            toggleRow(Loc("Prevlačenje levo/desno"), isOn: $swipeToChangeBoardTheme)
        }
    }

    private var piecesGroup: some View {
        let theme = BoardTheme(rawValue: boardTheme) ?? .classic
        return VStack(alignment: .leading, spacing: 0) {
            SettingsHeading(Loc("Figure"))
            // Podaci iz `PieceStyle.allCases` — brisanje/dodavanje stila je izmena enum-a.
            // Figura stoji na tamnom polju izabrane teme (staklene bele se na svetlom ne vide).
            SettingsTiles(items: PieceStyle.allCases, minTile: 56, label: \.label,
                          isSelected: { pieceStyle == $0.rawValue },
                          select: { pieceStyle = $0.rawValue }) { style in
                ZStack {
                    theme.darkSquareColor
                    PieceImageView(piece: ChessPiece(type: .knight, color: .white), styleOverride: style)
                        .padding(7)
                }
            }
            toggleRow(Loc("Prevlačenje gore/dole"), isOn: $swipeToChangePieceStyle)
        }
    }

    private var gameplayGroup: some View {
        VStack(alignment: .leading, spacing: 0) {
            SettingsHeading(Loc("Igra i pravila"))
            toggleRow(Loc("Automatska promocija u damu"), isOn: $autoPromoteToQueen)
            toggleRow(Loc("Rotiraj tablu u lokalnoj igri"), isOn: $rotateBoardInLocalPlay)
            toggleRow(Loc("Evaluaciona traka"), isOn: $showEvalBar)
                .onChange(of: showEvalBar) { _, _ in
                    gameViewModel.updateEvaluation()
                }
        }
    }

    /// Jezik je JEDAN red „Jezik · Srpski ›"; lista je na sledećem ekranu. Bez
    /// naslova — naslov „Jezik" iznad reda „Jezik" bio bi dupli.
    private var languageGroup: some View {
        NavigationLink {
            LanguageListView(localization: localization)
        } label: {
            SettingsValueLabel(title: Loc("Jezik"), value: currentLanguageLabel)
        }
        .buttonStyle(DSPressableButtonStyle())
        .padding(.top, DS.Space.xl)
    }

    private var appearanceGroup: some View {
        VStack(alignment: .leading, spacing: 0) {
            SettingsHeading(Loc("Izgled"))
            themeRow(Loc("Sistem"), value: "system")
            themeRow(Loc("Svetla"), value: "light")
            themeRow(Loc("Tamna"), value: "dark")
        }
    }

    private var otherGroup: some View {
        VStack(alignment: .leading, spacing: 0) {
            SettingsHeading(Loc("Ostalo"))
            toggleRow(Loc("Zvuk"), isOn: $soundEnabled)
            toggleRow(Loc("Vibracija"), isOn: $hapticsEnabled)
        }
    }

    private var aboutGroup: some View {
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
        return VStack(alignment: .leading, spacing: 0) {
            SettingsHeading(Loc("O aplikaciji"))
            VStack(alignment: .leading, spacing: 4) {
                Text(verbatim: "Chessko")
                    .font(.dsHeading)
                    .foregroundStyle(DS.ink)
                Text(LocF("Verzija %@", version))
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                Text(Loc("Ova aplikacija je otvorenog koda, koristi Stockfish šahovski pokretač pod GPLv3 licencom i preuzima šahovske zadatke iz slobodne Lichess baze."))
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, DS.Space.s)
                // Imena i licenca se ne prevode.
                Text(verbatim: "Fraunces, Literata: SIL Open Font License 1.1")
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .padding(.vertical, DS.Space.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .overlay(alignment: .top) { DS.line.frame(height: 1) }
            linkRow("Stockfish", url: "https://stockfishchess.org")
            linkRow("Lichess", url: "https://lichess.org")
            linkRow("Maia-2 (CSSLab, MIT)", url: "https://github.com/CSSLab/maia2")
        }
    }

    // MARK: Rows

    private func toggleRow(_ title: String, isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) {
            Text(title)
                .font(.appFont(.callout))
                .foregroundStyle(DS.ink)
                .fixedSize(horizontal: false, vertical: true)
        }
        .tint(DS.accent)
        .settingsRow()
    }

    /// Red sa jednim od više izbora: izabran je `accent`, sa kvačicom.
    private func choiceRow(_ title: String, detail: String? = nil, isSelected: Bool,
                           action: @escaping () -> Void) -> some View {
        Button(action: action) {
            SettingsChoiceLabel(title: title, detail: detail, isSelected: isSelected)
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private func themeRow(_ label: String, value: String) -> some View {
        choiceRow(label, isSelected: colorScheme == value) {
            colorScheme = value
        }
    }

    private func linkRow(_ title: String, url: String) -> some View {
        Link(destination: URL(string: url)!) {
            HStack {
                Text(verbatim: title)
                    .font(.appFont(.callout))
                    .foregroundStyle(DS.accent)
                Spacer()
                DSIcon("desno", size: 18)
                    .foregroundStyle(DS.inkMuted)
            }
            .settingsRow()
        }
        .buttonStyle(DSPressableButtonStyle())
    }

    private var currentLanguageLabel: String {
        if let code = localization.languageCode,
           let lang = AppLanguage.all.first(where: { $0.code == code }) {
            return lang.endonym
        } else {
            return Loc("Sistem")
        }
    }
}

// MARK: - Language list

/// Lista jezika, isti redosled na obe platforme: Sistem, pa `AppLanguage.all`
/// (Deutsch, English, Français, Italiano, Srpski, Русский, हिन्दी, 中文 (简体)).
/// Ispod „Sistem" sitno (`inkMuted`) jezik u koji se „Sistem" na ovom uređaju razrešava
/// (`systemFallback`; kad je „Sistem" izabran, to je i trenutni jezik).
private struct LanguageListView: View {
    var localization: LocalizationManager

    var body: some View {
        // Sistemska traka ostaje zbog prevlačenja za povratak.
        ScrollView {
            VStack(spacing: 0) {
                languageRow(code: nil,
                            name: Loc("Sistem"),
                            detail: AppLanguage.all.first(where: { $0.code == LocalizationManager.systemFallback() })?.endonym)
                ForEach(AppLanguage.all) { lang in
                    languageRow(code: lang.code, name: lang.endonym, detail: nil)
                }
            }
            .padding(.top, DS.Space.s)
            .settingsColumn()
        }
        .background(DS.ground.ignoresSafeArea())
        .navigationTitle(Loc("Jezik"))
        .navigationBarTitleDisplayMode(.inline)
    }

    private func languageRow(code: String?, name: String, detail: String?) -> some View {
        let isSelected = localization.languageCode == code
        return Button {
            localization.setLanguage(code)
        } label: {
            SettingsChoiceLabel(title: name, detail: detail, isSelected: isSelected)
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

// MARK: - Delovi

/// Naslov grupe: serif, zaglavlje za čitač ekrana.
private struct SettingsHeading: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        // Naslov od jedne reči se smanjuje umesto da se prelomi usred reči.
        DSSectionHeader(text)
            .lineLimit(text.contains(" ") ? nil : 1)
            .minimumScaleFactor(0.5)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.top, DS.Space.xl)
            .padding(.bottom, DS.Space.m)
            .accessibilityAddTraits(.isHeader)
    }
}

/// Razdelnik: 1 pt `DS.line`.
/// Red koji vodi dalje: naziv, trenutna vrednost, strelica.
private struct SettingsValueLabel: View {
    let title: String
    let value: String

    var body: some View {
        HStack(spacing: DS.Space.s) {
            Text(title)
                .foregroundStyle(DS.ink)
            Spacer(minLength: DS.Space.s)
            Text(value)
                .foregroundStyle(DS.inkMuted)
                .multilineTextAlignment(.trailing)
            DSIcon("desno", size: 18)
                .foregroundStyle(DS.inkMuted)
        }
        .font(.appFont(.callout))
        .settingsRow()
    }
}

private struct SettingsRowDivider: View {
    var body: some View {
        DS.line
            .frame(height: 1)
            .frame(maxWidth: .infinity)
    }
}

private struct SettingsChoiceLabel: View {
    let title: String
    let detail: String?
    let isSelected: Bool

    var body: some View {
        HStack(spacing: DS.Space.m) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.appFont(.callout).weight(isSelected ? .semibold : .regular))
                    .foregroundStyle(isSelected ? DS.accent : DS.ink)
                if let detail {
                    Text(detail)
                        .font(.dsFootnote)
                        .foregroundStyle(DS.inkMuted)
                }
            }
            .multilineTextAlignment(.leading)
            .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
            if isSelected {
                DSIcon("kvacica", size: 20)
                    .foregroundStyle(DS.accent)
            }
        }
        .settingsRow()
    }
}

/// Mreža: kolona nikad uža od `minColumn`; kad ne staju sve, prelazi u nove redove.
private struct WrappingGrid: Layout {
    let minColumn: CGFloat
    var spacing: CGFloat = 10
    var rowSpacing: CGFloat = DS.Space.m

    private func metrics(width: CGFloat, count: Int) -> (columns: Int, column: CGFloat) {
        let fitting = Int((width + spacing) / (minColumn + spacing))
        // Kad ne staju sve u jedan red, dva reda su ujednačena (3+3, a ne 5+1).
        let columns = max(1, fitting >= count ? count : min(fitting, (count + 1) / 2))
        return (columns, (width - CGFloat(columns - 1) * spacing) / CGFloat(columns))
    }

    private func rowHeights(_ subviews: Subviews, columns: Int, column: CGFloat) -> [CGFloat] {
        stride(from: 0, to: subviews.count, by: columns).map { start in
            subviews[start..<min(start + columns, subviews.count)]
                .map { $0.sizeThatFits(ProposedViewSize(width: column, height: nil)).height }
                .max() ?? 0
        }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions().width
        let (columns, column) = metrics(width: width, count: subviews.count)
        let heights = rowHeights(subviews, columns: columns, column: column)
        return CGSize(width: width,
                      height: heights.reduce(0, +) + rowSpacing * CGFloat(max(0, heights.count - 1)))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let (columns, column) = metrics(width: bounds.width, count: subviews.count)
        let heights = rowHeights(subviews, columns: columns, column: column)
        var y = bounds.minY
        for (row, height) in heights.enumerated() {
            for index in (row * columns)..<min((row + 1) * columns, subviews.count) {
                let x = bounds.minX + CGFloat(index - row * columns) * (column + spacing)
                subviews[index].place(at: CGPoint(x: x, y: y), anchor: .topLeading,
                                      proposal: ProposedViewSize(width: column, height: height))
            }
            y += height + rowSpacing
        }
    }
}

/// Širina najduže reči iz `texts` u sistemskom fontu — kolona ne sme biti uža,
/// da se nijedna reč ne lomi.
private func longestWordWidth(_ texts: [String], size: CGFloat, weight: UIFont.Weight) -> CGFloat {
    let font = UIFont.systemFont(ofSize: size, weight: weight)
    let words = texts.flatMap { $0.split(separator: " ").map(String.init) }
    return (words.map { ($0 as NSString).size(withAttributes: [.font: font]).width }.max() ?? 0).rounded(.up) + 2
}

/// Red pločica (tema, stil): uzorak i ime ispod; izabrana ima okvir `accent` 2,5.
private struct SettingsTiles<Item: Identifiable, Preview: View>: View {
    let items: [Item]
    let minTile: CGFloat
    let label: (Item) -> String
    let isSelected: (Item) -> Bool
    let select: (Item) -> Void
    @ViewBuilder let preview: (Item) -> Preview
    @ScaledMetric(relativeTo: .caption2) private var labelSize: CGFloat = 11.5

    var body: some View {
        let longest = longestWordWidth(items.map(label), size: labelSize, weight: .semibold)
        WrappingGrid(minColumn: max(minTile, longest)) {
            ForEach(items) { item in
                let selected = isSelected(item)
                Button { select(item) } label: {
                    VStack(spacing: 6) {
                        preview(item)
                            .aspectRatio(1, contentMode: .fit)
                            .frame(maxWidth: 72)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                            .overlay {
                                if selected {
                                    // Okvir 2,5 sa razmakom 2 oko pločice.
                                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                                        .strokeBorder(DS.accent, lineWidth: 2.5)
                                        .padding(-4.5)
                                }
                            }
                        Text(label(item))
                            .font(.system(size: labelSize, weight: selected ? .semibold : .regular))
                            .foregroundStyle(selected ? DS.accent : DS.inkMuted)
                            .multilineTextAlignment(.center)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: .infinity, alignment: .top)
                    .contentShape(Rectangle())
                }
                .buttonStyle(DSPressableButtonStyle())
                .accessibilityAddTraits(selected ? .isSelected : [])
            }
        }
        .padding(.top, 2)
        .padding(.bottom, 14)
    }
}

/// Brojevi statistike: veliki serif broj i ime ispod.
private struct StatGrid: View {
    struct Item: Identifiable {
        var id: String { label }
        let label: String
        let value: String
        let color: Color
    }

    let items: [Item]
    @ScaledMetric(relativeTo: .caption) private var labelSize: CGFloat = 12

    var body: some View {
        WrappingGrid(minColumn: max(72, longestWordWidth(items.map(\.label), size: labelSize, weight: .regular)),
                     spacing: DS.Space.s) {
            ForEach(items) { item in
                VStack(alignment: .leading, spacing: 2) {
                    Text(item.value)
                        .font(.dsNumber)
                        .foregroundStyle(item.color)
                        .lineLimit(1)
                        .minimumScaleFactor(0.6)
                    Text(item.label)
                        .font(.system(size: labelSize))
                        .foregroundStyle(DS.inkMuted)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityElement(children: .combine)
            }
        }
        .padding(.vertical, DS.Space.m)
    }
}

private extension View {
    /// Red podešavanja: linija iznad, najmanje 53 pt.
    func settingsRow() -> some View {
        self
            .padding(.vertical, DS.Space.s)
            .frame(maxWidth: .infinity, minHeight: 53, alignment: .leading)
            .overlay(alignment: .top) { DS.line.frame(height: 1) }
            .contentShape(Rectangle())
    }

    /// Čitljiva kolona: margine 20, na iPad-u najviše 560, u sredini.
    func settingsColumn() -> some View {
        self
            .padding(.horizontal, 20)
            .padding(.bottom, DS.Space.xl)
            .frame(maxWidth: 560)
            .frame(maxWidth: .infinity)
    }
}

#Preview {
    SettingsSheet(gameViewModel: GameViewModel(), localization: .shared)
}
