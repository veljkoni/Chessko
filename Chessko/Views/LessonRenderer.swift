import SwiftUI

// MARK: - Lesson Renderer
//
// Jedino mesto koje zna kako se blok sadržaja crta. Nova lekcija je nov JSON;
// nov tip bloka je jedna grana ovde plus jedan slučaj u `LessonBlock`.
//
// Izgled „Veče" (spec, ekran 4): serifni naslovi bez ikonice, telo 16,5 sa proredom
// 1,5, bez kartica — info i citat nose tanku liniju levo, a kutiju imaju samo
// pravilo i upozorenje. Razmak IZMEĐU blokova se računa na jednom mestu
// (`gap(before:after:)`). Android: `ui/LessonRenderer.kt` i `ui/LearnView.kt`.

/// Umetak teksta lekcije sa obe strane; toliko tabla izlazi iz kolone na telefonu.
let lessonInset: CGFloat = 20

/// Gornja granica lekcijske table (spec § 9/§ 13). Vrednost računa
/// `LessonDetailView` zajedničkom funkcijom `BoardSizing.boardSide` i spušta je
/// kroz okruženje; podrazumevano je telefonska granica (560). Bez granice je
/// tabla na iPad-u išla do 1336 pt.
private struct LessonBoardMaxSideKey: EnvironmentKey {
    static let defaultValue: CGFloat = BoardSizing.phoneMaxSide
}

extension EnvironmentValues {
    var lessonBoardMaxSide: CGFloat {
        get { self[LessonBoardMaxSideKey.self] }
        set { self[LessonBoardMaxSideKey.self] = newValue }
    }
}

/// Koliko tabla izlazi iz umetka kolone sa svake strane (telefon u portretu:
/// od ivice do ivice). 0 = tabla ostaje u koloni.
private struct LessonBoardBleedKey: EnvironmentKey {
    static let defaultValue: CGFloat = 0
}

extension EnvironmentValues {
    var lessonBoardBleed: CGFloat {
        get { self[LessonBoardBleedKey.self] }
        set { self[LessonBoardBleedKey.self] = newValue }
    }
}

/// Primena granice — svaka lekcijska tabla je nosi.
private struct LessonBoardCap: ViewModifier {
    @Environment(\.lessonBoardMaxSide) private var maxSide
    @Environment(\.lessonBoardBleed) private var bleed
    /// Table vežbi i statične table seku i senku (`rounded`); istraživač ne.
    var rounded = false

    func body(content: Content) -> some View {
        Group {
            if rounded && bleed == 0 {
                content.clipShape(RoundedRectangle(cornerRadius: 6))
            } else {
                content
            }
        }
        .environment(\.boardIsFullBleed, bleed > 0)
        .frame(maxWidth: maxSide)
        .padding(.horizontal, -bleed)
    }
}

/// Kako se crtaju blokovi sa tablom. `.inline` — u toku teksta; `.markers` —
/// iPad u pejzažu (spec § 9): na mestu bloka stoji samo oznaka, a tabla se crta
/// u desnoj, lepljivoj koloni (`LessonDetailView`).
enum LessonBoardMode: Equatable {
    case inline
    case markers(activeIndex: Int?)
}

extension LessonBlock {
    var isHeading: Bool {
        if case .heading = self { return true }
        return false
    }

    /// Blok koji nosi tablu (vežba, istraživač, statična tabla).
    var carriesBoard: Bool {
        switch self {
        case .board, .explorer, .exercise: return true
        default: return false
        }
    }
}

/// Vertikalni položaj oznaka (po indeksu bloka) u koordinatnom prostoru skrola.
struct LessonMarkerYKey: PreferenceKey {
    static let defaultValue: [Int: CGFloat] = [:]
    static func reduce(value: inout [Int: CGFloat], nextValue: () -> [Int: CGFloat]) {
        value.merge(nextValue(), uniquingKeysWith: { $1 })
    }
}

struct LessonRenderer: View {
    let blocks: [LessonBlock]
    var boardMode: LessonBoardMode = .inline

