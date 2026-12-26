import SwiftUI

// MARK: - Path View (ekran „Put")
//
// Okosnica v2: kurikulum iz `Content/curriculum.json` + napredak iz
// `ProgressStore`-a: scena sa po jednom figurom za svako poglavlje, ispod nje
// lista poglavlja, a trenutno je otvoreno sa koracima.
//
// Ekran NE drzi sopstveno stanje napretka. Scena i lista citaju isti recnik
// `states`, pa ne mogu da se raziđu: nemoguce je da sija jedna figura a u listi
// bude otvoreno drugo poglavlje.
//
// `ProgressStore` je `@Observable`, pa se ekran sam prekrsti kad se korak
// zavrsi u lekciji — koja je u tom trenutku gurnuta na navigacioni stek iznad
// ovog ekrana.
//
// Raspored je isti na Androidu (`ui/PathView.kt`).

struct PathView: View {

    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.dynamicTypeSize) private var typeSize
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// Zavrsena poglavlja koja su otvorena dodirom (za ponavljanje koraka).
    @State private var openedChapters: Set<String> = []
    @State private var path = NavigationPath()
    /// Scena je odskrolovana iznad statusne trake: traka opet prati temu.
    @State private var sceneScrolledAway = false

    /// Model istrazivaca figura. Ne koristi ga ovaj ekran nego
    /// `LessonPieceExplorer` duboko u rendereru lekcije; podignut je u
    /// `ContentView`-u da se ne pravi tokom animacije prelaska taba, pa ovde
    /// samo prolazi kroz okruzenje.
    var viewModel: LearnViewModel
    /// Raste kad se dodirne već izabran tab: ekran koraka se zatvara i vraća se lista.
    var reselected = 0

    private var curriculum: Curriculum? { CurriculumRepository.shared.curriculum }
    private var store: ProgressStore { ProgressStore.shared }

    /// Citanje `effectiveCode` unutar `body`-ja je i pretplata na promenu
    /// jezika (`@Observable` belezi pristup).
    private var language: String { LocalizationManager.shared.effectiveCode }

    /// Stanje svakog koraka po id-ju. Jedan izvor za scenu i listu.
    private var states: [String: StepState] {
        guard let curriculum else { return [:] }
        return store.stepStates(for: curriculum)
    }

    /// Prvi dostupan korak — to je „Nastavi". `nil` znaci da je put predjen.
    private func nextStep(_ states: [String: StepState]) -> (index: Int, step: CurriculumStep)? {
        guard let curriculum else { return nil }
        let all = curriculum.chapters.flatMap(\.steps)
        guard let i = all.firstIndex(where: { states[$0.id] == .available }) else { return nil }
        return (i + 1, all[i])   // redni broj je 1-baziran
    }

    private func doneCount(_ chapter: Chapter, _ states: [String: StepState]) -> Int {
        chapter.steps.filter { states[$0.id] == .completed }.count
    }

    /// Naslovi poglavlja su u `curriculum.json` na svih 8 jezika (cuva ih test).
    /// Ako neki ipak nedostaje, ekran pada nazad istim lancem koji
    /// `LessonRepository` koristi za lekcije: trazeni jezik → en → sr.
    private func title(of chapter: Chapter) -> String {
        for candidate in [language, "en", "sr"] {
            if let t = chapter.title[candidate], !t.isEmpty { return t }
        }
        // Poslednje pribeziste: id poglavlja umesto praznog naslova. Prazan
        // naslov bi dao nevidljivo zaglavlje sa samim procentom pored sebe.
        return chapter.title.values.first ?? chapter.id
    }

    private func title(of step: CurriculumStep) -> String {
        switch step.kind {
        case .lesson(let id):
            return LessonRepository.shared.lesson(id: id, language: language)?.title
                ?? Loc("Lekcija nije dostupna")
        case .practice: return Loc("Vežba")
        case .test:     return Loc("Test")
        case .game(_, let startFEN, _): return startFEN == nil ? Loc("Partija") : Loc("Dobij završnicu")
        case .greatGame(let id):
            return greatGame(id).flatMap { GreatGameLibrary.shared.text($0)?.title } ?? Loc("Poznata partija")
        }
    }

    private func subtitle(of step: CurriculumStep) -> String {
        switch step.kind {
        case .lesson:                    return Loc("Lekcija")
        case .practice(_, let count, _): return LocPlural("%lld zadataka", count)
        case .test(_, let count, _):     return LocPlural("%lld zadataka", count)
        case .game(_, _, let opponent):
            return opponent.map { "\($0.name), \($0.ratingText)" } ?? Loc("Protiv Chesska")
        case .greatGame:                 return Loc("Poznata partija")
        }
    }

    private func greatGame(_ id: String) -> GreatGame? { GreatGameLibrary.shared.games.first { $0.id == id } }

    private func icon(of step: CurriculumStep) -> String {
        switch step.kind {
        case .lesson:          return "lekcija"
        case .practice, .test: return "vezba"
        case .game:            return "igra"
        case .greatGame:       return "savet"
        }
    }

    /// Odrediste koraka kao PODATAK, ne kao opcioni pogled.
    ///
    /// Do Faze 4a je odluka stajala u `@ViewBuilder` funkciji koja je vracala
    /// `(some View)?` — a takva funkcija nikad ne vrati `nil`: builder umota i
    /// granu `nil as LessonDetailView?` u `Optional.some(_ConditionalContent…)`,
    /// pa je `if let destination = …` uvek prolazio. Posledica: vezba, test i
    /// partija su vec IZGLEDALI aktivno („Nastavi" umesto „Uskoro", strelica u
    /// redu) i vodili na prazan ekran. Enum vraca odluku u tip koji zaista moze
    /// da bude `nil`.
    /// `Hashable` jer se gura kao VREDNOST, ne kao pogled.
    ///
    /// Sa `NavigationLink { destination }` odrediste se ponovo racuna kad se
    /// roditelj osvezi. Red „Nastavi" pokazuje na PRVI dostupan korak, pa
    /// cim se korak zavrsi taj red pokazuje na sledeci — i gurnuti ekran bi
    /// se promenio pod korisnikom, tacno u trenutku kad zavrsi partiju ili
    /// vezbu: umesto „Korak je zavrsen" dobio bi sledecu lekciju. Vrednost
    /// zaledjuje odrediste u trenutku dodira.
    private enum StepRoute: Hashable {
        case lesson(lessonId: String, stepId: String)
        case practice(CurriculumStep)   // i `practice` i `test` — vidi `StepPracticeView`
        case game(difficulty: GameDifficulty, startFEN: String?, opponent: HumanOpponent?, stepId: String)
        case greatGame(GreatGame, stepId: String)
    }

    /// JEDINO mesto koje zna gde korak vodi. `nil` znaci korak bez odredista;
    /// pozivalac tada mora i da IZGLEDA neaktivno.
    /// `CurriculumStep.knownDifficulties` su literali jer `Curriculum.swift` mora
    /// da ostane na nivou Foundation-a (testni paket), a `GameDifficulty` uvozi
    /// SwiftUI. Dva rucno vodjena spiska bez ijedne veze su bomba sa odlozenim
    /// dejstvom: neko doda tezinu u enum, kurikulum je ne prepozna, i korak tiho
    /// ostane "Uskoro". Ovo je jedina tacka u programu gde su oba tipa vidljiva.
    private func checkDifficultyListsAgree() {
        #if DEBUG
        let fromEnum = Set(GameDifficulty.allCases.map(\.rawValue))
        assert(fromEnum == CurriculumStep.knownDifficulties,
               "GameDifficulty i CurriculumStep.knownDifficulties su se razisli: \(fromEnum.symmetricDifference(CurriculumStep.knownDifficulties).sorted())")
        #endif
    }

    private func route(for step: CurriculumStep) -> StepRoute? {
        checkDifficultyListsAgree()
        switch step.kind {
        case .lesson(let lessonId):
            return .lesson(lessonId: lessonId, stepId: step.id)
        case .practice, .test:
            return .practice(step)
        case .greatGame(let id):
            return greatGame(id).map { .greatGame($0, stepId: step.id) }
        case .game(let difficulty, let startFEN, let opponent):
            // `difficulty` je vec validiran pri dekodiranju kurikuluma
            // (`CurriculumStep.knownDifficulties` su bukvalno `GameDifficulty`
            // rawValue-ovi), pa je ovo mapiranje totalno i `StepGameView`
            // dobija tezinu bez opcionala. Ako dva spiska ikad odu na svoju
            // stranu, korak ostaje NEAKTIVAN umesto da se tiho igra na
            // pogresnoj jacini — fallback bi razlaz sakrio.
            guard let level = GameDifficulty(rawValue: difficulty) else {
                // Razlaz dva rucno vodjena spiska bi inace bio TIH: korak bi
                // zauvek stajao kao "Uskoro" i niko ne bi znao zasto. Ovo je
                // jedino mesto u kodu gde su oba tipa vidljiva, pa se ovde i
                // hvata. Provera nize (`checkDifficultyListsAgree`) pada u
                // debug build-u cim se spiskovi raziđu.
                print("[Chessko] GRESKA: kurikulum trazi tezinu '\(difficulty)' koju GameDifficulty ne poznaje")
                assertionFailure("Nepoznata tezina '\(difficulty)' u kurikulumu")
                return nil
            }
            return .game(difficulty: level, startFEN: startFEN, opponent: opponent, stepId: step.id)
        }
    }

    @ViewBuilder
    private func destination(for route: StepRoute) -> some View {
        switch route {
        case .lesson(let lessonId, let stepId):
            LessonDetailView(lessonId: lessonId, stepId: stepId)
        case .practice(let step):
            StepPracticeView(step: step)
        case .game(let difficulty, let startFEN, let opponent, let stepId):
            StepGameView(stepId: stepId, difficulty: difficulty, startFEN: startFEN, opponent: opponent)
        case .greatGame(let game, let stepId):
            if let text = GreatGameLibrary.shared.text(game) {
                GreatGameView(game: game, text: text, stepId: stepId, onClose: { path.removeLast() })
                    .toolbar(.hidden, for: .navigationBar)
            }
        }
    }

    // MARK: - Body

    /// Najveca sirina kolone Puta na tabletu (spec § 8, § 13: „kolona do 720,
    /// centrirana"). Na telefonu je ekran uzi, pa se nista ne menja.
    private static let maxColumnWidth: CGFloat = 720
    private static let sidePadding: CGFloat = 20

    var body: some View {
        NavigationStack(path: $path) {
            GeometryReader { geo in
                let topInset = geo.safeAreaInsets.top
                ScrollView {
                    if let curriculum {
                        // `states` se racuna JEDNOM i prosledjuje dalje — scena i
                        // lista koje bi ga svaka za sebe racunale mogle bi da se
                        // raziđu ako se napredak promeni usred iscrtavanja.
                        let states = states
                        VStack(spacing: 0) {
                            scene(curriculum, states, topInset: sceneGoesUnderBars ? topInset : 0)
                                .padding(.top, sceneGoesUnderBars ? 0 : topInset)
                                .onGeometryChange(for: Bool.self) { proxy in
                                    proxy.frame(in: .global).maxY <= topInset
                                } action: { sceneScrolledAway = $0 }
                            chapterList(curriculum, states)
                        }
                    } else {
                        unavailable
                            .padding(.top, topInset)
                    }
                }
                // Scena ide ispod statusne trake (vidi `sceneGoesUnderBars`).
                .ignoresSafeArea(.container, edges: .top)
                .safeAreaPadding(.bottom, FloatingTabBar.clearance(hSize))
                // Kad scena ode, lista ne prolazi kroz sat i bateriju.
                .overlay(alignment: .top) {
                    DS.ground
                        .frame(height: topInset)
                        .ignoresSafeArea(.container, edges: [.top, .horizontal])
                        .opacity(sceneScrolledAway || !sceneGoesUnderBars ? 1 : 0)
                        .allowsHitTesting(false)
                }
            }
            .background(AppBackgroundView())
            .background(LightStatusBar(active: sceneIsBehindStatusBar && colorScheme == .light).accessibilityHidden(true))
            .toolbar(.hidden, for: .navigationBar)
            // Traka je skrivena, ali naslov daje labelu dugmetu „nazad" na
            // ekranima koraka: „< Put" u `accent` (spec § 4), umesto sistemskog
            // „Back" na jeziku telefona umesto jezika aplikacije.
            .navigationTitle(Loc("Put"))
            // Odrediste se razresava iz VREDNOSTI koja je gurnuta pri dodiru,
            // pa se gurnuti ekran ne menja kad se lista ispod osvezi.
            .navigationDestination(for: StepRoute.self) { route in
                destination(for: route)
            }
        }
        .onChange(of: reselected) { path = NavigationPath() }
        .environment(viewModel)
    }

    /// Scena ide ispod statusne trake, osim u sirokom prozoru svetle teme: lebdeca traka
    /// tabova preko nje posivi, pa se izabran tab ne cita (izmereno 3,4 : 1; crn bi dao
    /// 4,3 : 1). Svetla boja ne pomaze jer je sistem mnozi sa podlogom. Tada scena pocinje
    /// ispod traka i pri skrolu ne prolazi iza njih.
    private var sceneGoesUnderBars: Bool { hSize == .compact || colorScheme == .dark }

    private var sceneIsBehindStatusBar: Bool {
        curriculum != nil && sceneGoesUnderBars && !sceneScrolledAway
    }

    // MARK: - Scena

    private func scene(_ curriculum: Curriculum, _ states: [String: StepState],
                       topInset: CGFloat) -> some View {
        let figures = PathProgress.figures(
            chapterDone: curriculum.chapters.map { doneCount($0, states) },
            chapterTotal: curriculum.chapters.map(\.steps.count))
        // Poglavlje bez svoje figure se izostavlja — ostala zadrzavaju svoje.
        func shelf(_ part: Int) -> [PathFigure] {
            zip(curriculum.chapters, figures).compactMap { chapter, state in
                chapter.part != part ? nil : PathProgress.figure(forChapter: chapter.id).map {
                    PathFigure(piece: ChessPiece(type: $0, color: part == 1 ? .white : .black), state: state)
                }
            }
        }
        // Druga polica se pojavi tek kad je prva puna.
        let first = shelf(1), second = shelf(2)
        let showsSecond = !second.isEmpty && first.allSatisfy { $0.state == .earned }
        let visible = showsSecond ? first + second : first
        let goal = store.dailyGoal
        return PathScene(
            title: Loc("Tvoj put"),
            subtitle: [LocPlural("%lld od %lld figura", visible.count,
                                 visible.filter { $0.state == .earned }.count, visible.count),
                       LocPlural("%lld dana zaredom", store.currentStreak)].joined(separator: ", "),
            goalText: goal.countsPuzzles
                ? LocPlural("Danas: %lld / %lld zadatak", goal.goal, goal.done, goal.goal)
                : LocPlural("Danas: %lld / %lld korak", goal.goal, goal.done, goal.goal),
            goalMet: store.goalMetToday,
            figures: showsSecond ? second : first,
            finished: showsSecond ? first : [],
            topInset: topInset,
            sidePadding: Self.sidePadding,
            maxContentWidth: Self.maxColumnWidth)
    }

    // MARK: - Poglavlja

    private func chapterList(_ curriculum: Curriculum, _ states: [String: StepState]) -> some View {
        let next = nextStep(states)
        // Predjen prvi deo je jedan red, da se tekuce poglavlje vidi bez skrolovanja.
        let firstPartDone = curriculum.chapters.contains { $0.part > 1 }
            && curriculum.chapters.allSatisfy { $0.part > 1 || doneCount($0, states) == $0.steps.count }
        let showsPartOne = openedChapters.contains(Self.partOneKey)
        return VStack(alignment: .leading, spacing: 0) {
            if next == nil {
                HStack(spacing: DS.Space.m) {
                    DSIcon("kvacica").foregroundStyle(DS.success)
                    Text(Loc("Ceo put je pređen!"))
                        .font(.dsHeading)
                        .foregroundStyle(DS.ink)
                }
                .padding(.vertical, DS.Space.m)
                .accessibilityElement(children: .combine)
            }
            if firstPartDone {
                partOneRow(isOpen: showsPartOne)
            }
            ForEach(Array(curriculum.chapters.enumerated()), id: \.element.id) { index, chapter in
                if index > 0 && curriculum.chapters[index - 1].part != chapter.part {
                    Text(Loc("Drugi deo"))
                        .font(.dsTitle)
                        .foregroundStyle(DS.ink)
                        .padding(.top, DS.Space.xl)
                        .padding(.bottom, DS.Space.xs)
                        .accessibilityAddTraits(.isHeader)
                }
                if !firstPartDone || chapter.part > 1 || showsPartOne {
                    chapterSection(chapter, states, next: next,
                                   isLast: index == curriculum.chapters.count - 1)
                }
            }
        }
        .padding(.horizontal, Self.sidePadding)
        .padding(.vertical, DS.Space.s)
        .frame(maxWidth: Self.maxColumnWidth)
        .frame(maxWidth: .infinity)
    }

    private static let partOneKey = "part-1"

    /// PRIVREMENO, za probu: u debug verziji drugi deo moze da se otvori i pre reda. Ukloniti pre spajanja.
    private func isOpenForTrial(_ steps: [CurriculumStep]) -> Bool {
        #if DEBUG
        let part2 = Set(curriculum?.chapters.filter { $0.part > 1 }.flatMap(\.steps).map(\.id) ?? [])
        return steps.contains { part2.contains($0.id) }
        #else
        return false
        #endif
    }

    private func toggle(_ key: String) {
        withAnimation(reduceMotion ? nil : .easeInOut(duration: 0.2)) {
            if openedChapters.contains(key) { openedChapters.remove(key) } else { openedChapters.insert(key) }
        }
    }

    @ViewBuilder
    private func partOneRow(isOpen: Bool) -> some View {
        Button { toggle(Self.partOneKey) } label: {
            chapterHeader(Loc("Prvi deo"), trailing: Loc("Završeno"), chevronOpen: isOpen)
                .contentShape(Rectangle())
        }
        .buttonStyle(DSPressableButtonStyle())
        .accessibilityElement(children: .combine)
        Rectangle().fill(DS.line).frame(height: 1)
    }

    /// Trenutno poglavlje je uvek otvoreno; poglavlje sa zavrsenim koracima se
    /// otvara dodirom, da korak moze da se ponovi; ostala su samo red.
    @ViewBuilder
    private func chapterSection(_ chapter: Chapter, _ states: [String: StepState],
                                next: (index: Int, step: CurriculumStep)?, isLast: Bool) -> some View {
        let done = doneCount(chapter, states)
        let total = chapter.steps.count
        let isCurrent = next.map { n in chapter.steps.contains { $0.id == n.step.id } } ?? false
        let isOpen = isCurrent || ((done > 0 || isOpenForTrial(chapter.steps)) && openedChapters.contains(chapter.id))

        if isCurrent {
            chapterHeader(title(of: chapter), trailing: LocF("%lld od %lld", done, total),
                          trailingColor: DS.warning, trailingWeight: .semibold)
                .padding(.bottom, -DS.Space.xs)
                .accessibilityElement(children: .combine)
                .accessibilityValue(Loc("Trenutno poglavlje"))
                .accessibilityAddTraits(.isHeader)
        } else if done > 0 || isOpenForTrial(chapter.steps) {
            Button {
                toggle(chapter.id)
            } label: {
                chapterHeader(title(of: chapter),
                              trailing: done == total ? Loc("Završeno") : LocF("%lld od %lld", done, total),
                              chevronOpen: isOpen)
                    .contentShape(Rectangle())
            }
            .buttonStyle(DSPressableButtonStyle())
            .accessibilityElement(children: .combine)
            .accessibilityHint(isOpen ? Loc("Sakrij korake") : Loc("Prikaži korake"))
        } else {
            chapterHeader(title(of: chapter), trailing: LocPlural("%lld koraka", total), titleColor: DS.inkMuted)
                .accessibilityElement(children: .combine)
                // Poglavlje bez koraka nije zakljucano, samo je prazno.
                .accessibilityValue(total > 0 ? Loc("Zaključano") : "")
                .accessibilityHint(total > 0 ? Loc("Zaključano — završi prethodne korake") : "")
        }

        if isOpen {
            stepBlock(chapter, states, next: next)
        }
        // Ispod otvorenog poglavlja razdvaja sam blok, kao na slici.
        if !isLast && !isOpen {
            Rectangle().fill(DS.line).frame(height: 1)
        }
    }

    private func chapterHeader(_ title: String, trailing: String,
                               titleColor: Color = DS.ink,
                               trailingColor: Color = DS.inkMuted,
                               trailingWeight: Font.Weight = .regular,
                               chevronOpen: Bool? = nil) -> some View {
        // Uz najveci tekst stanje ide ispod naslova, inace se reci lome.
        let layout = typeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: DS.Space.xs))
            : AnyLayout(HStackLayout(alignment: .firstTextBaseline, spacing: 0))
        return layout {
            Text(title)
                .font(.dsSection)
                .foregroundStyle(titleColor)
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
            HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                Text(trailing)
                    .font(.dsFootnote.weight(trailingWeight))
                    .monospacedDigit()
                    .foregroundStyle(trailingColor)
                if let chevronOpen {
                    DSIcon("dole", size: 14)
                        .foregroundStyle(DS.inkMuted)
                        .rotationEffect(.degrees(chevronOpen ? 180 : 0))
                        .alignmentGuide(.firstTextBaseline) { $0[.bottom] - 2 }
                }
            }
            .padding(.leading, typeSize.isAccessibilitySize ? 0 : DS.Space.m)
            .layoutPriority(1)   // stanje u jednom redu, prelama se naslov
        }
        .padding(.vertical, 11)
        .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
    }

    // MARK: - Koraci

    private func stepBlock(_ chapter: Chapter, _ states: [String: StepState],
                           next: (index: Int, step: CurriculumStep)?) -> some View {
        VStack(spacing: 0) {
            ForEach(Array(chapter.steps.enumerated()), id: \.element.id) { index, step in
                if index > 0 {
                    Rectangle().fill(DS.line).frame(height: 1)
                }
                stepRow(step, state: states[step.id] ?? .locked,
                        number: next?.step.id == step.id ? next?.index : nil)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, DS.Space.xs)
        .background(DS.surface, in: RoundedRectangle(cornerRadius: DS.Radius.l))
        .padding(.top, DS.Space.xs)
        .padding(.bottom, 6)
    }

    /// `number` (redni broj na celom Putu) ima samo trenutni korak: on nosi „Nastavi".
    @ViewBuilder
    private func stepRow(_ step: CurriculumStep, state: StepState, number: Int?) -> some View {
        if state != .locked || isOpenForTrial([step]), let route = route(for: step) {
            NavigationLink(value: route) {
                stepLabel(step, state: state, number: number, runnable: true)
            }
            .buttonStyle(DSPressableButtonStyle())
        } else {
            // Zakljucan korak nije dodirljiv; isto vazi za korak bez odredista
            // (vidi `route(for:)`).
            stepLabel(step, state: state, number: number, runnable: false)
        }
    }

    private func stepLabel(_ step: CurriculumStep, state: StepState, number: Int?,
                           runnable: Bool) -> some View {
        let locked = state == .locked
        // Uz najveci tekst dugme ide ispod naslova, inace naslovu ne ostane mesta.
        let stacked = typeSize.isAccessibilitySize && state == .available
        let layout = stacked
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: DS.Space.s))
            : AnyLayout(HStackLayout(spacing: DS.Space.m))
        return layout {
            HStack(spacing: 13) {
                DSIcon(icon(of: step), size: 22)
                    .foregroundStyle(locked ? DS.inkMuted : DS.accent)
                VStack(alignment: .leading, spacing: 1) {
                    Text(title(of: step))
                        .font(.dsBody.weight(.semibold))
                        .foregroundStyle(locked ? DS.inkMuted : DS.ink)
                    Text(subtitle(of: step))
                        .font(.dsFootnote)
                        .foregroundStyle(DS.inkMuted)
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
            }
            stepStatus(state, runnable: runnable)
        }
        .padding(.vertical, 11)
        .frame(minHeight: 44)
        .contentShape(Rectangle())
        // `.combine` proguta ikonu stanja, pa bi VoiceOver zakljucan korak
        // procitao isto kao dostupan. Stanje se zato izgovara eksplicitno.
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilityLabel(step, number: number, runnable: runnable))
        .accessibilityValue(accessibilityState(state))
        .accessibilityHint(locked ? Loc("Zaključano — završi prethodne korake") : "")
    }

    @ViewBuilder
    private func stepStatus(_ state: StepState, runnable: Bool) -> some View {
        switch state {
        case .completed:
            DSIcon("kvacica", size: 20).foregroundStyle(DS.success)
        case .available where runnable:
            Text(Loc("Nastavi"))
                .font(.dsBody.weight(.semibold))
                .foregroundStyle(DS.onAccent)
                .padding(.horizontal, 18)
                .padding(.vertical, DS.Space.xs)
                .frame(minHeight: 40)
                .background(DS.accent, in: Capsule())
        case .available:
            Text(Loc("Uskoro"))
                .font(.dsFootnote)
                .foregroundStyle(DS.inkMuted)
        case .locked:
            DSIcon("katanac", size: 18).foregroundStyle(DS.inkMuted)
        }
    }

    private func accessibilityLabel(_ step: CurriculumStep, number: Int?, runnable: Bool) -> String {
        let text = "\(title(of: step)), \(subtitle(of: step))"
        guard let number else { return text }
        return runnable ? LocF("Nastavi, korak %lld, %@", number, text)
                        : LocF("Korak %lld, %@, uskoro dostupno", number, text)
    }

    private func accessibilityState(_ state: StepState) -> String {
        switch state {
        case .locked:    return Loc("Zaključano")
        case .available: return ""   // vec je u labeli („Nastavi…" / „uskoro dostupno")
        case .completed: return Loc("Završeno")
        }
    }

    // MARK: - Put nije dostupan

    private var unavailable: some View {
        // Sadrzaj je van koda; ako `curriculum.json` nedostaje iz bundle-a,
        // korisnik mora da vidi zasto, a ne prazan ekran.
        Text(Loc("Put nije dostupan"))
            .font(.dsBody)
            .foregroundStyle(DS.inkMuted)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(Self.sidePadding)
    }
}

