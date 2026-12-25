import SwiftUI

// MARK: - Analysis View
//
// Cist prikaz gotovog `GameAnalysis`-a. Ne racuna nista — sve brojke stizu iz
// `GameAnalysis` (Foundation-only, testirano). Izgled „Veče": dva velika procenta,
// prelomni potez u `surface` traci cele sirine sa „Pogledaj na tabli" i tabela
// poteza (`MoveTable`) sa oznakom posle poteza. `accent` se za klasu poteza NE
// koristi. Android: `ui/AnalysisView.kt`, ista pravila.

struct AnalysisView: View {

    let viewModel: GameViewModel
    /// Samo ekran Igra ume da pokaže poziciju iz pregleda. Korak Puta i partija preko
    /// interneta crtaju kraj partije, pa tu potezi i „Pogledaj na tabli" nisu dugmad.
    var opensBoard = true
    @State private var analysis = AnalysisViewModel()
    @Environment(\.dismiss) private var dismiss

    /// Sirina citljive kolone na iPad-u.
    private let contentWidth: CGFloat = 560

    var body: some View {
        VStack(spacing: 0) {
            DSTitleBar(title: Loc("Analiza partije"), onClose: { dismiss() })
            ScrollView {
                content
                    .frame(maxWidth: .infinity)
                    .padding(.bottom, DS.Space.xl)
            }
        }
        .background(DS.ground.ignoresSafeArea())
        .task { startAnalysis() }
        // Analiza od 81 pozicije ne sme da nastavi da melje kad ekran nestane.
        .onDisappear { analysis.cancel() }
    }

    private func startAnalysis() {
        analysis.start(
            states: viewModel.allHistoryStates,
            notations: viewModel.gameState.moveNotations
        )
    }

    @ViewBuilder
    private var content: some View {
        switch analysis.phase {
        case .idle:
            ProgressView().padding(.top, DS.Space.xl)
        case .running(let done, let total):
            column { runningView(done: done, total: total) }
        case .failed(let message):
            column { failedView(message) }
        case .done(let result):
            VStack(spacing: 0) {
                column { accuracySection(result) }
                    .padding(.top, DS.Space.m)
                if let tp = result.turningPoint {
                    turningPointBand(tp).padding(.top, 22)
                }
                column { moveList(result) }
                    .padding(.top, DS.Space.s)
            }
        }
    }

    private func column<Content: View>(@ViewBuilder _ inner: () -> Content) -> some View {
        inner()
            .padding(.horizontal, 20)
            .frame(maxWidth: contentWidth)
            .frame(maxWidth: .infinity)
    }

    // MARK: - Napredak i greska

    private func runningView(done: Int, total: Int) -> some View {
        VStack(spacing: DS.Space.m) {
            ProgressView(value: Double(done), total: Double(max(total, 1)))
                .tint(DS.accent)
            // Bez `Loc`: goli brojevi se ne prevode, pa bi kljuc bio suvisan.
            Text(verbatim: "\(done) / \(total)")
                .font(.dsCaption)
                .foregroundStyle(DS.inkMuted)
            Text(Loc("Analiziram…"))
                .font(.dsBody)
                .foregroundStyle(DS.ink)
        }
        .padding(.top, DS.Space.xl)
    }

    private func failedView(_ message: String) -> some View {
        VStack(spacing: DS.Space.l) {
            Text(message)
                .font(.dsBody)
                .foregroundStyle(DS.inkMuted)
                .multilineTextAlignment(.center)
            // Partija bez poteza i aplikacija bez motora nemaju sta da pokusaju ponovo.
            if !viewModel.gameState.moveNotations.isEmpty && analysis.canRetry {
                Button(Loc("Pokušaj ponovo")) { startAnalysis() }
                    .buttonStyle(DSPrimaryButtonStyle())
                    .frame(maxWidth: 280)
            }
        }
        .padding(.top, DS.Space.xl)
    }

    // MARK: - Tacnost

