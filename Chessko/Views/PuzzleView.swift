import SwiftUI

// MARK: - Puzzle View

struct PuzzleView: View {
    var viewModel: PuzzleViewModel

    @State private var showCalendar = false
    @State private var showMistakes = false
    @State private var showGreatGames = false
    @State private var archive = GameArchive.shared
    @State private var calendarDate: Date = Calendar.current.startOfDay(for: Date())
    @State private var bounceLeft = 0
    @State private var bounceCalendar = 0
    @State private var bounceCheckmark = 0
    @State private var bounceRight = 0
    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.verticalSizeClass) private var vSize
    @Environment(\.dynamicTypeSize) private var typeSize
    /// Izmerene visine delova oko table (za `BoardSizing.portrait`).
    @State private var blockHeights: [PuzzleBlock: CGFloat] = [:]

    /// Spec § 13: tablet = `regular` u obe ose.
    private var isTablet: Bool { hSize == .regular && vSize == .regular }

    var body: some View {
        NavigationStack {
            ZStack {
                AppBackgroundView()

                GeometryReader { geo in
                    if geo.size.width > geo.size.height {
                        landscape(size: geo.size)
                    } else {
                        portrait(size: geo.size)
                    }
                }
            }
            // Datum i strelice su u samom ekranu (spec, ekran 2), bez sistemske trake.
            .toolbar(.hidden, for: .navigationBar)
            .sheet(isPresented: $showCalendar) {
                calendarSheet
            }
            .fullScreenCover(isPresented: $showMistakes) {
                MistakesView()
            }
            .fullScreenCover(isPresented: $showGreatGames) {
                GreatGamesView()
            }
        }
        .onAppear { viewModel.loadDailyPuzzle() }
        .onChange(of: viewModel.phase) { oldPhase, newPhase in
            // Sekvenca skokova navodi korisnika na strelice za DATUM — u
            // `.practice` rezimu one nemaju veze sa zadatkom koji je upravo
            // resen, pa se ne pokrece.
            if newPhase == .solved && viewModel.mode == .daily {
                DispatchQueue.main.asyncAfter(deadline: .now() + 3.0) {
                    // Niz se ne moze otkazati; ako je korisnik u medjuvremenu
                    // tapnuo "Sledeći zadatak", cetiri haptika bi pala usred
                    // sledeceg zadatka. Zato se stanje proverava i ovde.
                    guard viewModel.mode == .daily, viewModel.phase == .solved else { return }

                    // 1. Chevron left bounces
                    bounceLeft += 1
                    Haptics.impact(.light)
                    
                    // 2. Calendar bounces after 0.15s
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        bounceCalendar += 1
                        Haptics.impact(.light)
                        
                        // 3. Checkmark bounces after 0.15s
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                            bounceCheckmark += 1
                            Haptics.impact(.light)
                            
                            // 4. Chevron right bounces after 0.15s
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                                bounceRight += 1
                                Haptics.impact(.light)
                            }
                        }
                    }
                }
            }
        }
    }

    // MARK: - Calendar Sheet

    private var calendarSheet: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {

                    // Date Picker
                    DatePicker(
                        "",
                        selection: $calendarDate,
                        in: viewModel.minSelectableDate...viewModel.maxSelectableDate,
                        displayedComponents: .date
                    )
                    .datePickerStyle(.graphical)
                    .tint(DS.accent)
                    .padding(.horizontal, 8)

                    // Solved dates legend
                    solvedLegend
                        .padding(.horizontal, 16)
                }
                .padding(.bottom, 32)
            }
            .background(DS.ground) // spec § 3: nijedna sistemska podloga
            .navigationTitle(Loc("Izaberi dan"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(Loc("Otkaži")) { showCalendar = false }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(Loc("Otvori")) {
                        viewModel.load(date: calendarDate)
                        showCalendar = false
                    }
                    .fontWeight(.semibold)
                }
            }
        }
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
    }

    private var solvedLegend: some View {
        let solved = solvedDatesInRange
        guard !solved.isEmpty else { return AnyView(EmptyView()) }

        return AnyView(
            VStack(alignment: .leading, spacing: 10) {
                Text(Loc("Rešeni zadaci"))
                    .font(.dsSection) // naslov sekcije, serif `ink`
                    .foregroundStyle(DS.ink)

                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: 7),
                          spacing: 8) {
                    ForEach(solved, id: \.self) { date in
                        Button {
                            calendarDate = date
                        } label: {
                            VStack(spacing: 2) {
                                Text(dayNumber(date))
                                    .font(.dsCaption.weight(.semibold))
                                Image(systemName: "checkmark.circle.fill")
                                    .font(.dsCaption)
                                    .foregroundStyle(DS.success)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 6)
                            .background(
                                // § 3 / § 17: bez sistemske boje kao podloge — izabran
                                // dan na izvedenoj accent tinti, ostali `fill` (Task 13).
                                calendarDate == date ? DS.selectionTint : DS.fill,
                                in: RoundedRectangle(cornerRadius: DS.Radius.s, style: .continuous)
                            )
                        }
                        .foregroundStyle(DS.ink)
                    }
                }
            }
        )
    }

    // MARK: - Raspored

    /// Od vrha: datum, naslov, tabla, težina i rejting, dugme. Tabla se smanjuje samo
    /// koliko mora da dugme stane bez skrolovanja (`BoardSizing.portrait`).
    private func portrait(size: CGSize) -> some View {
        let clearance = FloatingTabBar.clearance(hSize)
        let p = BoardSizing.portrait(width: size.width, height: size.height - clearance,
                                     isTablet: isTablet,
                                     regular: BoardSizing.PuzzleChrome.puzzle, tight: .puzzleTight,
                                     measuredBlocks: blockHeights.values.reduce(0, +),
                                     enlargedText: typeSize > .large)
        let chrome = p.chrome
        let columnWidth = isTablet ? p.side : size.width
        let inset: CGFloat = isTablet ? 0 : 20

        return Group {
            if viewModel.currentPuzzle == nil || isBusy {
                VStack(spacing: 0) {
                    dateRow
                        .frame(minHeight: chrome.bar)
                        .padding(.top, chrome.barTop)
                        .frame(width: columnWidth)
                    Spacer()
                    busyContent
                    Spacer()
                }
                .frame(width: size.width, height: size.height)
            } else if let puzzle = viewModel.currentPuzzle {
                ScrollView {
                    VStack(spacing: 0) {
                        dateRow
                            .frame(minHeight: chrome.bar)
                            .padding(.top, chrome.barTop)

                        measured(.heading) { heading(puzzle) }
                            .padding(.horizontal, inset)
                            .padding(.top, chrome.titleTop)
                            .padding(.bottom, chrome.titleBottom)

                        board(side: p.side)
                            .environment(\.boardIsFullBleed, p.side >= size.width)

                        measured(.stats) { stats(puzzle) }
                            .padding(.horizontal, inset)
                            .padding(.top, chrome.statsTop)
                            .padding(.bottom, chrome.statsBottom)

                        measured(.actions) { actionButtons }
                            .padding(.horizontal, inset)
                            .padding(.top, chrome.actionsTop)

                        measured(.library) { libraryRow }
                            .padding(.horizontal, inset)
                            .padding(.bottom, chrome.actionsBottom)
                    }
                    .frame(width: columnWidth)
                    .frame(maxWidth: .infinity)
                }
                .scrollBounceBehavior(.basedOnSize)
                .safeAreaPadding(.bottom, clearance)
                .frame(width: size.width, height: size.height)
            }
        }
    }

    /// Tabla levo, desno datum, naslov, rejting i dugme. Telefon: tabla po visini;
    /// tablet: tabla i panel 400 centrirani kao par, vrhovi poravnati.
    private func landscape(size: CGSize) -> some View {
        let side = BoardSizing.boardSide(width: size.width, height: size.height,
                                         isTablet: isTablet, isLandscape: true,
                                         phoneHeightReserve: DS.Space.l * 2)
        let inset = isTablet ? DS.Space.xl : DS.Space.l

        return HStack(alignment: .top, spacing: DS.Space.xl) {
            if let puzzle = viewModel.currentPuzzle, !isBusy {
                board(side: side)
                    .padding(.vertical, inset)

                ScrollView {
                    VStack(spacing: DS.Space.l) {
                        dateRow
                        heading(puzzle)
                        stats(puzzle)
                        actionButtons
                        libraryRow
                    }
                    .padding(.vertical, inset)
                }
                .scrollBounceBehavior(.basedOnSize)
                .frame(maxWidth: isTablet ? BoardSizing.tabletPanelWidth : .infinity)
            } else {
                VStack(spacing: DS.Space.l) {
                    dateRow
                    Spacer()
                    busyContent
                    Spacer()
                }
                .padding(.vertical, inset)
                .frame(maxWidth: BoardSizing.tabletPanelWidth)
            }
        }
        .padding(.horizontal, inset)
        .frame(width: size.width, height: size.height, alignment: .top)
    }

    private func measured(_ block: PuzzleBlock, @ViewBuilder content: () -> some View) -> some View {
        content().onGeometryChange(for: CGFloat.self) { $0.size.height } action: {
            blockHeights[block] = $0
        }
    }

    private var isBusy: Bool {
        switch viewModel.phase {
        case .loading, .unavailable: return true
        default: return false
        }
    }

    @ViewBuilder
    private var busyContent: some View {
        if case .unavailable(let message) = viewModel.phase {
            errorView(message: message)
        } else {
            loadingView
        }
    }

    // MARK: - Datum

    /// „‹ Danas, 25. decembar ›": strelice i kalendar u `accent`; nedostupna strelica
    /// ostaje na mestu sa 38 %.
    private var dateRow: some View {
        let loading = viewModel.phase == .loading
        let canPrev = viewModel.canGoPrevious && !loading
        let canNext = viewModel.canGoNext && !loading
        return HStack(spacing: 0) {
            arrowButton("levo", label: Loc("Prethodni dan"), enabled: canPrev, bounce: bounceLeft) {
                viewModel.goToPrevious()
            }

            Button {
                calendarDate = viewModel.selectedDate
                showCalendar = true
            } label: {
                HStack(spacing: DS.Space.s) {
                    DSIcon("kalendar", size: 20)
                        .foregroundStyle(DS.accent)
                        .modifier(DSBounce(trigger: bounceCalendar))
                    Text(dateTitle)
                        .font(.dsBody.weight(.semibold))
                        .foregroundStyle(DS.ink)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                    if viewModel.isSolved(viewModel.selectedDate) {
                        DSIcon("kvacica", size: 16)
                            .foregroundStyle(DS.success)
                            .modifier(DSBounce(trigger: bounceCheckmark))
                    }
                }
                .frame(maxWidth: .infinity, minHeight: 44)
                .contentShape(Rectangle())
            }
            .buttonStyle(DSPressableButtonStyle())
            .disabled(loading)
            // Kvačica je crtež; „rešeno" čitač dobija kao vrednost dugmeta sa datumom.
            .accessibilityValue(viewModel.isSolved(viewModel.selectedDate) ? Loc("Rešeno") : "")

            arrowButton("desno", label: Loc("Sledeći dan"), enabled: canNext, bounce: bounceRight) {
                viewModel.goToNext()
            }
        }
        // Ikona 22 u polju 44: ivica ikone je na 18, kao na slici.
        .padding(.horizontal, 7)
    }

    private func arrowButton(_ icon: String, label: String, enabled: Bool, bounce: Int,
                             action: @escaping () -> Void) -> some View {
        Button(action: action) {
            DSIcon(icon, size: 22)
                .foregroundStyle(DS.accent)
                .modifier(DSBounce(trigger: bounce))
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
                .opacity(enabled ? 1 : 0.38)
        }
        .buttonStyle(DSPressableButtonStyle())
        .disabled(!enabled)
        .accessibilityLabel(label)
    }

    // MARK: - Tabla i podaci

    private func board(side: CGFloat) -> some View {
        BoardView(
            board:            viewModel.gameState.board,
            isFlipped:        viewModel.isFlipped,
            selectedPosition: viewModel.selectedPosition,
            legalMoves:       viewModel.legalMovesForSelected,
            lastMove:         viewModel.lastMove,
            animatingPiece:   viewModel.animatingPiece,
            flyingCapture:    viewModel.flyingCapture,
            playerColor:      viewModel.playerColor,
            isPlayerTurn:     viewModel.isPlayerTurn,
            gameStatus:       viewModel.gameState.status,
            onTap:            { viewModel.tap(position: $0) }
        )
        .frame(width: side, height: side)
    }

    private func heading(_ puzzle: ChessPuzzle) -> some View {
        let side = viewModel.playerColor == .white ? Loc("Beli je na potezu") : Loc("Crni je na potezu")
        let done = DSPuzzleStatus(text: Loc("Zadatak za danas je rešen!"), tone: .solved)
        let status: DSPuzzleStatus
        if viewModel.phase == .playing {
            status = DSPuzzleStatus(text: side)
        } else if viewModel.phase == .solved, viewModel.mode == .daily, !viewModel.canGoNext {
            // Samo za DNEVNI zadatak: rešen vežbovni ne označava dan rešenim.
            status = done
        } else {
            status = DSPuzzleStatus(text: viewModel.statusMessage, tone: viewModel.phase.instructionTone)
        }
        return DSPuzzleHeading(
            title: dsPuzzleTitle(themes: puzzle.themeList),
            status: status,
            reserved: [
                DSPuzzleStatus(text: side),
                DSPuzzleStatus(text: Loc("Pogrešno. Pokušaj ponovo."), tone: .wrong),
                DSPuzzleStatus(text: Loc("Odlično! Zadatak rešen!"), tone: .solved),
                done,
            ]
        )
    }

    private func stats(_ puzzle: ChessPuzzle) -> some View {
        DSPuzzleStats(rating: puzzle.rating, difficulty: puzzle.difficultyLabel,
                      playerRating: StatsManager.shared.puzzleRating)
    }

    // MARK: - Dugmad

    /// Jedan red: tokom rešavanja „Prikaži rešenje", posle rešenog „Sledeći zadatak"
    /// (primarno), uz okruglo „Sledeći dan" kod prošlog dnevnog. Visina je stalna, da tabla ne skače.
    private var actionButtons: some View {
        HStack(spacing: 10) {
            switch viewModel.phase {
            case .playing, .wrongMove:
                Button {
                    viewModel.showSolution()
                } label: {
                    DSButtonLabel(title: Loc("Prikaži rešenje"), icon: "oko")
                }
                .buttonStyle(DSSecondaryButtonStyle())

            case .solved:
                if showsNextDayButton(isDaily: viewModel.mode == .daily, canGoNext: viewModel.canGoNext) {
                    // Okruglo dugme iste visine: dve kapsule sa tekstom ne staju u jedan red.
                    Button {
                        viewModel.goToNext()
                    } label: {
                        DSIcon("kalendar", size: 20)
                            .foregroundStyle(DS.ink)
                            .frame(width: 46, height: 46)
                            .background(DS.surface, in: Circle())
                            .contentShape(Circle())
                    }
                    .buttonStyle(DSPressableButtonStyle())
                    .accessibilityLabel(Loc("Sledeći dan"))
                }

                Button {
                    viewModel.nextPuzzle()
                } label: {
                    DSButtonLabel(title: Loc("Sledeći zadatak"), icon: "desno")
                }
                .buttonStyle(DSPrimaryButtonStyle())

            default:
                EmptyView()
            }
        }
        .frame(maxWidth: .infinity, minHeight: 46)
    }

    /// Dva ulaza jedan pored drugog: moje greške i poznate partije. Uz veliki tekst jedan ispod drugog.
    private var libraryRow: some View {
        let due = archive.due().count
        let layout = typeSize.isAccessibilitySize ? AnyLayout(VStackLayout(spacing: DS.Space.s)) : AnyLayout(HStackLayout(spacing: DS.Space.s))
        return layout {
            libraryButton("vezba", Loc("Moje greške"), badge: due > 0 ? "\(due)" : nil,
                          value: due > 0 ? "\(Loc("Za danas")): \(due)" : "") { showMistakes = true }
            libraryButton("lekcija", Loc("Poznate partije"), badge: nil, value: "") { showGreatGames = true }
        }
        .padding(.top, DS.Space.s)
    }

    private func libraryButton(_ icon: String, _ title: String, badge: String?, value: String,
                               action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 7) {
                DSIcon(icon, size: 20).foregroundStyle(DS.accent)
                Text(title)
                    .foregroundStyle(DS.ink)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
                if let badge {
                    Text(verbatim: badge).foregroundStyle(DS.warning)
                }
            }
            .font(.dsBody.weight(.semibold))
            .padding(.horizontal, 10)
            .frame(maxWidth: .infinity, minHeight: 46)
            .dsCard()
            .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(title)
        .accessibilityValue(value)
        .accessibilityAddTraits(.isButton)
    }

    // MARK: - Loading / Error

    private var loadingView: some View {
        VStack(spacing: 16) {
            ProgressView()
                .tint(DS.inkMuted)
                .scaleEffect(1.4)
            Text(Loc("Učitavam zadatak..."))
                .foregroundStyle(DS.inkMuted)
                .font(.dsBody)
        }
    }

    private func errorView(message: String) -> some View {
        VStack(spacing: 20) {
            DSIcon("info", size: 48)
                .foregroundStyle(DS.warning)
            Text(message)
                .foregroundStyle(DS.ink)
                .font(.dsBody)
                .multilineTextAlignment(.center)
            // Jedini izlaz iz stanja greške pri učitavanju.
            Button {
                viewModel.loadDailyPuzzle()
            } label: {
                DSButtonLabel(title: Loc("Pokušaj ponovo"), icon: "ponovo")
            }
            .buttonStyle(DSPrimaryButtonStyle())
        }
        .padding(32)
    }

    // MARK: - Helpers

    /// „Danas, 25. decembar"; za starije dane samo datum.
    private var dateTitle: String {
        let cal   = Calendar.current
        let today = cal.startOfDay(for: Date())
        let sel   = viewModel.selectedDate

        let f = DateFormatter()
        let code = LocalizationManager.shared.effectiveCode
        // Goli „sr" daje ćirilicu, a aplikacija je na latinici (isto kao Android).
        f.locale = code == "sr" ? Locale(identifier: "sr_Latn") : LocalizationManager.shared.locale
        f.setLocalizedDateFormatFromTemplate("dMMMM")
        let date = f.string(from: sel)

        if sel == today {
            return Loc("Danas") + ", " + date
        } else if sel == cal.date(byAdding: .day, value: -1, to: today) {
            return Loc("Juče") + ", " + date
        }
        return date
    }

    private func dayNumber(_ date: Date) -> String {
        let f = DateFormatter()
        f.dateFormat = "d.M."
        return f.string(from: date)
    }

    /// All dates in the selectable range that have been solved, newest first.
    private var solvedDatesInRange: [Date] {
        let cal   = Calendar.current
        let today = cal.startOfDay(for: Date())
        let start = viewModel.minSelectableDate
        var dates: [Date] = []
        var d = today
        while d >= start {
            if viewModel.isSolved(d) { dates.append(d) }
            guard let prev = cal.date(byAdding: .day, value: -1, to: d) else { break }
            d = prev
        }
        return dates
    }
}

/// Delovi ekrana čija se visina meri (sve osim datuma, table i razmaka).
private enum PuzzleBlock: Hashable {
    case heading, stats, actions, library
}

/// Skok ikone u nizu koji posle rešenog dnevnog zadatka vodi ka datumu.
private struct DSBounce: ViewModifier {
    let trigger: Int
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        content.keyframeAnimator(initialValue: CGFloat(1), trigger: trigger) { [reduceMotion] view, scale in
            view.scaleEffect(reduceMotion ? 1 : scale)
        } keyframes: { _ in
            SpringKeyframe(CGFloat(1.35), duration: 0.18)
            SpringKeyframe(CGFloat(1), duration: 0.24)
        }
    }
}

// MARK: - Faza → red ispod naslova (deli se sa `StepPracticeView`)

extension PuzzlePhase {
    var instructionTone: DSInstructionTone {
        switch self {
        case .wrongMove:       return .wrong
        case .solved:          return .solved
        case .showingSolution: return .solution
        case .unavailable:     return .problem
        default:               return .hint
        }
    }
}

#Preview {
    PuzzleView(viewModel: PuzzleViewModel())
}
