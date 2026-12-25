import SwiftUI

// MARK: - Path View (ekran „Put")
//
// Okosnica v2: kurikulum iz `Content/curriculum.json` + napredak iz
// `ProgressStore`-a, spojeni u jedan spisak koraka koji se ide redom.
//
// Ekran NE drzi sopstveno stanje napretka. Sve tri sekcije (nastavak, streak,
// poglavlja) citaju isti recnik `states`, pa ne mogu da se raziđu: nemoguce je
// da kartica „Nastavi" pokazuje jedan korak a lista drugi.
//
// `ProgressStore` je `@Observable`, pa se ekran sam prekrsti kad se korak
// zavrsi u lekciji — koja je u tom trenutku gurnuta na navigacioni stek iznad
// ovog ekrana.
//
// Bez bedzeva i konfeta (spec 5.4): streak i napredak poglavlja („1/3") su
// podatak, ne nagrada. Raspored (dizajn § 8) je isti na Androidu.

struct PathView: View {

    @Environment(\.horizontalSizeClass) private var hSize

    /// Model istrazivaca figura. Ne koristi ga ovaj ekran nego
    /// `LessonPieceExplorer` duboko u rendereru lekcije; podignut je u
    /// `ContentView`-u da se ne pravi tokom animacije prelaska taba, pa ovde
    /// samo prolazi kroz okruzenje — isto kao na ekranu Puta.
    var viewModel: LearnViewModel

    private var curriculum: Curriculum? { CurriculumRepository.shared.curriculum }
    private var store: ProgressStore { ProgressStore.shared }

    /// Citanje `effectiveCode` unutar `body`-ja je i pretplata na promenu
    /// jezika (`@Observable` belezi pristup) — vidi `PathView`.
    private var language: String { LocalizationManager.shared.effectiveCode }

    /// Stanje svakog koraka po id-ju. Jedan izvor za sve tri sekcije ekrana.
    private var states: [String: StepState] {
        guard let curriculum else { return [:] }
        return store.stepStates(for: curriculum)
    }

    /// Prvi dostupan korak — to je „Nastavi". `nil` znaci da je put predjen.
    private func nextStep(_ states: [String: StepState]) -> (index: Int, step: CurriculumStep)? {
        guard let curriculum else { return nil }
        let all = curriculum.chapters.flatMap(\.steps)
        guard let i = all.firstIndex(where: { states[$0.id] == .available }) else { return nil }
        return (i + 1, all[i])   // redni broj je 1-baziran, za „Korak %lld"
    }

    private func completion(of chapter: Chapter, _ states: [String: StepState]) -> Double {
        let done = chapter.steps.filter { states[$0.id] == .completed }.count
        return chapter.steps.isEmpty ? 0 : Double(done) / Double(chapter.steps.count)
    }

