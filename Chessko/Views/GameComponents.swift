import SwiftUI

// MARK: - Zajedničke komponente (dizajnerski pregled, spec § 18 korak 4)
//
// Jedno mesto za komponente koje dele Igra (§ 5), Zadaci i koraci Puta (§ 7)
// i Analiza (§ 6). Android ima iste u
// `ChesskoAndroid/.../ui/GameComponents.kt` — ista imena uloga, iste vrednosti.
//
//  - `DSIcon`             nacrtana ikona iz kataloga (`ui.<ime>`)
//  - `DSScreenBar`        traka na vrhu ekrana (umesto sistemske)
//  - `DSTitleBar`         naslov sa „zatvori" (Analiza, Podešavanja, igra preko interneta)
//  - `DSPlayerRow`        red igrača / protivnika
//  - `DSTurnHeader`       ko je na potezu, poslednji potez, uzete figure i procena
//  - `MoveRibbon`         jedan red poteza sa strelicama za pregled
//  - `DSPuzzleHeading` / `DSPuzzleStats`  naslov, red ishoda, težina i rejting (Zadaci i koraci)
//  - `GameActionBar`      Vrati · Predaj · Više (`DSActionLabel` deli i igra preko interneta)
//  - `MoveClassBadge`     oznaka klase poteza (★ ! ✓ ?! ? ??)
//  - `DSPrimaryButtonStyle` / `DSSecondaryButtonStyle` / `DSTextButtonStyle`
//  - `DS.selectionTint`   accent 12 % (svetla) / 16 % (tamna) — izabran dan, tekuća vežba
//
// Lista poteza je `MoveHistoryView` (isti fajl kao i ranije).

// MARK: - Izvedena boja izbora

extension DS {
    /// Izabran dan u kalendaru, tekuća vežba u lekciji i izabran potez u Analizi
    /// (u listi poteza na Igri je `warning`, bez podloge): `accent` 12 % (svetla) / 16 % (tamna) preko `surface`
    /// (spec § 2 „Izvedene boje" — nije nov token, računa se iz `accent`-a).
    /// Tekst na njoj je `accent` (7,02 / 4,87).
    static let selectionTint = Color(UIColor { traits in
        let isDark = traits.userInterfaceStyle == .dark
        return UIColor(DS.accent).resolvedColor(with: traits)
            .withAlphaComponent(isDark ? 0.16 : 0.12)
    })
}

// MARK: - Ikona

/// Ikona iz nacrtanog seta (`ui.<ime>` u katalogu, mreža 24, linija 1,5). Boju
/// uzima iz `foregroundStyle`. Dekorativna je: ime radnje daje tekst pored nje ili
/// `accessibilityLabel` dugmeta.
struct DSIcon: View {
    let name: String
    var size: CGFloat = 24

    init(_ name: String, size: CGFloat = 24) {
        self.name = name
        self.size = size
    }

    var body: some View {
        Image("ui." + name)
            .renderingMode(.template)
            .resizable()
            .scaledToFit()
            .frame(width: size, height: size)
            .accessibilityHidden(true)
    }
}

// MARK: - Dugmad

/// Zajednički oblik dugmeta: kapsula, najmanje 46. Tekst prelazi u drugi red umesto
/// da se seče; radijus ostaje 23, pa visoko dugme ne postaje krug.
private struct DSCapsuleLabel: ViewModifier {
    let background: Color
    let foreground: Color
    let isPressed: Bool

    func body(content: Content) -> some View {
        content
            .font(.dsBody.weight(.semibold))
            .foregroundStyle(foreground)
            .multilineTextAlignment(.center)
            .lineLimit(nil)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, DS.Space.l)
            .padding(.vertical, DS.Space.s)
            .frame(maxWidth: .infinity, minHeight: 46)
            .background(background, in: RoundedRectangle(cornerRadius: 23, style: .continuous))
            .contentShape(RoundedRectangle(cornerRadius: 23, style: .continuous))
            .opacity(isPressed ? 0.85 : 1)
    }
}

