import SwiftUI

// MARK: - Lesson Detail View
//
// Od Faze 3 ovaj ekran vise ne zna sadrzaj lekcije. Uzima dokument iz
// `LessonRepository`-ja i predaje blokove `LessonRenderer`-u; njemu ostaje
// samo zaglavlje i okvir za skrolovanje.
//
// `GeometryReader` + `.frame(width:)` nisu ukras: bez njih se sadrzaj lekcije
// preliva vodoravno (popravka od 2026-06-28).

struct LessonDetailView: View {

    let lessonId: String

    /// Id koraka Puta iz kojeg je lekcija otvorena, ili `nil` ako je otvorena
    /// iz liste lekcija (tab Učenje).
    ///
    /// Od ovoga zavisi SAMO dugme na dnu: korak se zavrsava tek kad korisnik
    /// dodje do kraja i POTVRDI (spec 5.1). Da se `ProgressStore` zove bez ovog
    /// razlikovanja, obicno listanje lekcija bi tiho zavrsavalo korake Puta —
    /// napredak koji korisnik nije zaradio.
    var stepId: String? = nil

    @Environment(\.dismiss) private var dismiss

    /// Citanje `effectiveCode` unutar `body`-ja je i pretplata: `@Observable`
    /// belezi pristup i bez uskladistene reference, pa ekran prati promenu
    /// jezika i kad je gurnut na navigacioni stek.
    private var document: LessonDocument? {
        LessonRepository.shared.lesson(id: lessonId,
                                       language: LocalizationManager.shared.effectiveCode)
    }

    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.verticalSizeClass) private var vSize
    /// Položaj oznaka blokova sa tablom (iPad pejzaž) u prostoru skrola.
    @State private var markerY: [Int: CGFloat] = [:]

    var body: some View {
        GeometryReader { geo in
            ZStack {
                AppBackgroundView()

                // Spec § 13: tablet = `regular` širina. Dve kolone (spec § 9) samo u
                // pejzažu i uz dovoljno visine — iPhone Max u pejzažu je takođe
                // `regular`, ali bi mu kolona table ispala ~250 pt.
                // § 13: tablet = `regular` u obe ose (isti uslov kao Igra/Zadaci).
                let isTablet = hSize == .regular && vSize == .regular
                let twoColumn = isTablet && geo.size.width > geo.size.height
                    && geo.size.height >= 480
                    && (document?.blocks.contains { $0.carriesBoard } ?? false)

                if twoColumn, let document {
                    twoColumnLayout(document, size: geo.size)
                } else {
                    // Lekcija je dokument koji se čita uspravno, pa se tabla računa
                    // po portretnom pravilu (telefon do 560, tablet do 800); kolona
                    // teksta (640) je na tabletu ionako uža.
                    let boardCap = BoardSizing.boardSide(width: geo.size.width, height: geo.size.height,
                                                         isTablet: isTablet, isLandscape: false)
                    // Telefon u portretu: table izlaze iz umetka kolone i idu do
                    // ivica ekrana.
                    let bleed = !isTablet && geo.size.width < geo.size.height
                    // Jedna kolona: tekst do 640 (spec § 9), centrirana.
                    ScrollView(.vertical, showsIndicators: true) {
                        content(boardMode: .inline)
                            .frame(maxWidth: Self.textMaxWidth)
                            .padding(.horizontal, lessonInset)
                            .frame(width: geo.size.width)
                            .padding(.bottom, 40)
                    }
                    .safeAreaPadding(.bottom, FloatingTabBar.clearance(hSize))
                    .environment(\.lessonBoardMaxSide, boardCap)
                    .environment(\.lessonBoardBleed, bleed ? lessonInset : 0)
                }
            }
        }
        // Naslov lekcije je na samom ekranu (serif), pa traka nosi samo „nazad".
        // Sistemska traka ostaje zbog prevlačenja za povratak; `navigationTitle`
        // imenuje ovaj ekran u istoriji navigacije.
        .navigationTitle(document?.title ?? "")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Color.clear
                    .frame(width: 1, height: 1)
                    .accessibilityHidden(true)
            }
        }
        .toolbarBackground(DS.navBar, for: .navigationBar)
    }

    // MARK: - Zavrsetak koraka Puta

    /// Vidi se samo kad je lekcija otvorena iz Puta. Vec zavrsen korak ne nudi
    /// dugme nego samo potvrdu — `completeStep` je ionako idempotentan, ali
    /// dugme koje ne menja nista je gore od nikakvog dugmeta.
    @ViewBuilder
    private func stepFooter(_ stepId: String) -> some View {
        let done = ProgressStore.shared.snapshot.completedSteps.contains(stepId)

        VStack(spacing: DS.Space.l) {
            Rectangle()
                .fill(DS.line)
                .frame(height: 1)

            if done {
                HStack(spacing: DS.Space.s) {
                    DSIcon("kvacica", size: 20)
                        .foregroundStyle(DS.success)
                    Text(Loc("Korak je završen"))
                        .foregroundStyle(DS.inkMuted)
                }
                .font(.dsBody)
            } else {
                Button {
                    ProgressStore.shared.completeStep(stepId)
                    Haptics.notification(.success)
                    dismiss()
                } label: {
                    Text(Loc("Završi korak"))
                }
                .buttonStyle(DSPrimaryButtonStyle())
            }
        }
        .padding(.top, DS.Space.s)
    }

    // MARK: - Sadržaj (isti u jednoj i u dve kolone)

    /// Spec § 9: tekst lekcije na iPad-u u koloni do 640.
    static let textMaxWidth: CGFloat = 640

    @ViewBuilder
    private func content(boardMode: LessonBoardMode) -> some View {
        VStack(alignment: .leading, spacing: DS.Space.l) {
            if let document {
                lessonHeader(document)
                LessonRenderer(blocks: document.blocks, boardMode: boardMode)
            } else {
                // Sadrzaj je van koda; ako fajl nedostaje iz bundle-a korisnik
                // mora da vidi zasto, a ne prazan ekran.
                Text(Loc("Lekcija nije dostupna"))
                    .font(.dsBody)
                    .foregroundStyle(DS.inkMuted)
                    .padding(.vertical, 40)
            }

            if document != nil, let stepId {
                stepFooter(stepId)
            }
        }
    }

    /// iPad pejzaž (spec § 9): tekst 480–520 levo, tabla desno i lepljiva dok
    /// tekst skroluje. Desno je tabla bloka do kog je čitalac stigao — poslednja
    /// oznaka iznad sredine vidnog polja. Sve table ostaju u hijerarhiji (napredak
    /// u vežbi ne nestaje kad čitalac skroluje dalje), neaktivne su skrivene.
    /// Kolona table: zajednička funkcija `BoardSizing.boardSide` (tablet, pejzaž),
    /// uz granice ovog rasporeda — tekst bar 480, prostor za dugmad ispod table.
    private func twoColumnLayout(_ document: LessonDocument, size: CGSize) -> some View {
        let gutter = DS.Space.xl
        // Desna kolona ima ivicu za okvir ishoda vežbe.
        let edge = DS.Space.m
        let shared = BoardSizing.boardSide(width: size.width, height: size.height,
                                           isTablet: true, isLandscape: true)
        let boardCol = max(280, min(size.height - 160, size.width - 480 - gutter * 3, shared))
        let textCol = min(520, max(480, size.width - boardCol - gutter * 3))
        let boardIndices = document.blocks.indices.filter { document.blocks[$0].carriesBoard }
        let viewportMid = size.height / 2
        let active = boardIndices.last { (markerY[$0] ?? .infinity) <= viewportMid } ?? boardIndices.first

        return HStack(alignment: .top, spacing: gutter - edge) {
            ScrollView(.vertical, showsIndicators: true) {
                content(boardMode: .markers(activeIndex: active))
                    .padding(.bottom, 40)
            }
            .coordinateSpace(name: "lessonScroll")
            .onPreferenceChange(LessonMarkerYKey.self) { markerY = $0 }
            .frame(width: textCol)

            ScrollView(.vertical, showsIndicators: false) {
                ZStack(alignment: .top) {
                    ForEach(boardIndices, id: \.self) { i in
                        let isActive = i == active
                        LessonBoardBlock(block: document.blocks[i])
                            .opacity(isActive ? 1 : 0)
                            .allowsHitTesting(isActive)
                            .accessibilityHidden(!isActive)
                    }
                }
                .padding(.vertical, DS.Space.l)
                .padding(.horizontal, edge)
            }
            .frame(width: boardCol + 2 * edge)
            .environment(\.lessonBoardMaxSide, boardCol)
        }
        .frame(maxWidth: .infinity)
        .safeAreaPadding(.bottom, FloatingTabBar.clearance(hSize))
    }

    // MARK: - Lesson Header

    /// Naslov (serif 33) i podnaslov.
    private func lessonHeader(_ document: LessonDocument) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(document.title)
                .font(.dsScreen)
                .foregroundStyle(DS.ink)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityAddTraits(.isHeader)
            Text(document.subtitle)
                .font(.appFont(.callout))
                .foregroundStyle(DS.inkMuted)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.top, DS.Space.xs)
    }
}

// MARK: - Preview

#Preview {
    NavigationStack {
        LessonDetailView(lessonId: "board-and-pieces")
    }
    // `LessonPieceExplorer` cita model iz okruzenja — vidi PathView.
    .environment(LearnViewModel())
}