// MARK: - Scena sa figurama

private struct PathFigure {
    let piece: ChessPiece
    let state: FigureState
}

/// Tamna scena na vrhu Puta, ista u obe teme: fiksna podloga, pa i fiksne boje na
/// njoj. Naslov i dnevni cilj gore, figure na podu koji ih odrazava. Visina je
/// najmanje kao na slici i raste sa tekstom; figure uvek stoje ispod teksta.
private struct PathScene: View {
    let title: String
    let subtitle: String
    let goalText: String
    let goalMet: Bool
    let figures: [PathFigure]
    /// Osvojene figure prvog dela, na polici iza; prazno dok se prvi deo igra.
    let finished: [PathFigure]
    let topInset: CGFloat
    let sidePadding: CGFloat
    let maxContentWidth: CGFloat

    @Environment(\.verticalSizeClass) private var vSize
    @State private var shelfWidth: CGFloat = 0

    private static let ink = Color(hex: "#EEF1F7")
    private static let inkSoft = Color(hex: "#C3C9D6")
    private static let success = Color(hex: "#6FCF97")
    static let glow = Color(hex: "#E0B252")
    static let silhouette = Color(hex: "#45516F")
    /// Velicina figure na slici (telefon).
    private static let baseFigure: CGFloat = 62
    /// Visina scene ispod statusne trake (slika: 276 sa trakom od 54).
    private static let minHeight: CGFloat = 222