/// Glavno dugme: kapsula u `accent`, tekst `onAccent`.
struct DSPrimaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.modifier(DSCapsuleLabel(
            background: DS.accent, foreground: DS.onAccent, isPressed: configuration.isPressed))
    }
}

/// Sporedno dugme: kapsula u `surface`, tekst `ink`. Na podlozi koja je i sama
/// `surface` (dijalog, izdvojena kartica) uzima `fill`, inače se ne bi videlo.
struct DSSecondaryButtonStyle: ButtonStyle {
    var onSurface: Bool = false
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.modifier(DSCapsuleLabel(
            background: onSurface ? DS.fill : DS.surface, foreground: DS.ink,
            isPressed: configuration.isPressed))
    }
}

/// Sporedna radnja kao tekst-dugme u `accent` (8,53 / 6,43). „Zatvori"/„Otkaži"
/// nikad u `inkMuted` (spec § 3).
struct DSTextButtonStyle: ButtonStyle {
    var color: Color = DS.accent
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.dsBody.weight(.semibold))
            .foregroundStyle(color)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, minHeight: 44)
            .contentShape(Rectangle())
            .opacity(configuration.isPressed ? 0.6 : 1)
    }
}

/// Dugme bez sistemskog zatamnjenja u onemogućenom stanju — nedostupnost se
/// crta ručno (38 %, spec § 5), pa se ne sme sabrati sa sistemskom.
struct DSPressableButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.opacity(configuration.isPressed ? 0.7 : 1)
    }
}

// MARK: - Traka na vrhu ekrana

/// Traka na vrhu ekrana, 48: radnja levo, naslov, radnja desno. Ikone stoje uz
/// ivicu sadržaja, a dodir je 44. Zamenjuje sistemsku navigacionu traku.
struct DSScreenBar<Leading: View, Title: View, Trailing: View>: View {
    var height: CGFloat = 48
    var horizontalPadding: CGFloat = 18
    @ViewBuilder let leading: () -> Leading
    @ViewBuilder let title: () -> Title
    @ViewBuilder let trailing: () -> Trailing

    var body: some View {
        HStack(spacing: 0) {
            leading()
                .frame(minWidth: 44, minHeight: 44, alignment: .leading)
            Spacer(minLength: 0)
            title()
                .font(.appFont(.callout).weight(.semibold))
                .lineLimit(1)
            Spacer(minLength: 0)
            trailing()
                .frame(minWidth: 44, minHeight: 44, alignment: .trailing)
        }
        .foregroundStyle(DS.ink)
        .padding(.horizontal, horizontalPadding)
        .frame(minHeight: height)
    }
}

/// Traka ekrana koji se otvara preko (Analiza, Podešavanja, igra preko interneta):
/// naslov u sredini kao zaglavlje za čitač ekrana i „zatvori" desno.
struct DSTitleBar: View {
    let title: String
    var onClose: (() -> Void)? = nil
    var height: CGFloat = 48
    var topPadding: CGFloat = DS.Space.s

    var body: some View {
        DSScreenBar(height: height) {
            Color.clear.frame(width: 44, height: 44)
        } title: {
            Text(title)
                // Uz veći tekst dva reda umesto skraćivanja.
                .lineLimit(2)
                .multilineTextAlignment(.center)
                .minimumScaleFactor(0.6)
                // Kao sistemska traka: naslov ne raste preko ovoga, da ostane ceo.
                .dynamicTypeSize(...DynamicTypeSize.accessibility1)
                .accessibilityAddTraits(.isHeader)
        } trailing: {
            if let onClose {
                button("zatvori", label: Loc("Zatvori"), action: onClose, alignment: .trailing)
            } else {
                Color.clear.frame(width: 44, height: 44)
            }
        }
        .padding(.top, topPadding)
    }

