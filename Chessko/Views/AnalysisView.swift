import SwiftUI

// MARK: - Analysis View
//
// Cist prikaz gotovog `GameAnalysis`-a. Ne racuna nista — sve brojke stizu iz
// `GameAnalysis`-a i `MistakeExplainer`-a (Foundation-only, testirano). Izgled „Veče":
// dva velika procenta, pa tabla sa izabranim potezom, objasnjenje i tabela poteza.
// Strelice ‹ › idu kroz greske igraca; dodir na potez u tabeli bira taj potez na tabli.
// `accent` se za klasu poteza NE koristi. Android: `ui/AnalysisView.kt`, ista pravila.

struct AnalysisView: View {

    let input: AnalysisInput
    @State private var analysis = AnalysisViewModel()
    /// Izabran potez (`ply`); `nil` dok korisnik ne izabere — tada važi `initialPly`.
    @State private var chosenPly: Int?
    @Environment(\.dismiss) private var dismiss

    /// Sirina citljive kolone na iPad-u.
    private let contentWidth: CGFloat = 560

    var body: some View {
        VStack(spacing: 0) {
            DSTitleBar(title: Loc("Analiza partije"), onClose: { dismiss() })
            GeometryReader { geo in
                ScrollViewReader { proxy in
                    ScrollView {
                        content(size: geo.size, proxy: proxy)
                            .frame(maxWidth: .infinity)
                            .padding(.bottom, DS.Space.xl)
                    }
                }
            }
        }
        .background(DS.ground.ignoresSafeArea())
        // iPad: tabla i objašnjenje moraju da stanu, pa veliki list umesto malog.
        .presentationSizing(.page)
        .task { startAnalysis() }
        // Analiza od 81 pozicije ne sme da nastavi da melje kad ekran nestane.
        .onDisappear { analysis.cancel() }
    }

    private func startAnalysis() {
        analysis.start(input)
    }