    var body: some View {
        // Razdelnik ispred naslova se ne crta: serifni naslov sa razmakom već deli celine.
        let shown = blocks.indices.filter { i in
            !(blocks[i] == .divider && i + 1 < blocks.count && blocks[i + 1].isHeading)
        }
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(shown.enumerated()), id: \.element) { n, index in
                view(for: blocks[index], at: index)
                    .padding(.top, n == 0 ? 0 : gap(before: blocks[shown[n - 1]], after: blocks[index]))
            }
        }
    }

    private func gap(before prev: LessonBlock, after cur: LessonBlock) -> CGFloat {
        // Posle vežbe: „Ponovo" ne sme da se nasloni na sledeći naslov.
        if case .inline = boardMode, case .exercise = prev { return 28 }
        if cur.isHeading { return DS.Space.xl }
        if cur == .divider || prev == .divider { return DS.Space.xl }
        if prev.isHeading { return DS.Space.s + 2 }
        if cur.carriesBoard || prev.carriesBoard { return 20 }
        if case .paragraph = prev, case .paragraph = cur { return DS.Space.m }
        return DS.Space.l
    }

    @ViewBuilder
    private func view(for block: LessonBlock, at index: Int) -> some View {
        if block.carriesBoard, case .markers(let active) = boardMode {
            LessonBoardMarker(block: block, isActive: active == index)
                .background(GeometryReader { g in
                    Color.clear.preference(key: LessonMarkerYKey.self,
                                           value: [index: g.frame(in: .named("lessonScroll")).minY])
                })
        } else {
            content(for: block)
        }
    }

    @ViewBuilder
    private func content(for block: LessonBlock) -> some View {
        switch block {
        case .heading(let text, _):
            L_SectionHeader(title: text)

        case .paragraph(let text):
            L_Para(text)

        case .bullets(let items):
            VStack(alignment: .leading, spacing: DS.Space.m) {
                ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                    L_Bullet(icon: item.icon,
                             color: Self.bulletColor(item.style),
                             title: item.title, text: item.text)
                }
            }

        case .box(let style, let icon, let title, let text):
            L_Box(icon: icon, color: Self.boxColor(style), title: title, text: text,
                  isBoxed: style != .info)

        case .quote(let text, let author):
            L_Box(icon: "quote.opening", color: DS.accent, title: author, text: text, isBoxed: false)

        case .pieceRow(let piece, let name, let count):
            if let type = Self.pieceType(lessonKey: piece) {
                L_PieceRow(type: type, name: name, count: count)
            } else {
                LessonBlockError(message: "Nepoznata figura '\(piece)' u redu '\(name)'")
            }

        case .numberedRule(let number, let title, let text):
            L_NumberedRule(number: number, title: title, text: text)

        case .pieceValueTable(let rows):
            L_PieceValueTable(rows: rows)

        case .divider:
            Rectangle().fill(DS.line).frame(height: 1)

        case .board, .explorer, .exercise:
            LessonBoardBlock(block: block)
        }
    }

    /// Neutralna stavka nabrajanja je `inkMuted`, ne `accent` (spec § 3: accent
    /// samo za ono što se tapa). Pravilo/upozorenje nose značenje.
    static func bulletColor(_ style: BoxStyle?) -> Color {
        switch style {
        case .rule:          return DS.warning
        case .warning:       return DS.danger
        case .info, .none:   return DS.inkMuted
        }
    }

    static func boxColor(_ style: BoxStyle) -> Color {
        switch style {
        case .rule:    return DS.warning
        case .warning: return DS.danger
        case .info:    return DS.accent
        }
    }

    // Namerno NEMA `default: return .king`. Tipfeler u JSON-u ("knght") bi tako
    // nacrtao Kralja — tiha rupa, tacno ono sto `LessonBlockError` postoji da
    // sprecava. Vraca `nil`, pozivalac prijavljuje.
    static func pieceType(lessonKey raw: String) -> PieceType? {
        switch raw {
        case "pawn":   return .pawn
        case "knight": return .knight
        case "bishop": return .bishop
        case "rook":   return .rook
        case "queen":  return .queen
        case "king":   return .king
        default:       return nil
        }
    }
}

/// Blok sa tablom — isti crtež u toku teksta i u desnoj koloni na iPad-u.
struct LessonBoardBlock: View {
    let block: LessonBlock

    var body: some View {
        switch block {
        case .board(let fen, let caption, let interactive):
            // Interaktivna tabla u lekciji jos nije implementirana. Tiho crtanje
            // staticne bi dalo mrtvu tablu bez ijednog traga.
            if interactive {
                LessonBlockError(message: "Interaktivna tabla još nije podržana: '\(caption)'")
            } else {
                LessonStaticBoard(fen: fen, caption: caption)
            }
        case .explorer:
            LessonPieceExplorer()
        case .exercise(let spec):
            exerciseView(spec)
        default:
            EmptyView()
        }
    }