    /// Ispod `GameAnalysis.minMovesForAccuracy` sopstvenih poteza strana dobija
    /// „—" i napomenu.
    private func accuracySection(_ result: GameAnalysis) -> some View {
        let white = result.reliableAccuracy(white: true)
        let black = result.reliableAccuracy(white: false)
        let whiteBox = accuracyBox(title: Loc("Tačnost belog"), value: white)
        let blackBox = accuracyBox(title: Loc("Tačnost crnog"), value: black)
        return VStack(alignment: .leading, spacing: DS.Space.s) {
            // Kad dva broja ne staju jedan pored drugog (veliki tekst, uzak
            // ekran), idu jedan ispod drugog.
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 0) {
                    whiteBox
                    DS.line.frame(width: 1)
                    blackBox.padding(.leading, 20)
                }
                .fixedSize(horizontal: false, vertical: true)
                VStack(spacing: DS.Space.m) {
                    whiteBox
                    DS.line.frame(height: 1)
                    blackBox
                }
            }
            if white == nil || black == nil {
                Text(Loc("Premalo poteza za procenu tačnosti."))
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    private func accuracyBox(title: String, value: Double?) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            // Lokalni format jezika aplikacije: „41,9 %" na srpskom.
            Text(verbatim: value.map { LocPercent($0) } ?? "\u{2014}")
                .font(.dsSerif(40, relativeTo: .largeTitle))
                .foregroundStyle(DS.ink)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            Text(title)
                .font(.dsFootnote)
                .foregroundStyle(DS.inkMuted)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }

    // MARK: - Prelomni potez

    /// Cela traka je dugme: potez, oznaka, recenica za pocetnika i veza ka tabli.
    private func turningPointBand(_ move: AnalyzedMove) -> some View {
        let loss = EvaluationLabel.loss(cpLoss: move.cpLoss,
                                        languageCode: LocalizationManager.shared.effectiveCode)
        let sentence = explanation(for: move)
        let link = opensBoard ? " \(Loc("Pogledaj na tabli"))" : ""
        return Button {
            open(move)
        } label: {
            column {
                VStack(alignment: .leading, spacing: 3) {
                    Text(Loc("Prelomni potez"))
                        .font(.dsFootnote)
                        .foregroundStyle(DS.inkMuted)
                    HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                        Text(verbatim: LocMove(move.displayNotation))
                            .font(.dsScreen)
                            .foregroundStyle(DS.ink)
                        MoveClassBadge(moveClass: move.moveClass, font: .appFont(.title2).weight(.bold))
                    }
                    Text(sentence)
                        .font(.appFont(.callout))
                        .foregroundStyle(DS.ink)
                        .fixedSize(horizontal: false, vertical: true)
                    if opensBoard {
                        HStack(spacing: DS.Space.xs) {
                            Text(Loc("Pogledaj na tabli"))
                                .font(.dsBody.weight(.semibold))
                            DSIcon("desno", size: 18)
                        }
                        .foregroundStyle(DS.accent)
                        .padding(.top, DS.Space.s)
                    }
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(.vertical, 18)
            .background(DS.surface)
            .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .allowsHitTesting(opensBoard)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim:
            "\(Loc("Prelomni potez")), \(move.moveClass.accessibilityName), \(LocMove(move.displayNotation)), \(loss). \(sentence)\(link)"))
        .accessibilityAddTraits(opensBoard ? .isButton : [])
        .accessibilityRemoveTraits(opensBoard ? [] : .isButton)
    }

    /// Recenica za pocetnika. Strana je ona koja je odigrala potez.
    private func explanation(for move: AnalyzedMove) -> String {
        switch move.beginnerExplanation {
        case .pawnsLost(let n):
            return move.byWhite ? LocPlural("Beli gubi oko %lld piona prednosti.", n)
                                : LocPlural("Crni gubi oko %lld piona prednosti.", n)
        case .missedMate:
            return move.byWhite ? Loc("Beli propušta mat.") : Loc("Crni propušta mat.")
        case .allowedMate:
            return move.byWhite ? Loc("Beli dozvoljava mat.") : Loc("Crni dozvoljava mat.")
        }
    }

    // MARK: - Lista poteza

    /// Izabran je potez koji je korisnik vec otvorio u pregledu partije (isti
    /// `viewingMoveIndex` kao u Igri); tap otvara potez na tabli.
    private func moveList(_ result: GameAnalysis) -> some View {
        let classes = Dictionary(uniqueKeysWithValues: result.moves.map { ($0.ply, $0.moveClass) })
        return MoveTable(
            notations: result.moves.map(\.notation),
            selectedMoveIndex: viewModel.viewingMoveIndex,
            highlightsLastMoveWhenLive: false,
            moveClass: { classes[$0] },
            emphasizedPly: result.turningPoint?.ply,
            onSelectMove: opensBoard ? { index in   // broj odigranih poluteza (ply + 1)
                viewModel.goToMove(index)
                dismiss()
            } : nil
        )
    }

    /// Otvara poziciju POSLE odigranog poteza u zatecenom review modu.
    /// `allHistoryStates` indeks je `ply + 1` jer je na indeksu 0 pocetna
    /// pozicija, pre ijednog poteza.
    private func open(_ move: AnalyzedMove) {
        viewModel.goToMove(move.ply + 1)
        dismiss()
    }
}
