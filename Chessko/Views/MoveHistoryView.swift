import SwiftUI

// MARK: - Move History View
//
// Cela lista poteza (njene redove, `MoveTable`, deli i Analiza): tabela broj · beli · crni bez kartice,
// redovi razdvojeni linijom `line`, izabran potez `warning` podebljan. Prazno
// stanje: „Potezi će se pojaviti ovde".
//
// Visinu određuje pozivalac (`.frame(height:)` / `maxHeight`). Auto-skrol do
// poslednjeg ili izabranog poteza. Android: `ui/MoveHistoryView.kt`, ista pravila.

struct MoveHistoryView: View {

    /// Notacije u redosledu igranja: [beli1, crni1, beli2, crni2, ...]
    let notations: [String]
    /// Izabrana pozicija kao broj odigranih poluteza (1 = posle prvog belog
    /// poteza); `nil` = živa partija.
    var selectedMoveIndex: Int? = nil
    /// U živoj partiji (`selectedMoveIndex == nil`) istakni poslednji potez.
    var highlightsLastMoveWhenLive: Bool = true
    var onSelectMove: ((Int) -> Void)? = nil

    static let rowHeight: CGFloat = 44

    var body: some View {
        Group {
            if notations.isEmpty {
                Text(Loc("Potezi će se pojaviti ovde"))
                    .font(.dsBody)
                    .foregroundStyle(DS.inkMuted)
                    .multilineTextAlignment(.center)
                    .padding(DS.Space.l)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollViewReader { proxy in
                    ScrollView {
                        MoveTable(notations: notations,
                                  selectedMoveIndex: selectedMoveIndex,
                                  highlightsLastMoveWhenLive: highlightsLastMoveWhenLive,
                                  onSelectMove: onSelectMove)
                    }
                    .overlay(alignment: .top) { DS.line.frame(height: 1) }
                    .scrollBounceBehavior(.basedOnSize)
                    .onAppear { scrollToCurrent(proxy, animated: false) }
                    // Visina liste stigne tek kad se izmeri panel oko nje.
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { _ in
                        // Tek posle ovog rasporeda; u istom bi važila stara visina.
                        Task { @MainActor in scrollToCurrent(proxy, animated: false) }
                    }
                    .onChange(of: notations.count) { _, _ in scrollToCurrent(proxy, animated: true) }
                    .onChange(of: selectedMoveIndex) { _, _ in scrollToCurrent(proxy, animated: true) }
                }
            }
        }
        .frame(maxWidth: .infinity)
    }

    private func scrollToCurrent(_ proxy: ScrollViewProxy, animated: Bool) {
        let ply: Int
        // 0 = početna pozicija: lista ide na prvi red, ne na poslednji potez.
        if let sel = selectedMoveIndex { ply = max(sel - 1, 0) } else { ply = notations.count - 1 }
        guard ply >= 0 else { return }
        let target = ply / 2
        if animated {
            withAnimation(.easeOut(duration: 0.2)) { proxy.scrollTo(target, anchor: .center) }
        } else {
            proxy.scrollTo(target, anchor: .center)
        }
    }
}

// MARK: - Tabela poteza

/// Redovi tabele bez sopstvenog skrola: Igra ih stavlja u listu iznad, Analiza u
/// skrol celog ekrana (pa redovi rastu sa veličinom teksta i ništa se ne seče).
struct MoveTable: View {
    let notations: [String]
    var selectedMoveIndex: Int? = nil
    var highlightsLastMoveWhenLive: Bool = true
    /// Sa klasom (Analiza): oznaka stoji IZA poteza, a izabran potez je podebljan na
    /// blagoj tinti — zlatna tu već znači netačnost i grešku.
    var moveClass: ((Int) -> MoveClass?)? = nil
    /// Potez koji se ističe samo debljinom (prelomni potez).
    var emphasizedPly: Int? = nil
    var onSelectMove: ((Int) -> Void)? = nil

    private struct MoveRow: Identifiable {
        let id: Int          // 0-based broj reda
        var number: Int { id + 1 }
        let whitePly: Int
        let blackPly: Int?
    }

    private var rows: [MoveRow] {
        stride(from: 0, to: notations.count, by: 2).map { i in
            MoveRow(id: i / 2, whitePly: i, blackPly: i + 1 < notations.count ? i + 1 : nil)
        }
    }