    private func button(_ icon: String, label: String, action: @escaping () -> Void,
                        alignment: Alignment) -> some View {
        Button(action: action) {
            DSIcon(icon)
                .frame(width: 44, height: 44, alignment: alignment)
                .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityLabel(label)
    }
}

// MARK: - Red igrača

/// Status u redu igrača — koriste ga ekrani bez `DSTurnHeader`-a (korak Puta, igra
/// preko interneta).
enum PlayerCardStatus: Equatable {
    /// „Na potezu" i tačka `success`. `inCheck`: strana na potezu je u šahu →
    /// „Na potezu · Šah" (šah u `danger`), deo labele reda za čitač ekrana.
    case toMove(inCheck: Bool)
    /// Računar razmišlja — tri tačke.
    case thinking
    /// Kraj partije (mat, predaja, remi).
    case result(String)
}

/// Procena pozicije — logika je u `EvaluationLabel` (`Logic/LocalFormat.swift`,
/// pokrivena `swift test`-om); ovde samo jezik aplikacije.
typealias DSEvaluation = EvaluationLabel

extension EvaluationLabel {
    @MainActor static func make(score: Double, mateIn: Int?) -> EvaluationLabel {
        make(score: score, mateIn: mateIn, languageCode: LocalizationManager.shared.effectiveCode)
    }
}

/// Uzete figure i materijalna prednost („+3") uz desnu ivicu reda.
private struct CapturedSummary: View {
    let color: PieceColor
    let pieces: [ChessPiece]
    let flyingCapture: FlyingCapture?
    let materialAdvantage: Int

    var body: some View {
        if !pieces.isEmpty {
            HStack(spacing: DS.Space.xs) {
                CapturedPiecesView(pieces: pieces, capturedByColor: color, flyingCapture: flyingCapture)
                if materialAdvantage > 0 {
                    Text(verbatim: "+\(materialAdvantage)")
                        .font(.dsCaption.weight(.medium))
                        .monospacedDigit()
                        .foregroundStyle(DS.inkMuted)
                        .fixedSize()
                }
            }
        }
    }
}

/// Red igrača / protivnika: bez kartice. Krug 44 (skakač za računar, kralj svoje
/// boje za ljude), ime, opcioni drugi red (nivo — ako ga nema, red se NE prikazuje),
/// uzete figure u redu imena, sat i strelica kad se red tapa. Onaj ko je na potezu
/// ima `accent` prsten oko kruga.
struct DSPlayerRow: View {
    let color: PieceColor
    let name: String
    var isComputer: Bool = false
    /// Lik umesto računara: njegova figura u krugu.
    var person: HumanOpponent? = nil
    var subtitle: String? = nil
    /// Isti red za čitač ekrana kad kaže više nego što se vidi.
    var subtitleAccessibility: String? = nil
    var status: PlayerCardStatus? = nil
    var isActive: Bool = false
    var materialAdvantage: Int = 0
    var capturedPieces: [ChessPiece] = []
    var flyingCapture: FlyingCapture? = nil
    var showsChevron: Bool = false
    /// Sat partije na vreme (tekst + da li je ispod 10 s). `nil` = bez sata.
    var clock: (text: String, isLow: Bool)? = nil
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        HStack(alignment: .center, spacing: 13) {
            avatar

            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: DS.Space.s) {
                    Text(name)
                        .font(.dsSection)
                        .foregroundStyle(DS.ink)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .layoutPriority(1)
                    Spacer(minLength: 0)
                    CapturedSummary(color: color, pieces: capturedPieces,
                                    flyingCapture: flyingCapture, materialAdvantage: materialAdvantage)
                }
                if let subtitle, !subtitle.isEmpty {
                    Text(subtitle)
                        .font(.dsFootnote)
                        .foregroundStyle(DS.inkMuted)
                        .lineLimit(typeSize.isAccessibilitySize ? 3 : 1)
                        .minimumScaleFactor(0.85)
                        .accessibilityLabel(subtitleAccessibility ?? subtitle)
                }
                statusView
            }

            if let clock {
                Text(clock.text)
                    .font(.dsClock(26))
                    .foregroundStyle(clock.isLow ? DS.danger : (isActive ? DS.ink : DS.inkMuted))
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                    .layoutPriority(1)
            }