    @ViewBuilder
    private func exerciseView(_ spec: ExerciseSpec) -> some View {
        switch spec.kind {
        case .vsEngine:
            // `startFEN` je kod vsEngine obavezan; prazan string bi dao praznu
            // tablu, pa se blok preskače uz vidljivu poruku umesto tihe rupe.
            if let fen = spec.startFEN {
                MateExerciseCard(fen: fen, title: spec.title, hint: spec.hint)
            } else {
                LessonBlockError(message: "Vežba '\(spec.title)' nema startFEN")
            }

        case .scripted:
            if let moves = spec.uciMoves {
                if let mateIn = spec.mateIn {
                    if let fen = spec.startFEN {
                        MatePuzzleCard(fen: fen, moves: moves, title: spec.title,
                                       hint: spec.hint, icon: spec.icon,
                                       accentColor: DS.accent, mateIn: mateIn,
                                       solvedMessage: spec.solvedMessage,
                                       wrongMessage: spec.wrongMessage,
                                       playingPrompt: spec.playingPrompt)
                    } else {
                        LessonBlockError(message: "Zadatak '\(spec.title)' ima mateIn ali nema startFEN")
                    }
                } else {
                    OpeningExerciseCard(line: OpeningLine(
                        name: spec.title, uciMoves: moves, hint: spec.hint,
                        icon: spec.icon, accentColor: DS.accent,
                        solvedMessage: spec.solvedMessage ?? Loc("Bravo! Otvaranje savladano! ✓"),
                        wrongMessage:  spec.wrongMessage  ?? Loc("Pogrešan potez — pokušaj ponovo."),
                        playingPrompt: spec.playingPrompt,
                        startFEN: spec.startFEN))
                }
            } else {
                LessonBlockError(message: "Vežba '\(spec.title)' nema uciMoves")
            }
        }
    }
}

/// Oznaka bloka sa tablom u levoj koloni (iPad pejzaž). Trenutna nosi izgled
/// izabranog reda (`selectionTint` preko `surface`, tekst `accent`).
struct LessonBoardMarker: View {
    let block: LessonBlock
    let isActive: Bool

    var body: some View {
        let (icon, title): (String, String) = {
            switch block {
            case .exercise(let spec):         return (spec.icon, spec.title)
            case .board(_, let caption, _):   return ("square.grid.3x3.fill", caption)
            default:                          return ("hand.point.up.left.fill", Loc("Istraživač figura"))
            }
        }()
        let tint = isActive ? DS.accent : DS.ink
        HStack(spacing: DS.Space.s) {
            LessonSymbolView(name: icon, color: tint, font: .dsBody)
            Text(title)
                .font(.dsBody.weight(.medium))
                .foregroundStyle(tint)
                .frame(maxWidth: .infinity, alignment: .leading)
            DSIcon("desno", size: 18)
                .foregroundStyle(isActive ? DS.accent : DS.inkMuted)
        }
        .padding(DS.Space.m)
        .frame(minHeight: 44)
        .background(isActive ? DS.selectionTint : Color.clear,
                    in: RoundedRectangle(cornerRadius: DS.Radius.m, style: .continuous))
        .background(DS.surface, in: RoundedRectangle(cornerRadius: DS.Radius.m, style: .continuous))
    }
}

/// SF simbol ili tekstualni glif iz `LessonSymbol.resolve` (spec § 9).
struct LessonSymbolView: View {
    let name: String
    let color: Color
    let font: Font

    var body: some View {
        switch LessonSymbol.resolve(name) {
        case .sf(let sf):
            Image(systemName: sf).font(font).foregroundStyle(color)
        case .glyph(let g):
            // Unicode figura je sitnija od SF simbola iste veličine; skaliranje
            // ne menja visinu reda.
            Text(g).font(font).foregroundStyle(color).scaleEffect(1.5)
        }
    }
}