    private func isSelected(_ ply: Int) -> Bool {
        if let sel = selectedMoveIndex { return sel == ply + 1 }
        return highlightsLastMoveWhenLive && ply == notations.count - 1
    }

    var body: some View {
        LazyVStack(spacing: 0) {
            ForEach(rows) { row in
                rowView(row).id(row.id)
            }
        }
    }

    private func rowView(_ row: MoveRow) -> some View {
        HStack(spacing: 0) {
            Text(verbatim: "\(row.number)")
                .font(.dsMoves)
                .foregroundStyle(DS.inkMuted)
                .frame(minWidth: 34, alignment: .leading)
                .accessibilityHidden(true)

            moveCell(ply: row.whitePly, number: row.number, isWhite: true)

            if let black = row.blackPly {
                moveCell(ply: black, number: row.number, isWhite: false)
            } else {
                Color.clear.frame(maxWidth: .infinity, maxHeight: 1)
            }
        }
        .frame(minHeight: MoveHistoryView.rowHeight)
        .overlay(alignment: .bottom) { DS.line.frame(height: 1) }
    }

    private func moveCell(ply: Int, number: Int, isWhite: Bool) -> some View {
        let selected = isSelected(ply)
        let notation = LocMove(notations[ply])
        let cls = moveClass?(ply)
        let isAnalysis = moveClass != nil
        let moveLabel = isWhite ? "\(number). \(notation)" : "\(number)… \(notation)"
        let bold = selected || emphasizedPly == ply

        return Button {
            onSelectMove?(ply + 1)
        } label: {
            HStack(alignment: .firstTextBaseline, spacing: 9) {
                Text(notation)
                    .font(.dsMoves)
                    .fontWeight(bold ? .bold : .medium)
                    .foregroundStyle(selected && !isAnalysis ? DS.warning : DS.ink)
                if let cls {
                    MoveClassBadge(moveClass: cls)
                }
            }
            .lineLimit(1)
            .minimumScaleFactor(0.6)
            .frame(maxWidth: .infinity, minHeight: MoveHistoryView.rowHeight, alignment: .leading)
            .background {
                if selected && isAnalysis {
                    RoundedRectangle(cornerRadius: DS.Radius.s, style: .continuous)
                        .fill(DS.selectionTint)
                        .padding(.vertical, 4)
                        .padding(.leading, -6)
                        .padding(.trailing, 6)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(cls.map { "\($0.accessibilityName), \(moveLabel)" } ?? moveLabel)
        .accessibilityAddTraits(selected ? [.isButton, .isSelected] : .isButton)
        // Lista bez radnje (igra preko interneta, analiza koraka) nije dugme: ne reaguje na
        // dodir ni za čitač ekrana.
        .allowsHitTesting(onSelectMove != nil)
        .accessibilityRemoveTraits(onSelectMove == nil ? .isButton : [])
    }
}

// MARK: - Lista poteza kao sheet

/// Cela lista poteza na telefonu: naslov, „na početak" / „na kraj" i tabela. Dodir na
/// potez ga otvara na tabli i zatvara listu. Dugmad prate istoriju partije, ne spisak
/// notacija.
struct MoveListSheet: View {
    let notations: [String]
    var selectedMoveIndex: Int? = nil
    let canStepBackward: Bool
    let canStepForward: Bool
    let onStart: () -> Void
    let onEnd: () -> Void
    let onSelectMove: (Int) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: DS.Space.s) {
            HStack(spacing: DS.Space.xs) {
                Text(Loc("Potezi"))
                    .font(.dsTitle)
                    .foregroundStyle(DS.ink)
                    .accessibilityAddTraits(.isHeader)
                Spacer(minLength: DS.Space.s)
                edgeButton(toEnd: false, label: Loc("Početna pozicija"), enabled: canStepBackward, action: onStart)
                edgeButton(toEnd: true, label: Loc("Kraj"), enabled: canStepForward, action: onEnd)
            }
            MoveHistoryView(notations: notations, selectedMoveIndex: selectedMoveIndex, onSelectMove: { index in
                onSelectMove(index)
                dismiss()
            })
        }
        .padding(.horizontal, 20)
        .padding(.top, DS.Space.xl)
        .background(DS.ground.ignoresSafeArea())
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    private func edgeButton(toEnd: Bool, label: String, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button {
            action()
            dismiss()
        } label: {
            MoveEdgeIcon(toEnd: toEnd)
                .foregroundStyle(DS.ink)
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.38)
        .accessibilityLabel(label)
    }
}