            if showsChevron {
                DSIcon("dole", size: 20)
                    .foregroundStyle(DS.inkMuted)
            }
        }
        .frame(minHeight: 44)
        .contentShape(Rectangle())
        .animation(.easeInOut(duration: 0.2), value: isActive)
        .accessibilityElement(children: .combine)
    }

    private var avatar: some View {
        ZStack {
            Circle().fill(DS.surface)
            if let person {
                OpponentAvatar(piece: person.piece, color: color)
            } else if isComputer {
                DSIcon("igra_fill", size: 32)
                    .foregroundStyle(DS.accent)
            } else {
                PieceImageView(piece: ChessPiece(type: .king, color: color))
                    .frame(width: 30, height: 30)
            }
        }
        .frame(width: 44, height: 44)
        .overlay(Circle().strokeBorder(DS.accent, lineWidth: isActive ? 2 : 0))
        .accessibilityHidden(true)
    }

    @ViewBuilder
    private var statusView: some View {
        switch status {
        case .toMove(let inCheck):
            HStack(spacing: 6) {
                Circle()
                    .fill(DS.success)
                    .frame(width: 7, height: 7)
                    .accessibilityHidden(true)
                Text(Loc("Na potezu"))
                    .font(.dsFootnote.weight(.medium))
                    .foregroundStyle(DS.ink)
                if inCheck {
                    Text("· " + Loc("Šah"))
                        .font(.dsFootnote.weight(.semibold))
                        .foregroundStyle(DS.danger)
                }
            }
        case .thinking:
            ThinkingIndicator(isActive: true)
                .padding(.vertical, 6)
                .accessibilityLabel(LocF("%@ razmišlja", name))
        case .result(let text):
            Text(text)
                .font(.dsBody)
                .foregroundStyle(DS.ink)
                .fixedSize(horizontal: false, vertical: true)
        case nil:
            EmptyView()
        }
    }
}

// MARK: - Ko je na potezu

/// Naslov ispod table: ko je na potezu (ili ishod, ili „Potez N od M" u pregledu) i
/// ispod njega poslednji potez. Desno su podaci igrača na dnu table: procena u redu
/// naslova, uzete figure u drugom redu. Drugi red zauzima mesto i dok je prazan, da se
/// ekran ne pomera na prvom potezu.
struct DSTurnHeader: View {
    let title: String
    var subtitle: String = ""
    var inCheck: Bool = false
    var isThinking: Bool = false
    /// Panel na tabletu: veći naslov.
    var large: Bool = false
    var color: PieceColor = .white
    var capturedPieces: [ChessPiece] = []
    var flyingCapture: FlyingCapture? = nil
    var materialAdvantage: Int = 0
    var evaluation: DSEvaluation? = nil
    @Environment(\.dynamicTypeSize) private var typeSize

    private var titleText: Text {
        let base = Text(title).foregroundStyle(DS.ink)
        guard inCheck else { return base }
        return Text("\(base)\(Text(" · " + Loc("Šah")).foregroundStyle(DS.danger))")
    }

