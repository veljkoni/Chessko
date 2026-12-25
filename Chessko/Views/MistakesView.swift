import SwiftUI

// MARK: - Moje greške
//
// Dva velika broja (za danas, naučeno), vežba, najčešći razlog grešaka i odigrane
// partije. Sve čita iz `GameArchive`. Android: `ui/MistakesView.kt`.

struct MistakesView: View {
    @State private var archive = GameArchive.shared
    @State private var practicing = false
    @State private var analyzed: AnalysisInput?
    @State private var themeStep: CurriculumStep?
    @Environment(\.dismiss) private var dismiss

    private let contentWidth: CGFloat = 560

    var body: some View {
        ZStack {
            if practicing {
                MistakePracticeView { practicing = false }
            } else {
                overview
            }
        }
        .background(DS.ground.ignoresSafeArea())
    }

    private var overview: some View {
        VStack(spacing: 0) {
            DSTitleBar(title: Loc("Moje greške"), onClose: { dismiss() })
            if archive.snapshot.games.isEmpty && archive.snapshot.mistakes.isEmpty {
                empty
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        column { numbers }
                        if let top = archive.topTheme { themeBand(top.theme).padding(.top, 22) }
                        column { games }.padding(.top, 22)
                    }
                    .padding(.top, DS.Space.s)
                    .padding(.bottom, DS.Space.xl)
                }
            }
        }
        .sheet(item: $analyzed) { AnalysisView(input: $0) }
        .sheet(item: $themeStep) { step in
            NavigationStack {
                StepPracticeView(step: step)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button(Loc("Zatvori")) { themeStep = nil }
                        }
                    }
            }
        }
    }

    private func column<Content: View>(@ViewBuilder _ inner: () -> Content) -> some View {
        inner()
            .padding(.horizontal, 20)
            .frame(maxWidth: contentWidth, alignment: .leading)
            .frame(maxWidth: .infinity)
    }

    private var empty: some View {
        VStack(spacing: DS.Space.m) {
            Spacer()
            DSIcon("analiza", size: 40).foregroundStyle(DS.inkMuted)
            Text(Loc("Još nema partija"))
                .font(.dsScreen)
                .foregroundStyle(DS.ink)
            Text(Loc("Odigraj partiju i analiziraj je. Tvoje greške se zatim vraćaju kao zadaci, sve dok ih ne naučiš."))
                .font(.dsBody)
                .foregroundStyle(DS.inkMuted)
                .fixedSize(horizontal: false, vertical: true)
            Spacer()
            Spacer()
        }
        .multilineTextAlignment(.center)
        .padding(.horizontal, 32)
        .frame(maxWidth: contentWidth)
        .frame(maxWidth: .infinity)
    }

    // MARK: - Brojevi i vežba

    private var numbers: some View {
        let due = archive.due().count
        return VStack(alignment: .leading, spacing: DS.Space.l) {
            HStack(alignment: .top, spacing: 0) {
                number(due, Loc("Za danas"))
                DS.line.frame(width: 1)
                number(archive.learnedCount, Loc("Naučeno")).padding(.leading, 20)
            }
            .fixedSize(horizontal: false, vertical: true)
            if due > 0 {
                Button { practicing = true } label: { DSButtonLabel(title: Loc("Vežbaj"), icon: "vezba") }
                    .buttonStyle(DSPrimaryButtonStyle())
            } else {
                Text(archive.snapshot.mistakes.isEmpty
                     ? Loc("Analiziraj partiju sa spiska, pa će tvoje greške doći ovde.")
                     : Loc("Danas nema grešaka za vežbu."))
                    .font(.dsBody)
                    .foregroundStyle(DS.inkMuted)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    private func number(_ value: Int, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(verbatim: "\(value)")
                .font(.dsSerif(40, relativeTo: .largeTitle))
                .foregroundStyle(DS.ink)
            Text(label)
                .font(.dsFootnote)
                .foregroundStyle(DS.inkMuted)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    // MARK: - Najčešća greška

    private func themeBand(_ theme: MistakeTheme) -> some View {
        column {
            VStack(alignment: .leading, spacing: 3) {
                Text(Loc("Najčešća greška"))
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                Text(theme.title)
                    .font(.dsScreen)
                    .foregroundStyle(DS.ink)
                    .fixedSize(horizontal: false, vertical: true)
                Button { themeStep = theme.practiceStep } label: {
                    HStack(spacing: DS.Space.xs) {
                        Text(Loc("Zadaci na tu temu")).font(.dsBody.weight(.semibold))
                        DSIcon("desno", size: 18)
                    }
                    .foregroundStyle(DS.accent)
                    .frame(minHeight: 44)
                    .contentShape(Rectangle())
                }
                .buttonStyle(DSPressableButtonStyle())
            }
        }
        .padding(.top, 18)
        .padding(.bottom, 8)
        .background(DS.surface)
    }

    // MARK: - Partije

    private var games: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(Loc("Partije"))
                .font(.dsSection)
                .foregroundStyle(DS.ink)
                .accessibilityAddTraits(.isHeader)
                .padding(.bottom, DS.Space.xs)
            LazyVStack(spacing: 0) {
                ForEach(archive.snapshot.games) { row($0) }
            }
        }
    }

    private func row(_ game: ArchivedGame) -> some View {
        Button {
            analyzed = AnalysisInput(replay: GameReplay(uci: game.moves), mine: game.mine, archiveId: game.id)
        } label: {
            HStack(spacing: DS.Space.m) {
                DSIcon(game.opponent.icon, size: 22).foregroundStyle(DS.inkMuted)
                VStack(alignment: .leading, spacing: 1) {
                    Text(game.result.text)
                        .font(.dsBody.weight(.semibold))
                        .foregroundStyle(DS.ink)
                    Text(verbatim: "\(game.person?.name ?? game.opponent.text) · \(Self.date(game.day))")
                        .font(.dsFootnote)
                        .foregroundStyle(DS.inkMuted)
                }
                Spacer(minLength: DS.Space.s)
                Text(status(game))
                    .font(.dsFootnote)
                    .foregroundStyle(game.analyzed ? DS.ink : DS.accent)
                    .multilineTextAlignment(.trailing)
                DSIcon("desno", size: 18).foregroundStyle(DS.inkMuted)
            }
            .padding(.vertical, 10)
            .frame(minHeight: 56)
            .overlay(alignment: .bottom) { DS.line.frame(height: 1) }
            .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .contextMenu {
            Button(role: .destructive) { archive.delete(gameId: game.id) } label: { Text(Loc("Obriši partiju")) }
        }
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
        .accessibilityAction(named: Text(Loc("Obriši partiju"))) { archive.delete(gameId: game.id) }
    }

    private func status(_ game: ArchivedGame) -> String {
        guard game.analyzed else { return Loc("Analiziraj") }
        return game.accuracy.map { LocPercent($0) } ?? ""
    }

    private static func date(_ key: String) -> String {
        let parts = key.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3, let date = Calendar(identifier: .gregorian).date(
            from: DateComponents(year: parts[0], month: parts[1], day: parts[2])) else { return key }
        let f = DateFormatter()
        // Goli „sr" daje ćirilicu, a aplikacija piše latinicom.
        f.locale = LocalizationManager.shared.effectiveCode == "sr" ? Locale(identifier: "sr_Latn") : LocalizationManager.shared.locale
        f.setLocalizedDateFormatFromTemplate("dMMM")
        return f.string(from: date)
    }
}

// MARK: - Tekstovi

extension MistakeTheme {
    @MainActor var title: String {
        switch self {
        case .hanging: return Loc("Figure bez odbrane")
        case .fork: return Loc("Viljuške")
        case .capture: return Loc("Propuštena figura")
        case .mate: return Loc("Mat")
        case .other: return ""
        }
    }

    /// Pet zadataka iz baze na istu temu, po rejtingu igrača.
    var practiceStep: CurriculumStep {
        let themes: [String]
        switch self {
        case .fork: themes = ["fork"]
        case .mate: themes = ["mateIn1", "mateIn2"]
        default: themes = ["hangingPiece"]
        }
        return CurriculumStep(id: CurriculumStep.themePrefix + rawValue, kind: .practice(themes: themes, count: 5, ratingRange: 600...2200))
    }
}

extension CurriculumStep: Identifiable {}

private extension ArchivedOpponent {
    var icon: String {
        switch self {
        case .computer: return "racunar"
        case .friend: return "prijatelj"
        case .online: return "online"
        }
    }

    @MainActor var text: String {
        switch self {
        case .computer: return HumanOpponent.computerName
        case .friend: return Loc("Igra u dvoje")
        case .online: return Loc("Prijatelj")
        }
    }
}

private extension ArchivedResult {
    @MainActor var text: String {
        switch self {
        case .win: return Loc("Pobeda")
        case .loss: return Loc("Poraz")
        case .draw: return Loc("Nerešeno")
        case .whiteWon: return Loc("Pobeda belog")
        case .blackWon: return Loc("Pobeda crnog")
        }
    }
}