    /// Na telefonu kao na slici; smanjuju se samo kad sest kolona ne staje, a rastu
    /// na iPad-u (telefon u pejzazu nema visine za to).
    private var figureSize: CGFloat {
        guard shelfWidth > 0, !figures.isEmpty else { return Self.baseFigure }
        let column = shelfWidth / CGFloat(max(figures.count, finished.count))
        let largest = vSize == .compact ? Self.baseFigure : max(Self.baseFigure, min(88, column * 0.75))
        return min(largest, column + 2)
    }

    /// Pod: 64 uz figuru od 62, visi samo uz vece figure.
    private var floorHeight: CGFloat { max(64, figureSize * 64 / Self.baseFigure) }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: DS.Space.xs) {
                Text(title)
                    .font(.dsSerif(37, relativeTo: .largeTitle))
                    .foregroundStyle(Self.ink)
                Text(subtitle)
                    .foregroundStyle(Self.inkSoft)
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text(goalText)
                        .foregroundStyle(Self.inkSoft)
                    if goalMet {
                        DSIcon("kvacica", size: 16)
                            .foregroundStyle(Self.success)
                            .alignmentGuide(.firstTextBaseline) { $0[.bottom] - 2 }
                    }
                }
            }
            .font(.dsBody)
            .monospacedDigit()
            .fixedSize(horizontal: false, vertical: true)
            // Scena koja pocinje ispod traka (iPad, svetla tema) ima ivicu odmah iznad naslova.
            .padding(.top, topInset > 0 || vSize == .compact ? 6 : DS.Space.l)
            .padding(.horizontal, sidePadding)

            Spacer(minLength: finished.isEmpty ? DS.Space.m : DS.Space.xl)

            if !finished.isEmpty { backShelf }
            shelf
        }
        .frame(maxWidth: maxContentWidth)
        .frame(maxWidth: .infinity, minHeight: Self.minHeight)
        .padding(.top, topInset)
        .background { backdrop.ignoresSafeArea(.container, edges: .horizontal) }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(title). \(subtitle). \(goalText)")
        .accessibilityValue(goalMet ? Loc("Cilj za danas je ispunjen") : Loc("Cilj za danas nije ispunjen"))
        .accessibilityAddTraits(.isHeader)
    }

    // MARK: Figure

    /// Polica iza: manje figure na tankoj dasci koja se gubi ka krajevima.
    private var backShelf: some View {
        VStack(spacing: 0) {
            row(finished, size: figureSize * 0.74) { figure($0) }
            LinearGradient(colors: [.clear, Self.silhouette, Self.silhouette, .clear],
                           startPoint: .leading, endPoint: .trailing)
                .frame(height: 2)
        }
        .padding(.horizontal, DS.Space.m)
        .padding(.bottom, DS.Space.l)
    }

    private var shelf: some View {
        VStack(spacing: 0) {
            row { figure($0) }
            row { image($0).scaleEffect(y: -1).opacity($0.state == .locked ? 0.05 : 0.28) }
                .mask {
                    LinearGradient(stops: [.init(color: .black, location: 0),
                                           .init(color: .clear, location: 0.55)],
                                   startPoint: .top, endPoint: .bottom)
                }
                .frame(height: floorHeight, alignment: .top)
        }
        .padding(.horizontal, DS.Space.m)
        .onGeometryChange(for: CGFloat.self) { $0.size.width - 2 * DS.Space.m } action: { shelfWidth = $0 }
    }

    private func row(@ViewBuilder _ content: @escaping (PathFigure) -> some View) -> some View {
        row(figures, size: figureSize, content)
    }

    private func row(_ figures: [PathFigure], size: CGFloat,
                     @ViewBuilder _ content: @escaping (PathFigure) -> some View) -> some View {
        HStack(spacing: 0) {
            ForEach(figures.indices, id: \.self) { i in
                content(figures[i])
                    .frame(width: size, height: size)
                    // Bez `minWidth: 0` red bi razvukao scenu preko uskog ekrana, pa
                    // sirina iz koje se racuna velicina nikad ne bi bila prava.
                    .frame(minWidth: 0, maxWidth: .infinity)
            }
        }
    }

    /// Uvek staklene figure iz aplikacije, bez obzira na izabran stil.
    private func image(_ figure: PathFigure) -> Image {
        Image(PieceImageView.assetName(figure.piece, style: .glass)).resizable()
    }

    @ViewBuilder
    private func figure(_ figure: PathFigure) -> some View {
        switch figure.state {
        case .earned:
            // Svetlost 1,22 × boja: ista slika jos jednom, sabrana.
            image(figure)
                .overlay { image(figure).opacity(0.22).blendMode(.plusLighter) }
                .compositingGroup()
        case .current:
            image(figure).shadow(color: Self.glow.opacity(0.95), radius: 9)
        case .locked:
            image(figure).renderingMode(.template)
                .foregroundStyle(Self.silhouette)
                .opacity(0.75)
        }
    }

    // MARK: Podloga

    private var backdrop: some View {
        VStack(spacing: 0) {
            GeometryReader { geo in
                // Elipsa 70 % × 90 % scene sa centrom na 38 % / 78 %. Poluprecnici
                // `EllipticalGradient`-a su isti UDEO sirine i visine, pa se crta u
                // visem okviru (× 9/7) i sece.
                let full = geo.size.height + floorHeight
                EllipticalGradient(stops: [.init(color: Color(hex: "#2B4078"), location: 0),
                                           .init(color: Color(hex: "#131B38"), location: 0.58),
                                           .init(color: Color(hex: "#0B1022"), location: 1)],
                                   center: UnitPoint(x: 0.38, y: 0.78 * 7 / 9),
                                   startRadiusFraction: 0, endRadiusFraction: 0.7)
                    .frame(width: geo.size.width, height: full * 9 / 7)
                    .frame(width: geo.size.width, height: geo.size.height, alignment: .top)
                    .clipped()
            }
            LinearGradient(colors: [Color(hex: "#0A0F20"), Color(hex: "#070A17")],
                           startPoint: .top, endPoint: .bottom)
                .frame(height: floorHeight)
        }
        // Povlacenje nanize ne otkriva svetlu podlogu iznad scene.
        .background(alignment: .top) {
            Color(hex: "#0D1429").frame(height: 1000).offset(y: -1000)
        }
    }
}