    var body: some View {
        VStack(alignment: .leading, spacing: large ? 6 : 2) {
            HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                titleText
                    .font(large ? .dsScreen : .dsSection)
                    .fixedSize(horizontal: false, vertical: true)
                if isThinking {
                    ThinkingIndicator(isActive: true)
                        .accessibilityHidden(true)
                }
                Spacer(minLength: 0)
                if let evaluation {
                    EvaluationChip(evaluation: evaluation)
                }
            }
            HStack(spacing: DS.Space.s) {
                Text(subtitle.isEmpty ? " " : subtitle)
                    .font(large ? .dsBody : .dsFootnote)
                    .foregroundStyle(DS.inkMuted)
                    .lineLimit(typeSize.isAccessibilitySize ? 3 : 1)
                    .minimumScaleFactor(0.85)
                    .layoutPriority(1)
                    .accessibilityHidden(subtitle.isEmpty)
                Spacer(minLength: 0)
                CapturedSummary(color: color, pieces: capturedPieces,
                                flyingCapture: flyingCapture, materialAdvantage: materialAdvantage)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

// MARK: - Red poteza

/// Jedan red poteza ispod naslova: strelice za pregled i poslednja tri poteza (koliko
/// stane). Strelica zove `onSelectMove` sa brojem odigranih poluteza, dodir na poteze
/// otvara celu listu. Android: `MoveRibbon` u `ui/GameComponents.kt`.
struct MoveRibbon: View {
    /// Notacije u redosledu igranja: [beli1, crni1, beli2, crni2, ...]
    let notations: [String]
    /// Broj odigranih poluteza u pregledu; `nil` = živa partija.
    var selectedMoveIndex: Int? = nil
    /// Strelice prate istoriju partije, ne spisak notacija.
    var canStepBackward = false
    var canStepForward = false
    var onBack: () -> Void = {}
    var onForward: () -> Void = {}
    /// `nil`: red samo pokazuje poteze (igra preko interneta — nema pregleda ni liste),
    /// pa nema ni strelica.
    var onOpenList: (() -> Void)? = nil

    private var current: Int { selectedMoveIndex ?? notations.count }

    var body: some View {
        HStack(spacing: 0) {
            if let onOpenList {
                arrow("levo", label: Loc("Prethodni"), enabled: canStepBackward, action: onBack)

                Button(action: onOpenList) { strip }
                    .buttonStyle(DSPressableButtonStyle())
                    .disabled(notations.isEmpty)
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(Loc("Potezi"))
                    .accessibilityValue(currentLabel)
                    .accessibilityAddTraits(.isButton)

                arrow("desno", label: Loc("Sledeći"), enabled: canStepForward, action: onForward)
            } else {
                strip
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(Loc("Potezi"))
                    .accessibilityValue(currentLabel)
            }
        }
        .padding(.horizontal, DS.Space.xs)
        .overlay(alignment: .top) { DS.line.frame(height: 1) }
        .overlay(alignment: .bottom) { DS.line.frame(height: 1) }
        .padding(.vertical, 1)
    }

    private var strip: some View {
        Group {
            if notations.isEmpty {
                Text(Loc("Potezi će se pojaviti ovde"))
                    .foregroundStyle(DS.inkMuted)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            } else {
                ViewThatFits(in: .horizontal) {
                    moves(3)
                    moves(2)
                    moves(1)
                }
                // Jedan ili dva poteza stoje blizu sredine, ne razvučeni do strelica.
                // Granica je VAN `ViewThatFits`-a: na kandidatu bi mu sakrila stvarnu širinu.
                .frame(maxWidth: CGFloat(min(3, (notations.count + 1) / 2)) * 110)
            }
        }
        .font(.dsMoves)
        // Jedan red: preko ovoga ni jedan potez ne bi stao u širinu.
        .dynamicTypeSize(...DynamicTypeSize.accessibility2)
        .frame(maxWidth: .infinity, minHeight: 44)
        .contentShape(Rectangle())
    }

    private var currentLabel: String {
        guard current > 0, current <= notations.count else {
            return notations.isEmpty ? Loc("Potezi će se pojaviti ovde") : Loc("Početna pozicija")
        }
        let ply = current - 1
        return "\(ply / 2 + 1)\(ply.isMultiple(of: 2) ? "." : "…") \(LocMove(notations[ply]))"
    }

    /// Poslednjih `count` celih poteza do izabranog (na početku partije prvih `count`).
    private func moves(_ count: Int) -> some View {
        let rows = (notations.count + 1) / 2
        let currentRow = max(0, current - 1) / 2
        let last = min(rows - 1, max(currentRow, count - 1))
        let first = max(0, last - count + 1)
        return HStack(spacing: 0) {
            ForEach(Array(first...last), id: \.self) { row in
                if row > first { Spacer(minLength: 14) }
                HStack(spacing: 5) {
                    Text(verbatim: "\(row + 1)")
                        .foregroundStyle(DS.inkMuted)
                    move(row * 2)
                    if row * 2 + 1 < notations.count { move(row * 2 + 1) }
                }
                .fixedSize()
            }
        }
        .padding(.horizontal, DS.Space.s)
    }

    private func move(_ ply: Int) -> some View {
        let isCurrent = ply == current - 1
        return Text(LocMove(notations[ply]))
            .fontWeight(isCurrent ? .bold : .medium)
            .foregroundStyle(isCurrent ? DS.warning : DS.ink)
    }

    private func arrow(_ icon: String, label: String, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            DSIcon(icon, size: 20)
                .foregroundStyle(DS.inkMuted)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.38)
        .accessibilityLabel(label)
    }
}

/// Četiri radnje pregleda partije za ekran sa punom listom poteza (pejzaž, tablet):
/// početak, prethodni, sledeći, kraj.
struct MoveStepControls: View {
    let canStepBackward: Bool
    let canStepForward: Bool
    let onStart: () -> Void
    let onBack: () -> Void
    let onForward: () -> Void
    let onEnd: () -> Void

    var body: some View {
        HStack(spacing: 0) {
            button(Loc("Početna pozicija"), enabled: canStepBackward, action: onStart) {
                MoveEdgeIcon(toEnd: false)
            }
            button(Loc("Prethodni"), enabled: canStepBackward, action: onBack) { DSIcon("levo", size: 20) }
            button(Loc("Sledeći"), enabled: canStepForward, action: onForward) { DSIcon("desno", size: 20) }
            button(Loc("Kraj"), enabled: canStepForward, action: onEnd) {
                MoveEdgeIcon(toEnd: true)
            }
        }
    }

    private func button<Icon: View>(_ label: String, enabled: Bool, action: @escaping () -> Void,
                                    @ViewBuilder icon: () -> Icon) -> some View {
        Button(action: action) {
            icon()
                .foregroundStyle(DS.ink)
                .frame(maxWidth: .infinity, minHeight: 44)
                .frame(minWidth: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.38)
        .accessibilityLabel(label)
    }
}

/// „Na početak" / „na kraj": strelica iz seta i linija uz nju (set nema taj crtež).
struct MoveEdgeIcon: View {
    let toEnd: Bool

    var body: some View {
        HStack(spacing: -3) {
            if !toEnd { bar }
            DSIcon(toEnd ? "desno" : "levo", size: 20)
            if toEnd { bar }
        }
        .accessibilityHidden(true)
    }

    private var bar: some View {
        Capsule().frame(width: 1.5, height: 12)
    }
}

/// Procena: `fill` + ivica `line` + `ink`; mat nosi zlatnu oznaku
/// (`#FFD700`) na fiksnoj tamnoj podlozi `#1E293B` sa ivicom `white@18%` —
/// preslikan Android fiksni element (§ 0 „zlatna oznaka mata", `GameComponents.kt`
/// `EvaluationChip`), pa su fiksne hex vrednosti ovde dozvoljene.
private struct EvaluationChip: View {
    let evaluation: DSEvaluation

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 6, style: .continuous)
        Text(evaluation.text)
            .font(.dsCaption.weight(.bold))
            .monospacedDigit()
            .foregroundStyle(evaluation.isMate ? Color(hex: "#FFD700") : DS.ink)
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(evaluation.isMate ? Color(hex: "#1E293B") : DS.fill, in: shape)
            .overlay(shape.strokeBorder(evaluation.isMate ? Color.white.opacity(0.18) : DS.line, lineWidth: 1))
    }
}

// MARK: - Okvir uputstva

enum DSInstructionTone: Hashable {
    /// `problem` = zadatak ili korak nije dostupan.
    case hint, wrong, solved, solution, problem