/// Vidljiva poruka umesto tihe rupe kad je blok nepotpun. Sadržaj je van koda,
/// pa greška u JSON-u ne sme da se izgubi bez traga.
struct LessonBlockError: View {
    let message: String
    var body: some View {
        Text(message)
            .font(.dsCaption)
            .foregroundStyle(DS.danger)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// MARK: - Static Board
// ─────────────────────────────────────────────────────────────────────────────

struct LessonStaticBoard: View {
    let fen: String
    let caption: String

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.s) {
            if let state = GameState.fromFEN(fen) {
                BoardView(
                    board:            state.board,
                    isFlipped:        false,
                    selectedPosition: nil,
                    legalMoves:       [],
                    lastMove:         nil,
                    animatingPiece:   nil,
                    flyingCapture:    nil,
                    playerColor:      .white,
                    isPlayerTurn:     false,
                    allowsStyleSwipe: false,
                    onTap:            { _ in }
                )
                .aspectRatio(1, contentMode: .fit)
                .allowsHitTesting(false)
                .modifier(LessonBoardCap(rounded: true))
                .frame(maxWidth: .infinity)
            } else {
                LessonBlockError(message: "Neispravan FEN: \(fen)")
            }
            if !caption.isEmpty {
                Text(caption)
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// MARK: - Piece Explorer
// ─────────────────────────────────────────────────────────────────────────────

/// Interaktivni „sandbox" iz lekcije 1. Spec § 9 „Čipovi figura": izabrani
/// `accent` + `onAccent` (8,53 / 8,53), ostali `fill` + `ink` (13,74 / 13,08) —
/// ranije sistemske sive (labele 3,0 ✕). Kartica čipova je obična kartica sa
/// `Space.m` unutra.
struct LessonPieceExplorer: View {

    /// Jedan `LearnViewModel` živi u `ContentView`-u i `PathView` ga ubacuje u
    /// okruženje (vidi PathView).
    @Environment(LearnViewModel.self) private var vm
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.m) {
            piecePicker
            BoardView(
                board:            vm.board,
                isFlipped:        false,
                selectedPosition: vm.selectedPosition,
                legalMoves:       vm.legalMoves,
                lastMove:         vm.lastMove,
                animatingPiece:   vm.animatingPiece,
                flyingCapture:    vm.flyingCapture,
                playerColor:      .white,
                isPlayerTurn:     true,
                allowsStyleSwipe: false,
                onTap:            { vm.tap(position: $0) }
            )
            .modifier(LessonBoardCap())
            .frame(maxWidth: .infinity)

            let scenarios = vm.availableScenarios
            if !scenarios.isEmpty {
                VStack(alignment: .leading, spacing: DS.Space.s) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(Loc("Specijalna pravila"))
                            .font(.dsReading.weight(.semibold))
                            .foregroundStyle(DS.ink)
                            .accessibilityAddTraits(.isHeader)
                        Text(Loc("— izaberi i istraži na tabli"))
                            .font(.dsFootnote)
                            .foregroundStyle(DS.inkMuted)
                    }
                    let layout = typeSize.isAccessibilitySize
                        ? AnyLayout(VStackLayout(spacing: DS.Space.s))
                        : AnyLayout(HStackLayout(spacing: DS.Space.s))
                    layout {
                        ForEach(scenarios, id: \.self) { s in
                            let active = vm.activeScenario == s
                            Button {
                                withAnimation(.easeInOut(duration: 0.2)) {
                                    vm.toggleScenario(s)
                                }
                            } label: {
                                chip(active: active) { Text(s.label) }
                            }
                            .buttonStyle(.plain)
                            .accessibilityAddTraits(active ? .isSelected : [])
                        }
                    }
                }
            }

            HStack(spacing: DS.Space.xs) {
                Image(systemName: "hand.point.up.left").font(.dsLabel)
                    .accessibilityHidden(true)
                Text(Loc("Tapni figuru da je promeniš · Tapni polje da je premestiš"))
                    .font(.dsFootnote)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .foregroundStyle(DS.inkMuted)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    /// Kapsula za izbor: izabrana `accent`, ostale `surface`.
    private func chip(active: Bool, @ViewBuilder label: () -> some View) -> some View {
        HStack(spacing: 6) { label() }
            .font(.dsBody.weight(.semibold))
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            .foregroundStyle(active ? DS.onAccent : DS.ink)
            .padding(.horizontal, DS.Space.s)
            .padding(.vertical, DS.Space.xs)
            .frame(maxWidth: .infinity, minHeight: 44)
            .background(active ? DS.accent : DS.surface, in: Capsule())
            .contentShape(Capsule())
    }

    private var piecePicker: some View {
        let pieces: [PieceType] = [.pawn, .knight, .bishop, .rook, .queen, .king]
        let columns = Array(repeating: GridItem(.flexible(), spacing: DS.Space.s),
                            count: typeSize.isAccessibilitySize ? 2 : 3)
        return LazyVGrid(columns: columns, spacing: DS.Space.s) {
            ForEach(pieces, id: \.self) { piece in
                let sel = vm.selectedPieceType == piece
                Button {
                    withAnimation(.easeInOut(duration: 0.15)) {
                        vm.select(piece: piece)
                    }
                } label: {
                    chip(active: sel) {
                        PieceImageView(piece: ChessPiece(type: piece, color: .white))
                            .frame(width: 22, height: 22)
                            .accessibilityHidden(true)
                        Text(piece.srbName)
                    }
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(sel ? .isSelected : [])
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// MARK: - Reusable Lesson Components
// ─────────────────────────────────────────────────────────────────────────────

/// Naslov sekcije: serif 25, bez ikonice.
struct L_SectionHeader: View {
    let title: String

    var body: some View {
        Text(title)
            .font(.dsSerif(25, relativeTo: .title2))
            .foregroundStyle(DS.ink)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityAddTraits(.isHeader)
    }
}

/// Parsira inline Markdown (**podebljano**, *kurziv*) u tekstu koji iz JSON-a
/// stize vec na izabranom jeziku. `Text(String)` ne parsira Markdown — parsira
/// ga samo `Text(LocalizedStringKey)`, sto bi ovde znacilo trazenje sadrzaja
/// lekcije po katalogu prevoda, a on od Faze 3 nosi samo interfejs.
fileprivate func mdText(_ localized: String) -> Text {
    if let attributed = try? AttributedString(
        markdown: localized,
        options: AttributedString.MarkdownParsingOptions(
            interpretedSyntax: .inlineOnlyPreservingWhitespace
        )
    ) {
        return Text(attributed)
    }
    return Text(localized)
}

/// Telo lekcije: `dsReading` (16,5), prored 1,5, `ink`.
fileprivate struct LessonBodyText: View {
    let text: String
    /// Dodatak do visine reda 1,5; raste sa tekstom.
    @ScaledMetric(relativeTo: .body) private var spacing: CGFloat = 5
    /// `dsReading` se računa pri crtanju, pa pogled mora da prati veličinu teksta.
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        mdText(text)
            .font(.dsReading)
            .lineSpacing(spacing)
            .foregroundStyle(DS.ink)
            .fixedSize(horizontal: false, vertical: true)
    }
}

/// Naslov stavke (nabrajanje, pravilo, kutija).
fileprivate struct LessonItemTitle: View {
    let text: String
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        Text(text)
            .font(.dsReading.weight(.semibold))
            .foregroundStyle(DS.ink)
            .fixedSize(horizontal: false, vertical: true)
    }
}

struct L_Para: View {
    let text: String
    init(_ text: String) { self.text = text }

    var body: some View {
        LessonBodyText(text: text)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Stavka nabrajanja: ikona, naslov i telo lekcije.
struct L_Bullet: View {
    let icon: String
    let color: Color
    let title: String
    let text: String

    var body: some View {
        HStack(alignment: .top, spacing: DS.Space.m) {
            LessonSymbolView(name: icon, color: color, font: .dsBody)
                .frame(minWidth: 20)
                .padding(.top, 2)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                LessonItemTitle(text: title)
                LessonBodyText(text: text)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

/// Pravilo i upozorenje: kutija u boji (10 % preko `surface`). Info i citat
/// (`isBoxed: false`): bez kutije, tanka linija levo. Uslovi razdvojeni sa „ · "
/// (rokada) se crtaju kao lista sa tačkama.
struct L_Box: View {
    let icon: String
    let color: Color
    let title: String
    let text: String
    var isBoxed = true

    var body: some View {
        let items = LessonLabels.boxItems(text)
        VStack(alignment: .leading, spacing: DS.Space.s) {
            HStack(spacing: DS.Space.s) {
                LessonSymbolView(name: icon, color: color, font: .dsBody.weight(.semibold))
                    .accessibilityHidden(true)
                LessonItemTitle(text: title)
            }
            if items.count > 1 {
                VStack(alignment: .leading, spacing: DS.Space.xs) {
                    ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                        HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                            Text("•").font(.dsBody).foregroundStyle(DS.ink)
                                .accessibilityHidden(true)
                            LessonBodyText(text: item)
                        }
                    }
                }
            } else {
                LessonBodyText(text: text)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(isBoxed ? 14 : 0)
        .padding(.leading, isBoxed ? 0 : 14)
        .background {
            if isBoxed {
                RoundedRectangle(cornerRadius: DS.Radius.m, style: .continuous)
                    .fill(DS.surface)
                    .overlay(
                        RoundedRectangle(cornerRadius: DS.Radius.m, style: .continuous)
                            .fill(color.opacity(0.1))
                    )
            }
        }
        .overlay(alignment: .leading) {
            if !isBoxed {
                Rectangle().fill(color).frame(width: 2)
            }
        }
    }
}

/// Red figure: naziv serifom, „× 2" iz JSON-a kao „2 po strani".
struct L_PieceRow: View {
    let type: PieceType
    let name: String
    let count: String

    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        // Na veličinama za pristupačnost ime i broj idu jedno ispod drugog, inače se ime lomi usred reči.
        let layout = typeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: DS.Space.s))
            : AnyLayout(HStackLayout(spacing: DS.Space.m))
        layout {
            PieceImageView(piece: ChessPiece(type: type, color: .white))
                .frame(width: 36, height: 36)
                .accessibilityHidden(true)
            Text(name)
                .font(.dsSection)
                .foregroundStyle(DS.ink)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            if !typeSize.isAccessibilitySize { Spacer(minLength: DS.Space.s) }
            Text(LessonLabels.perSideCount(count).map { LocF("%lld po strani", $0) } ?? count)
                .font(.dsCaption.weight(.medium))
                .foregroundStyle(DS.inkMuted)
                .padding(.horizontal, DS.Space.s).padding(.vertical, 3)
                .background(DS.fill, in: RoundedRectangle(cornerRadius: DS.Radius.m, style: .continuous))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Numerisano pravilo: broj u krugu `fill` u `ink` (statičan broj nije `accent`).
struct L_NumberedRule: View {
    let number: Int
    let title: String
    let text: String

    var body: some View {
        HStack(alignment: .top, spacing: DS.Space.m) {
            Text("\(number)")
                .font(.dsBody.weight(.bold))
                .foregroundStyle(DS.ink)
                .padding(DS.Space.xs)
                .frame(minWidth: 28, minHeight: 28)
                .background(DS.fill, in: Circle())
            VStack(alignment: .leading, spacing: 2) {
                LessonItemTitle(text: title)
                LessonBodyText(text: text)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

/// Tabela vrednosti: zaglavlje i redovi razdvojeni tankom linijom, bez kartice.
/// Kraljevo „∞" je „neprocenjiv". Oznake bodova („1 bod" / „3 boda") su lekcijski
/// tekst koji je OSTAO u katalogu prevoda.
struct L_PieceValueTable: View {
    let rows: [PieceValueRow]

    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(Loc("Figura"))
                Spacer()
                Text(Loc("Vrednost"))
            }
            .font(.dsCaption.weight(.medium))
            .foregroundStyle(DS.inkMuted)
            .padding(.bottom, DS.Space.s)

            ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                Rectangle().fill(DS.line).frame(height: 1)
                HStack(spacing: DS.Space.m) {
                    // Nepoznat kljuc daje vidljivu poruku umesto tiho nacrtanog Kralja.
                    if let type = LessonRenderer.pieceType(lessonKey: row.piece) {
                        PieceImageView(piece: ChessPiece(type: type, color: .white))
                            .frame(width: 32, height: 32)
                            .accessibilityHidden(true)
                    } else {
                        Image(systemName: "questionmark.square.dashed")
                            .frame(width: 32, height: 32)
                            .foregroundStyle(DS.danger)
                    }
                    // Na veličinama za pristupačnost vrednost ide ispod imena, inače se reči lome.
                    let layout = typeSize.isAccessibilitySize
                        ? AnyLayout(VStackLayout(alignment: .leading, spacing: 2))
                        : AnyLayout(HStackLayout(spacing: DS.Space.s))
                    layout {
                        Text(row.name)
                            .font(.dsBody)
                        if !typeSize.isAccessibilitySize { Spacer(minLength: 0) }
                        Text(row.valueLabel ?? Self.valueLabel(row.value))
                            .font(.dsBody.weight(.medium).monospacedDigit())
                    }
                    .foregroundStyle(DS.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .frame(minHeight: 48)
                .accessibilityElement(children: .combine)
            }
            Rectangle().fill(DS.line).frame(height: 1)
        }
        .frame(maxWidth: .infinity)
    }

    /// `valueLabel` je vec preveden (dolazi iz JSON-a), ali ga nijedna isporucena
    /// lekcija ne zadaje. Fallback radi za 1/3/5/9/∞.
    /// Ključevi su LITERALI (kao Android `valueUnitLabel`), da ih test kataloga vidi.
    static func valueLabel(_ value: String) -> String {
        switch value {
        case "1": return Loc("1 bod")
        case "3": return Loc("3 boda")
        case "5": return Loc("5 boda")
        case "9": return Loc("9 bodova")
        case "∞": return Loc("neprocenjiv")
        default:  return value
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// MARK: - Kartice vežbi
//
// Vežba je naslov, uputstvo, tabla i status, bez kartice. Okvir se crta samo za
// ishod (`success` / `danger`), a tamo gde tabla ide do ivica ekrana ni tada: ishod
// nose ikona i tekst statusa i kvačica uz naslov.
// ─────────────────────────────────────────────────────────────────────────────

private struct ExerciseHeader: View {
    let title: String
    let hint: String
    let solved: Bool
    var badge: String? = nil
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        HStack(alignment: .top, spacing: DS.Space.s) {
            VStack(alignment: .leading, spacing: 2) {
                let layout = typeSize.isAccessibilitySize
                    ? AnyLayout(VStackLayout(alignment: .leading, spacing: 2))
                    : AnyLayout(HStackLayout(spacing: DS.Space.s))
                layout {
                    Text(title)
                        .font(.dsReading.weight(.semibold))
                        .foregroundStyle(DS.ink)
                        .fixedSize(horizontal: false, vertical: true)
                        .accessibilityAddTraits(.isHeader)
                    if let badge {
                        Text(badge)
                            .font(.dsLabel.weight(.bold))
                            .foregroundStyle(DS.ink)
                            .fixedSize()
                            .padding(.horizontal, DS.Space.s).padding(.vertical, 2)
                            .background(DS.fill, in: Capsule())
                    }
                }
                Text(hint)
                    .font(.dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            // Mesto kvačice je zauzeto od početka, da se naslov ne prelama i tabla
            // ne pomera pri rešavanju.
            DSIcon("kvacica", size: 22)
                .foregroundStyle(DS.success)
                .opacity(solved ? 1 : 0)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(Loc("Rešeno"))
                .accessibilityHidden(!solved)
        }
    }
}

private struct ExerciseFooter<Leading: View>: View {
    let status: String
    let statusColor: Color
    var tone: DSInstructionTone = .hint
    let onReset: () -> Void
    @ViewBuilder var leading: Leading
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        if typeSize.isAccessibilitySize {
            VStack(alignment: .leading, spacing: DS.Space.s) {
                statusRow
                resetButton
            }
        } else {
            HStack(spacing: DS.Space.s) {
                statusRow
                resetButton
            }
        }
    }

    private var statusRow: some View {
        HStack(spacing: DS.Space.s) {
            leading
            // Ishod se prepoznaje i bez boje.
            if let icon = tone.icon {
                DSIcon(icon, size: 18)
                    .foregroundStyle(tone.iconColor)
            }
            Text(tone.icon == nil ? status : LessonLabels.withoutTrailingMark(status))
                .font(.dsFootnote.weight(.medium))
                .foregroundStyle(statusColor)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(minHeight: 44)
    }

    private var resetButton: some View {
        Button {
            withAnimation(.easeInOut(duration: 0.15)) { onReset() }
        } label: {
            HStack(spacing: 6) {
                DSIcon("ponovo", size: 18)
                Text(Loc("Ponovo"))
            }
            .font(.dsFootnote.weight(.semibold))
            .foregroundStyle(DS.ink)
            .padding(.horizontal, DS.Space.l)
            .padding(.vertical, DS.Space.s)
            .frame(minHeight: 44)
            .background(DS.surface, in: Capsule())
            .contentShape(Capsule())
        }
        .buttonStyle(DSPressableButtonStyle())
        .fixedSize()
    }
}

/// Okvir ishoda, izvan kolone da sadržaj ne bude uvučen. `nil` = vežba je u toku.
private struct ExerciseOutcome: ViewModifier {
    let border: Color?
    @Environment(\.lessonBoardBleed) private var bleed

    func body(content: Content) -> some View {
        content.overlay {
            if let border, bleed == 0 {
                RoundedRectangle(cornerRadius: DS.Radius.m, style: .continuous)
                    .strokeBorder(border, lineWidth: 1)
                    .padding(-DS.Space.m)
                    .allowsHitTesting(false)
            }
        }
    }
}

private extension View {
    func exerciseOutcome(_ border: Color?) -> some View {
        modifier(ExerciseOutcome(border: border))
    }

    /// Lekcijska tabla: granica iz okruženja, centrirana.
    func lessonBoardFrame() -> some View {
        self
            .aspectRatio(1, contentMode: .fit)
            .modifier(LessonBoardCap(rounded: true))
            .frame(maxWidth: .infinity)
    }
}

extension OpeningPhase {
    fileprivate var tone: DSInstructionTone {
        switch self {
        case .solved:    return .solved
        case .wrongMove: return .wrong
        case .playing:   return .hint
        }
    }

    fileprivate var color: Color {
        switch self {
        case .solved:    return DS.success
        case .wrongMove: return DS.danger
        case .playing:   return DS.ink
        }
    }

    fileprivate var border: Color? { self == .playing ? nil : color }
}

// MARK: - Mate Puzzle Card

struct MatePuzzleCard: View {

    let mateIn: Int         // 1 or 2 (for badge display)

    @State private var vm: OpeningExerciseViewModel

    /// Poruke su parametri, ne konstante: sadrzaj je od Faze 3 u JSON-u.
    init(fen: String, moves: [String], title: String, hint: String,
         icon: String, accentColor: Color, mateIn: Int,
         solvedMessage: String? = nil, wrongMessage: String? = nil,
         playingPrompt: String? = nil) {
        self.mateIn = mateIn
        let line = OpeningLine(
            name: title,
            uciMoves: moves,
            hint: hint,
            icon: icon,
            accentColor: accentColor,
            solvedMessage: solvedMessage ?? Loc("Sjajno! Mat pronađen! 🏆"),
            wrongMessage:  wrongMessage  ?? Loc("Nije to — traži pravi ključni potez!"),
            playingPrompt: playingPrompt ?? (mateIn == 1
                ? Loc("Pronađi mat u 1 potezu!")
                : Loc("Pronađi ključni potez!")),
            startFEN: fen
        )
        _vm = State(initialValue: OpeningExerciseViewModel(line: line))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.m) {
            ExerciseHeader(title: vm.line.name, hint: vm.line.hint,
                           solved: vm.phase == .solved,
                           badge: LocF("Mat u %lld", mateIn))

            BoardView(
                board:            vm.gameState.board,
                isFlipped:        false,
                selectedPosition: vm.selectedPosition,
                legalMoves:       vm.legalMovesForSelected,
                lastMove:         vm.lastMove,
                animatingPiece:   vm.animatingPiece,
                flyingCapture:    nil,
                playerColor:      .white,
                isPlayerTurn:     vm.isPlayerTurn,
                allowsStyleSwipe: false,
                onTap:            { vm.tap(position: $0) }
            )
            .lessonBoardFrame()

            ExerciseFooter(status: vm.statusMessage, statusColor: vm.phase.color,
                           tone: vm.phase.tone, onReset: { vm.reset() }) { EmptyView() }
        }
        .exerciseOutcome(vm.phase.border)
        .animation(.easeInOut(duration: 0.2), value: vm.phase)
    }
}

// MARK: - Opening Exercise Card

struct OpeningExerciseCard: View {

    let line: OpeningLine

    @State private var vm: OpeningExerciseViewModel

    init(line: OpeningLine) {
        self.line = line
        _vm = State(initialValue: OpeningExerciseViewModel(line: line))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.m) {
            ExerciseHeader(title: line.name, hint: line.hint,
                           solved: vm.phase == .solved)

            BoardView(
                board:           vm.gameState.board,
                isFlipped:       false,
                selectedPosition: vm.selectedPosition,
                legalMoves:      vm.legalMovesForSelected,
                lastMove:        vm.lastMove,
                animatingPiece:  vm.animatingPiece,
                flyingCapture:   nil,
                playerColor:     .white,
                isPlayerTurn:    vm.isPlayerTurn,
                allowsStyleSwipe: false,
                onTap:           { vm.tap(position: $0) }
            )
            .lessonBoardFrame()

            ExerciseFooter(status: vm.statusMessage, statusColor: vm.phase.color,
                           tone: vm.phase.tone, onReset: { vm.reset() }) {
                // Pilule napretka: odigrano `success`, preostalo `fill`.
                let whiteMoveCount = (line.uciMoves.count + 1) / 2
                HStack(spacing: 3) {
                    ForEach(0..<whiteMoveCount, id: \.self) { i in
                        let done = i * 2 < vm.movePointer
                        RoundedRectangle(cornerRadius: 2)
                            .fill(done ? DS.success : DS.fill)
                            .frame(width: 18, height: 4)
                    }
                }
            }
        }
        .exerciseOutcome(vm.phase.border)
    }
}

// MARK: - Mate Exercise Card

struct MateExerciseCard: View {

    let fen:   String
    let title: String
    let hint:  String

    @State private var vm: MateExerciseViewModel

    init(fen: String, title: String, hint: String) {
        self.fen   = fen
        self.title = title
        self.hint  = hint
        _vm = State(initialValue: MateExerciseViewModel(fen: fen, title: title, hint: hint))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.m) {
            ExerciseHeader(title: title, hint: hint, solved: vm.isSolved)

            BoardView(
                board:          vm.gameState.board,
                isFlipped:      false,
                selectedPosition: vm.selectedPosition,
                legalMoves:     vm.legalMovesForSelected,
                lastMove:       vm.lastMove,
                animatingPiece: vm.animatingPiece,
                flyingCapture:  nil,
                playerColor:    .white,
                isPlayerTurn:   vm.isPlayerTurn,
                allowsStyleSwipe: false,
                onTap:          { vm.tap(position: $0) }
            )
            .lessonBoardFrame()

            ExerciseFooter(status: vm.statusMessage, statusColor: statusColor,
                           tone: tone, onReset: { vm.reset() }) {
                if vm.isThinking {
                    ProgressView()
                        .progressViewStyle(.circular)
                        .scaleEffect(0.7)
                        .tint(DS.inkMuted)
                }
            }
        }
        .exerciseOutcome(borderColor)
    }

    private var tone: DSInstructionTone {
        if vm.isSolved { return .solved }
        if case .draw = vm.gameState.status { return .problem }
        if case .checkmate(let c) = vm.gameState.status, c == .white { return .wrong }
        return .hint
    }

    private var statusColor: Color {
        if vm.isSolved { return DS.success }
        if case .draw = vm.gameState.status { return DS.warning }
        if case .checkmate(let c) = vm.gameState.status, c == .white { return DS.danger }
        if case .check = vm.gameState.status { return DS.warning }
        // „Na potezu si!" je `ink` (spec § 9).
        return DS.ink
    }

    private var borderColor: Color? {
        if vm.isSolved { return DS.success }
        if case .checkmate(let c) = vm.gameState.status, c == .white { return DS.danger }
        return nil
    }
}