    @ViewBuilder
    private func content(size: CGSize, proxy: ScrollViewProxy) -> some View {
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
                    .padding(.top, DS.Space.s)
                    .padding(.bottom, DS.Space.l)
                boardSection(result, size: size).id(Self.boardId)
                column { explanation(result) }
                    .padding(.top, DS.Space.l)
                column { moveList(result, proxy: proxy) }
                    .padding(.top, DS.Space.l)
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
            if !input.replay.moves.isEmpty && analysis.canRetry {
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

    // MARK: - Izabran potez

    private static let boardId = "tabla"

    /// Greške kroz koje idu strelice: igračeve, a u igri u dvoje obe strane.
    private func mistakes(_ result: GameAnalysis) -> [AnalyzedMove] {
        result.moves.filter { move in
            (move.moveClass == .mistake || move.moveClass == .blunder)
                && (input.mine == nil || move.byWhite == (input.mine == .white))
        }
    }

    /// Najgora greška igrača; bez nje prelomni potez, inače poslednji potez.
    private func initialPly(_ result: GameAnalysis) -> Int {
        mistakes(result).max { $0.cpLoss < $1.cpLoss }?.ply
            ?? result.turningPoint?.ply ?? max(0, result.moves.count - 1)
    }

    private func selected(_ result: GameAnalysis) -> AnalyzedMove? {
        let ply = chosenPly ?? initialPly(result)
        return result.moves.indices.contains(ply) ? result.moves[ply] : nil
    }

    private func detail(_ ply: Int) -> MistakeDetail? { analysis.details.first { $0.ply == ply } }

    /// Uz slab potez: pozicija pre njega i dve strelice. Uz ostale: pozicija posle poteza.
    @ViewBuilder
    private func boardSection(_ result: GameAnalysis, size: CGSize) -> some View {
        if let move = selected(result) {
            let detail = detail(move.ply)
            let state = input.replay.states[detail == nil ? move.ply + 1 : move.ply]
            let previous = detail == nil ? move.ply : move.ply - 1
            // Pejzaž na telefonu: tabla ne sme da pojede ceo ekran.
            let side = min(size.width, contentWidth, max(220, size.height - 40))
            BoardView(
                board: state.board,
                isFlipped: input.mine == .black,
                selectedPosition: nil,
                legalMoves: [],
                lastMove: previous >= 0 ? input.replay.moves[previous] : nil,
                animatingPiece: nil,
                flyingCapture: nil,
                playerColor: input.mine ?? .white,
                isPlayerTurn: false,
                gameStatus: state.status.onAnalysisBoard,
                allowsStyleSwipe: false,
                arrows: detail.map { [BoardArrow($0.played, .played), BoardArrow($0.better, .better)] } ?? [],
                onTap: { _ in }
            )
            .environment(\.boardIsFullBleed, side >= size.width)
            .frame(width: side, height: side)
        }
    }

    // MARK: - Objasnjenje

    private func explanation(_ result: GameAnalysis) -> some View {
        let list = mistakes(result)
        let move = selected(result)
        let index = move.flatMap { m in list.firstIndex { $0.ply == m.ply } }
        return HStack(alignment: .top, spacing: DS.Space.s) {
            VStack(alignment: .leading, spacing: 3) {
                Text(label(move, index: index, count: list.count, isTurningPoint: move?.ply == result.turningPoint?.ply))
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                    .monospacedDigit()
                if let move {
                    HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                        Text(verbatim: LocMove(move.displayNotation))
                            .font(.dsScreen)
                            .foregroundStyle(DS.ink)
                        MoveClassBadge(moveClass: move.moveClass, font: .appFont(.title2).weight(.bold))
                    }
                    Text(sentence(move))
                        .font(.appFont(.callout))
                        .foregroundStyle(DS.ink)
                        .fixedSize(horizontal: false, vertical: true)
                    if let detail = detail(move.ply) {
                        BetterMoveLine(notation: detail.betterNotation)
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityElement(children: .combine)

            if list.count > 1 || (list.count == 1 && index == nil) {
                HStack(spacing: 0) {
                    stepButton("levo", Loc("Prethodna greška"), target: list.last { $0.ply < (move?.ply ?? 0) })
                    stepButton("desno", Loc("Sledeća greška"), target: list.first { $0.ply > (move?.ply ?? 0) })
                }
                .padding(.trailing, -12)
            }
        }
        // Da tabela ne skače dok se ide kroz greške.
        .frame(minHeight: 112, alignment: .top)
    }

    private func stepButton(_ icon: String, _ label: String, target: AnalyzedMove?) -> some View {
        Button {
            chosenPly = target?.ply
        } label: {
            DSIcon(icon, size: 24)
                .foregroundStyle(DS.accent)
                .opacity(target == nil ? 0.38 : 1)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .disabled(target == nil)
        .accessibilityLabel(label)
    }

    private func label(_ move: AnalyzedMove?, index: Int?, count: Int, isTurningPoint: Bool) -> String {
        if let index { return LocF("Greška %lld od %lld", index + 1, count) }
        if isTurningPoint { return Loc("Prelomni potez") }
        if count == 0 { return Loc("Bez većih grešaka") }
        return move.map { String(format: Loc("Potez %d od %d"), $0.ply + 1, input.replay.moves.count) } ?? ""
    }

    private func sentence(_ move: AnalyzedMove) -> String {
        if let reason = detail(move.ply)?.reason { return reason.text }
        switch move.moveClass {
        case .best, .excellent, .good: return move.moveClass.accessibilityName
        case .inaccuracy, .mistake, .blunder: break
        }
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

    private func moveList(_ result: GameAnalysis, proxy: ScrollViewProxy) -> some View {
        let classes = Dictionary(uniqueKeysWithValues: result.moves.map { ($0.ply, $0.moveClass) })
        return MoveTable(
            notations: result.moves.map(\.notation),
            selectedMoveIndex: selected(result).map { $0.ply + 1 },
            highlightsLastMoveWhenLive: false,
            moveClass: { classes[$0] },
            onSelectMove: { index in   // broj odigranih poluteza (ply + 1)
                chosenPly = index - 1
                withAnimation(.easeOut(duration: 0.25)) { proxy.scrollTo(Self.boardId, anchor: .top) }
            }
        )
    }
}

/// „Bolje: Sf3", zelena strelica kao na tabli.
struct BetterMoveLine: View {
    let notation: String

    var body: some View {
        Text(LocF("Bolje: %@", LocMove(notation)))
            .font(.appFont(.callout).weight(.semibold))
            .foregroundStyle(DS.success)
    }
}

extension GameStatus {
    /// Šah ili mat: jedino što tabla crta (crveno polje kralja).
    var isCheck: Bool {
        switch self {
        case .check, .checkmate: return true
        default: return false
        }
    }

    /// Mat se crta kao šah: pregled partije nije mesto za konfete.
    var onAnalysisBoard: GameStatus {
        switch self {
        case .check(let color), .checkmate(let color): return .check(color)
        default: return .playing
        }
    }
}

extension MistakeReason {
    /// Razlog rečima. Ime figure stoji u nominativu, pa rečenica radi za sve rodove i jezike.
    @MainActor
    var text: String {
        switch self {
        case .allowedMate(let n): return LocF("Protivnik sada matira u %lld.", n)
        case .missedMate(let n): return LocF("Propušten mat u %lld.", n)
        case .undefended(let piece, let square): return LocF("%@ na %@ ostaje bez odbrane.", piece.srbName, square)
        case .underdefended(let piece, let square): return LocF("%@ na %@ nema dovoljno odbrane.", piece.srbName, square)
        case .allowedFork(let reply): return LocF("Dozvoljava viljušku: %@.", LocMove(reply))
        case .missedCapture(let piece, let square): return LocF("Mogla je da se osvoji figura: %@ na %@.", piece.srbName, square)
        case .missedFork: return Loc("Propuštena je viljuška.")
        }
    }
}