    /// Ikona ishoda iz nacrtanog seta; uputstvo je bez nje.
    var icon: String? {
        switch self {
        case .hint:     return nil
        case .wrong:    return "zatvori"
        case .solved:   return "kvacica"
        case .solution: return "oko"
        case .problem:  return "info"
        }
    }

    var iconColor: Color {
        switch self {
        case .hint:     return DS.inkMuted
        case .wrong:    return DS.danger
        case .solved:   return DS.success
        case .solution, .problem: return DS.warning
        }
    }
}

// MARK: - Zadaci i koraci

/// Red ispod naslova zadatka: ko je na potezu, ili ishod.
struct DSPuzzleStatus: Hashable {
    let text: String
    var tone: DSInstructionTone = .hint
}

/// Teme koje mogu u naslov: matovi i motivi. Faza partije, dužina i ocena pozicije
/// („Kratko", „Prednost") ne kažu šta se traži, pa ne ulaze.
private let puzzleTitleThemes: Set<String> = [
    "mateIn1", "mateIn2", "mateIn3", "mateIn4", "mateIn5", "mate", "fork", "pin", "skewer",
    "sacrifice", "discoveredAttack", "deflection", "defensiveMove", "queensideAttack", "kingsideAttack",
]

/// Naslov zadatka po njegovim temama (spec, ekran 2).
func dsPuzzleTitle(themes: [String]) -> String {
    switch puzzleTitleTheme(themes: themes, known: puzzleTitleThemes) {
    case "mateIn1":          return Loc("Mat u jednom potezu")
    case "mateIn2":          return Loc("Mat u dva poteza")
    case "mateIn3":          return Loc("Mat u tri poteza")
    case "mateIn4":          return Loc("Mat u četiri poteza")
    case "mateIn5":          return Loc("Mat u pet poteza")
    case "mate":             return Loc("Mat")
    case "fork":             return Loc("Viljuška")
    case "pin":              return Loc("Vezivanje")
    case "skewer":           return Loc("Probod")
    case "sacrifice":        return Loc("Žrtva")
    case "discoveredAttack": return Loc("Otkriveni napad")
    case "deflection":       return Loc("Odvlačenje")
    case "defensiveMove":    return Loc("Odbrana")
    case "queensideAttack":  return Loc("Napad na damu")
    case "kingsideAttack":   return Loc("Napad na kralja")
    default:                 return Loc("Pronađi najbolji potez")
    }
}

/// Naslov (serif 33) i red ispod njega. `reserved` su svi redovi koje ekran može da
/// pokaže: crtaju se nevidljivo, pa visina (i tabla) ostaje ista kad se ishod promeni.
struct DSPuzzleHeading: View {
    /// `nil`: zadatak nije dostupan, pa nema šta da se najavi iznad poruke o grešci.
    let title: String?
    let status: DSPuzzleStatus
    let reserved: [DSPuzzleStatus]
    /// Uska kolona (pejzaž na telefonu) daje naslovu dva reda.
    var titleLines = 1

    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            if let title {
                Text(title)
                    .font(.dsScreen)
                    .foregroundStyle(DS.ink)
                    // Duži naslov se pri običnoj veličini sabija, da tabla ne skače od zadatka do zadatka.
                    .lineLimit(typeSize > .large ? nil : titleLines)
                    .minimumScaleFactor(0.7)
                    .accessibilityAddTraits(.isHeader)
            }