    /// Naslovi poglavlja postoje samo na `sr` i `en`, a aplikacija ima 8 jezika.
    /// Zato ekran pada nazad SAM, istim lancem koji `LessonRepository` koristi
    /// za lekcije: trazeni jezik → en → sr. Prazan string je poslednja odbrana
    /// od poglavlja bez ijednog naslova; bolje bezimeno nego „nil".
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
        case .practice(_, let count, _): return LocF("Vežba · %lld", count)
        case .test(_, let count, _):     return LocF("Test · %lld", count)
        case .game:                      return Loc("Partija")
        }
    }

    private func icon(of step: CurriculumStep) -> String {
        switch step.kind {
        case .lesson:   return "book.fill"
        case .practice: return "puzzlepiece.fill"
        case .test:     return "checkmark.seal.fill"
        case .game:     return "cpu"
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
    /// roditelj osvezi. Kartica „Nastavi" pokazuje na PRVI dostupan korak, pa
    /// cim se korak zavrsi ta kartica pokazuje na sledeci — i gurnuti ekran bi
    /// se promenio pod korisnikom, tacno u trenutku kad zavrsi partiju ili
    /// vezbu: umesto „Korak je zavrsen" dobio bi sledecu lekciju. Vrednost
    /// zaledjuje odrediste u trenutku dodira.
    private enum StepRoute: Hashable {
        case lesson(lessonId: String, stepId: String)
        case practice(CurriculumStep)   // i `practice` i `test` — vidi `StepPracticeView`
        case game(difficulty: GameDifficulty, startFEN: String?, stepId: String)
    }

    /// JEDINO mesto koje zna gde korak vodi. Kartica „Nastavi" i red u listi su
    /// pre ovoga sami birali odrediste, pa bi svaki novi pokretac morao da menja
    /// oba — i razisli bi se cim jedan bude propusten. `nil` znaci korak bez
    /// odredista; pozivalac tada mora i da IZGLEDA neaktivno.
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
        case .game(let difficulty, let startFEN):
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
            return .game(difficulty: level, startFEN: startFEN, stepId: step.id)
        }
    }

    @ViewBuilder
    private func destination(for route: StepRoute) -> some View {
        switch route {
        case .lesson(let lessonId, let stepId):
            LessonDetailView(lessonId: lessonId, stepId: stepId)
        case .practice(let step):
            StepPracticeView(step: step)
        case .game(let difficulty, let startFEN, let stepId):
            StepGameView(stepId: stepId, difficulty: difficulty, startFEN: startFEN)
        }
    }

    // MARK: - Body

    /// Najveca sirina kolone Puta na tabletu (spec § 8, § 13: „kolona do 720,
    /// centrirana"). Na telefonu je ekran uzi, pa se nista ne menja.
    private static let maxColumnWidth: CGFloat = 720

    var body: some View {
        NavigationStack {
            ZStack {
                AppBackgroundView()

                ScrollView {
                    VStack(alignment: .leading, spacing: DS.Space.l) {
                        // Naslov zivi u sadrzaju, a nav bar je sakriven — vidi
                        // isto objasnjenje u `PathView`.
                        Text(Loc("Put"))
                            .font(.dsTitle)
                            .foregroundStyle(DS.ink)
                            .padding(.top, DS.Space.xs)

                        if curriculum == nil {
                            unavailableCard
                        } else {
                            // `states` se racuna JEDNOM i prosledjuje dalje —
                            // tri sekcije koje bi ga svaka za sebe racunale
                            // mogle bi da se raziđu ako se napredak promeni
                            // usred iscrtavanja.
                            loaded(states)
                        }

                        Spacer(minLength: DS.Space.l)
                    }
                    .padding(.horizontal, DS.Space.l)
                    .padding(.vertical, DS.Space.m)
                    .frame(maxWidth: Self.maxColumnWidth)
                    .frame(maxWidth: .infinity)
                }
                .safeAreaPadding(.bottom, FloatingTabBar.clearance(hSize))
            }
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
        .environment(viewModel)
    }

    @ViewBuilder
    private func loaded(_ states: [String: StepState]) -> some View {
        continueCard(states)
        streakCard
        chapters(states)
    }

    // MARK: - Nastavak

    private func chapter(containing step: CurriculumStep) -> Chapter? {
        curriculum?.chapters.first { $0.steps.contains { $0.id == step.id } }
    }

    @ViewBuilder
    private func continueCard(_ states: [String: StepState]) -> some View {
        if let next = nextStep(states) {
            if let route = route(for: next.step) {
                NavigationLink(value: route) { continueLabel(next, runnable: true) }
                    .buttonStyle(.plain)
            } else {
                // Korak bez odredista (vidi `route(for:)`) — stoji mirno.
                continueLabel(next, runnable: false)
            }
        } else {
            HStack(spacing: DS.Space.m) {
                Image(systemName: "checkmark.circle.fill")
                    .font(.dsHeading)
                    .foregroundStyle(DS.success)
                Text(Loc("Ceo put je pređen!"))
                    .font(.dsHeading)
                    .foregroundStyle(DS.ink)
                Spacer(minLength: 0)
            }
            .padding(DS.Space.l)
            .frame(maxWidth: .infinity, alignment: .leading)
            .dsCard(radius: DS.Radius.l) // spec § 3: surface + 1 pt line
        }
    }

    /// Dugme „Nastavi" (spec § 8): „Nastavi: Vežba · 5" u jednom redu, poglavlje
    /// ispod kao `Type.caption`; `onAccent` na `accent` (8,53 / 6,71), `Radius.m`
    /// kao svako primarno dugme (§ 3).
    ///
    /// `runnable` razdvaja izgled od ponasanja: kartica koja nigde ne vodi NE
    /// SME da izgleda isto kao ona koja vodi — to je najistaknutiji element
    /// ekrana. Sa isporucenim kurikulumom svi tipovi koraka imaju pokretac, pa
    /// je neaktivna grana rezerva za korak bez odredista (vidi `route(for:)`).
    private func continueLabel(_ next: (index: Int, step: CurriculumStep),
                               runnable: Bool) -> some View {
        let ink = runnable ? DS.onAccent : DS.inkMuted
        let stepTitle = title(of: next.step)
        let chapterTitle = chapter(containing: next.step).map { title(of: $0) }
        return HStack(alignment: .center, spacing: DS.Space.m) {
            Image(systemName: icon(of: next.step))
                .font(.dsHeading)
                .foregroundStyle(ink)
                .frame(width: 28)
            VStack(alignment: .leading, spacing: DS.Space.xs) {
                Text(runnable ? LocF("Nastavi: %@", stepTitle)
                              : "\(Loc("Uskoro")) · \(stepTitle)")
                    .font(.dsHeading.weight(.bold))
                    .foregroundStyle(runnable ? DS.onAccent : DS.ink)
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)
                if let chapterTitle {
                    Text(chapterTitle)
                        .font(.dsCaption)
                        .foregroundStyle(ink)
                }
            }
            Spacer(minLength: 0)
            if runnable {
                Image(systemName: "chevron.right")
                    .font(.dsCaption.weight(.semibold))
                    .foregroundStyle(DS.onAccent)
            }
        }
        .padding(DS.Space.l)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(runnable ? AnyShapeStyle(DS.accent) : AnyShapeStyle(DS.fill),
                    in: RoundedRectangle(cornerRadius: DS.Radius.m))
        .accessibilityElement(children: .combine)
        .accessibilityLabel(runnable
            ? LocF("Nastavi, korak %lld, %@", next.index, stepTitle)
            : LocF("Korak %lld, %@, uskoro dostupno", next.index, stepTitle))
    }

    // MARK: - Streak i dnevni cilj

    /// Niz dana i dnevni cilj (spec § 8): „1 dan zaredom / 2 dana / 5 dana" i
    /// „Danas: 1 / 1 korak" sa trakom — oba kroz mnozine (`LocPlural`).
    private var streakCard: some View {
        let goal = store.dailyGoal
        let goalMet = store.goalMetToday
        let goalText = goal.countsPuzzles
            ? LocPlural("Danas: %lld / %lld zadatak", goal.goal, goal.done, goal.goal)
            : LocPlural("Danas: %lld / %lld korak", goal.goal, goal.done, goal.goal)
        return VStack(alignment: .leading, spacing: DS.Space.m) {
            HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                Text(store.currentStreak.formatted(.number.locale(LocalizationManager.shared.locale)))
                    .font(.dsTitle)
                    .foregroundStyle(DS.ink)
                // Množina po broju (spec § 3): „1 dan zaredom", „2 dana zaredom".
                Text(LocPlural("dana zaredom", store.currentStreak))
                    .font(.dsBody)
                    .foregroundStyle(DS.inkMuted)
                Spacer(minLength: 0)
            }
            .accessibilityElement(children: .combine)

            VStack(alignment: .leading, spacing: DS.Space.s) {
                HStack(spacing: DS.Space.s) {
                    Text(goalText)
                        .font(.dsBody)
                        .foregroundStyle(DS.ink)
                        .monospacedDigit()
                    Spacer(minLength: 0)
                    if goalMet {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.dsBody)
                            .foregroundStyle(DS.success)
                    }
                }
                progressBar(goal.fraction, tint: goalMet ? DS.success : DS.accent)
            }
            .accessibilityElement(children: .combine)
            .accessibilityLabel(goalText)
            .accessibilityValue(goalMet ? Loc("Cilj za danas ispunjen") : Loc("Cilj za danas nije ispunjen"))
        }
        .padding(DS.Space.l)
        .frame(maxWidth: .infinity, alignment: .leading)
        .dsCard(radius: DS.Radius.l) // spec § 3: surface + 1 pt line
    }

    // MARK: - Poglavlja

    @ViewBuilder
    private func chapters(_ states: [String: StepState]) -> some View {
        ForEach(curriculum?.chapters ?? [], id: \.id) { chapter in
            let done = chapter.steps.filter { states[$0.id] == .completed }.count
            let allLocked = !chapter.steps.isEmpty
                && chapter.steps.allSatisfy { (states[$0.id] ?? .locked) == .locked }
            Group {
                if allLocked {
                    lockedChapter(chapter)
                } else {
                    openChapter(chapter, done: done, states)
                }
            }
            .dsCard(radius: DS.Radius.l) // spec § 3: surface + 1 pt line
        }
    }

    /// P3 (spec § 8): poglavlje u kom je sve zakljucano je jedan red —
    /// naslov · „3 koraka" · katanac. Spisak koraka koje jos ne moze da otvori
    /// samo produzava ekran.
    private func lockedChapter(_ chapter: Chapter) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
            Text(title(of: chapter))
                .font(.dsHeading)
                .foregroundStyle(DS.ink)
            Text(verbatim: "· \(LocPlural("%lld koraka", chapter.steps.count))")
                .font(.dsCaption)
                .foregroundStyle(DS.inkMuted)
            Spacer(minLength: DS.Space.s)
            Image(systemName: "lock.fill")
                .font(.dsBody)
                .foregroundStyle(DS.inkMuted)
        }
        .padding(DS.Space.l)
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .combine)
        .accessibilityLabel(String("\(title(of: chapter)), \(LocPlural("%lld koraka", chapter.steps.count))"))
        .accessibilityValue(Loc("Zaključano"))
    }

    private func openChapter(_ chapter: Chapter, done: Int,
                             _ states: [String: StepState]) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                Text(title(of: chapter))
                    .font(.dsHeading)
                    .foregroundStyle(DS.ink)
                Spacer(minLength: DS.Space.s)
                // „1/3" na obe platforme (spec § 8; iOS je ranije pisao „0%").
                Text(verbatim: "\(done)/\(chapter.steps.count)")
                    .font(.dsCaption)
                    .foregroundStyle(DS.inkMuted)
                    .monospacedDigit()
            }
            .padding(.horizontal, DS.Space.l)
            .padding(.top, DS.Space.l)
            .padding(.bottom, DS.Space.s)

            // Traka 4 pt ispod naslova, `accent` na `fill` (7,08 / 5,69).
            progressBar(completion(of: chapter, states), tint: DS.accent)
                .padding(.horizontal, DS.Space.l)
                .padding(.bottom, DS.Space.s)

            ForEach(Array(chapter.steps.enumerated()), id: \.element.id) { index, step in
                let state = states[step.id] ?? .locked
                if index > 0 {
                    // Razdelnik se ne crta uz istaknut (trenutni) red — `fill`
                    // ploca je sama granica.
                    let prev = states[chapter.steps[index - 1].id] ?? .locked
                    Rectangle()
                        .fill(state == .available || prev == .available ? Color.clear : DS.line)
                        .frame(height: 1)
                        .padding(.leading, DS.Space.l + 28 + DS.Space.m)
                }
                stepRow(step, state: state)
            }
        }
        .padding(.bottom, DS.Space.s)
    }

    private func progressBar(_ value: Double, tint: Color) -> some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(DS.fill)
                Capsule().fill(tint)
                    .frame(width: max(0, min(1, value)) * geo.size.width)
            }
        }
        .frame(height: 4)
        .accessibilityHidden(true)
    }

    @ViewBuilder
    private func stepRow(_ step: CurriculumStep, state: StepState) -> some View {
        if state != .locked, let route = route(for: step) {
            NavigationLink(value: route) {
                stepLabel(step, state: state, runnable: true)
            }
            .buttonStyle(.plain)
        } else {
            // Zakljucan korak nije dodirljiv; isto vazi za korak bez odredista
            // (vidi `route(for:)`).
            stepLabel(step, state: state, runnable: false)
        }
    }

    /// Red koraka (spec § 8): ikona vrste levo, naslov (`ink`; zakljucan
    /// `inkMuted`), a STATUS ikonom 24 desno — zavrseno `checkmark.circle.fill`
    /// u `success`, trenutni `play.circle.fill` u `accent`, zakljucano `lock` u
    /// `inkMuted`. Trenutni korak je istaknut `fill` plocom, `Radius.m`.
    private func stepLabel(_ step: CurriculumStep, state: StepState, runnable: Bool) -> some View {
        let isCurrent = state == .available
        return HStack(spacing: DS.Space.m) {
            ZStack {
                RoundedRectangle(cornerRadius: DS.Radius.s)
                    .fill(state == .locked ? DS.fill : DS.accent.opacity(0.16))
                    .frame(width: 28, height: 28)
                Image(systemName: icon(of: step))
                    .font(.dsCaption)
                    .foregroundStyle(state == .locked ? DS.inkMuted : DS.accent)
            }

            Text(title(of: step))
                .font(isCurrent ? .dsBody.weight(.semibold) : .dsBody)
                .foregroundStyle(state == .locked ? DS.inkMuted : DS.ink)
                .multilineTextAlignment(.leading)

            Spacer(minLength: DS.Space.s)

            statusIcon(state, runnable: runnable)
                .font(.system(size: 24))
                .frame(width: 24, height: 24)
        }
        .padding(.horizontal, DS.Space.s)
        .padding(.vertical, DS.Space.m)
        .background(isCurrent ? DS.fill : Color.clear,
                    in: RoundedRectangle(cornerRadius: DS.Radius.m))
        .padding(.horizontal, DS.Space.s)
        .contentShape(Rectangle())
        // `.combine` proguta ikonu stanja, pa bi VoiceOver zakljucan korak
        // procitao isto kao dostupan. Stanje se zato izgovara eksplicitno.
        .accessibilityElement(children: .combine)
        .accessibilityLabel(title(of: step))
        .accessibilityValue(accessibilityState(state))
        .accessibilityHint(state == .locked
                           ? Loc("Zaključano — završi prethodne korake") : "")
    }

    @ViewBuilder
    private func statusIcon(_ state: StepState, runnable: Bool) -> some View {
        switch state {
        case .completed:
            Image(systemName: "checkmark.circle.fill").foregroundStyle(DS.success)
        case .available:
            Image(systemName: "play.circle.fill").foregroundStyle(runnable ? DS.accent : DS.inkMuted)
        case .locked:
            Image(systemName: "lock.fill").foregroundStyle(DS.inkMuted)
        }
    }

    private func accessibilityState(_ state: StepState) -> String {
        switch state {
        case .locked:    return Loc("Zaključano")
        case .available: return Loc("Dostupno")
        case .completed: return Loc("Završeno")
        }
    }

    // MARK: - Put nije dostupan

    private var unavailableCard: some View {
        // Sadrzaj je van koda; ako `curriculum.json` nedostaje iz bundle-a,
        // korisnik mora da vidi zasto, a ne prazan ekran.
        Text(Loc("Put nije dostupan"))
            .font(.dsBody)
            .foregroundStyle(DS.inkMuted)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(DS.Space.l)
            .dsCard(radius: DS.Radius.l) // spec § 3: surface + 1 pt line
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