// MARK: - Statusna traka nad scenom

/// Svetao sat i baterija dok je iza njih tamna scena; inace prate temu. SwiftUI to
/// ume tek od iOS 27 (i samo sa korena aplikacije), a tema sadrzaja mora da ostane
/// izabrana. Boju trake bira najvisi prozor, pa se dok je scena vidljiva drzi prazan
/// prozor koji ne prima dodire (samo u svetloj temi; u tamnoj je traka vec svetla).
/// Kad ovaj ekran ode sa prozora (gurnut korak, drugi tab, promena jezika), ode i on.
private struct LightStatusBar: UIViewRepresentable {
    let active: Bool

    func makeUIView(context: Context) -> Anchor { Anchor() }
    func updateUIView(_ view: Anchor, context: Context) { view.active = active }

    final class Anchor: UIView {
        private var overlay: OverlayWindow?
        var active = false { didSet { refresh() } }

        override func didMoveToWindow() {
            super.didMoveToWindow()
            refresh()
        }

        private func refresh() {
            #if !targetEnvironment(macCatalyst)   // Mac nema statusnu traku
            let scene = active ? window?.windowScene : nil
            // I kad pogled predje u drugi prozor aplikacije, stari sloj mora da ode.
            guard overlay?.windowScene !== scene else { return }
            overlay?.isHidden = true
            overlay = nil
            guard let scene else { return }
            let new = OverlayWindow(windowScene: scene)
            new.windowLevel = .normal + 1
            new.isUserInteractionEnabled = false
            new.accessibilityElementsHidden = true
            new.rootViewController = LightContentController()
            new.isHidden = false
            overlay = new
            #endif
        }
    }

    /// Tastatura i citac ekrana ostaju na prozoru aplikacije.
    private final class OverlayWindow: UIWindow {
        override var canBecomeKey: Bool { false }
    }

    private final class LightContentController: UIViewController {
        override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent }
        override func loadView() {
            view = UIView()
            view.backgroundColor = .clear
        }
    }
}

// MARK: - Preview

#Preview("Svetla tema") {
    PathView(viewModel: LearnViewModel())
        .preferredColorScheme(.light)
}

#Preview("Tamna tema") {
    PathView(viewModel: LearnViewModel())
        .preferredColorScheme(.dark)
}