            ZStack(alignment: .topLeading) {
                ForEach(reserved, id: \.self) { line($0).hidden() }
                line(status)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func line(_ status: DSPuzzleStatus) -> some View {
        HStack(spacing: 6) {
            if let icon = status.tone.icon {
                DSIcon(icon, size: 16)
                    .foregroundStyle(status.tone.iconColor)
            }
            Text(status.text)
                .font(.dsFootnote)
                .foregroundStyle(status.tone == .hint ? DS.inkMuted : DS.ink)
                .fixedSize(horizontal: false, vertical: true)
        }
    }
}

/// Težina zadatka i rejting igrača: dva velika broja sa natpisom.
struct DSPuzzleStats: View {
    let rating: Int
    let difficulty: String
    let playerRating: Int

    var body: some View {
        HStack(alignment: .top, spacing: DS.Space.m) {
            column(rating, LocF("Težina, %@",
                                difficulty.lowercased(with: LocalizationManager.shared.locale)))
            column(playerRating, Loc("Tvoj rejting"))
        }
    }

    private func column(_ number: Int, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            // `verbatim`: bez tačke hiljada („1503").
            Text(verbatim: String(number))
                .font(.dsNumber)
                .foregroundStyle(DS.ink)
            Text(label)
                .font(.dsFootnote)
                .foregroundStyle(DS.inkMuted)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
    }
}

/// Ikona i tekst u kapsuli (dugmad ispod table).
struct DSButtonLabel: View {
    let title: String
    let icon: String

    var body: some View {
        HStack(spacing: DS.Space.s) {
            DSIcon(icon, size: 20)
            Text(title)
        }
    }
}

// MARK: - Akciona traka

/// Radnja ispod table: ikona 24 iznad natpisa, bez podloge.
struct DSActionLabel: View {
    let icon: String
    let title: String

    var body: some View {
        VStack(spacing: DS.Space.xs) {
            DSIcon(icon)
            Text(title)
                .font(.dsCaption.weight(.semibold))
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
        .foregroundStyle(DS.ink)
        .frame(maxWidth: .infinity, minHeight: 44)
        .contentShape(Rectangle())
    }
}

/// Akcije ispod table: Vrati · Predaj · Više, bez podloga, ikona 24 iznad natpisa.
/// Nedostupna radnja ostaje na mestu sa 38 % providnosti. Sadržaj menija „Više" daje
/// ekran (Igra: Podeli, Nova partija, Analiza).
struct GameActionBar<MoreMenu: View>: View {
    let canUndo: Bool
    let canResign: Bool
    let onUndo: () -> Void
    let onResign: () -> Void
    @ViewBuilder let moreMenu: () -> MoreMenu

    var body: some View {
        HStack(alignment: .top, spacing: 0) {
            Button(action: onUndo) { DSActionLabel(icon: "vrati", title: Loc("Vrati")) }
                .buttonStyle(DSPressableButtonStyle())
                .disabled(!canUndo)
                .opacity(canUndo ? 1 : 0.38)

            Button(action: onResign) { DSActionLabel(icon: "predaj", title: Loc("Predaj")) }
                .buttonStyle(DSPressableButtonStyle())
                .disabled(!canResign)
                .opacity(canResign ? 1 : 0.38)

            Menu {
                moreMenu()
            } label: {
                DSActionLabel(icon: "vise", title: Loc("Više"))
            }
            .buttonStyle(DSPressableButtonStyle())
        }
    }
}

// MARK: - Oznaka klase poteza

extension MoveClass {
    /// Simbol klase: ★ ! ✓ ?! ? ??
    var symbol: String {
        switch self {
        case .best:       return "\u{2605}"
        case .excellent:  return "!"
        case .good:       return "\u{2713}"
        case .inaccuracy: return "?!"
        case .mistake:    return "?"
        case .blunder:    return "??"
        }
    }

    /// Boja = porodica. `accent` se NE koristi za klasu: on znači radnju, ne ocenu.
    var badgeColor: Color {
        switch self {
        case .best, .excellent, .good: return DS.success
        case .inaccuracy, .mistake:    return DS.warning
        case .blunder:                 return DS.danger
        }
    }

    /// Naziv klase za čitač ekrana („Promašaj, 2. g4").
    var accessibilityName: String {
        let raw: String
        switch self {
        case .best:       raw = Loc("najbolji")
        case .excellent:  raw = Loc("odličan")
        case .good:       raw = Loc("dobar")
        case .inaccuracy: raw = Loc("netačnost")
        case .mistake:    raw = Loc("greška")
        case .blunder:    raw = Loc("promašaj")
        }
        return raw.prefix(1).uppercased() + raw.dropFirst()
    }
}

/// Oznaka klase (★ ! ✓ ?! ? ??): sam simbol u boji porodice, bez pločice. Čitač
/// ekrana čita naziv klase.
struct MoveClassBadge: View {
    let moveClass: MoveClass
    var font: Font = .appFont(.footnote).weight(.bold)

    var body: some View {
        Text(moveClass.symbol)
            .font(font)
            .foregroundStyle(moveClass.badgeColor)
            .accessibilityLabel(moveClass.accessibilityName)
    }
}
