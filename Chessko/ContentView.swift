import SwiftUI

struct ContentView: View {
    // Initialized at app launch — not during tab-switch animation
    @State private var gameViewModel   = GameViewModel()
    @State private var puzzleViewModel = PuzzleViewModel()
    @State private var learnViewModel  = LearnViewModel()
    @State private var localization    = LocalizationManager.shared

    /// Sačuvana online partija iz prethodnog pokretanja → odmah se otvara. Čita se
    /// `UserDefaults` direktno; `OnlineViewModel.shared` se ovde NE dodiruje dok
    /// takve partije nema (pravi GameViewModel, motor i vezu).
    @State private var showOnlineAtLaunch = OnlineViewModel.hasStoredGame
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.horizontalSizeClass) private var hSize

    @AppStorage("appColorScheme") private var colorSchemePref: String = "system"

    private var preferredColorScheme: ColorScheme? {
        switch colorSchemePref {
        case "light": return .light
        case "dark":  return .dark
        default:      return nil
        }
    }

    @State private var selectedTab: AppTab = .game
    @State private var openDialogs: [UUID: AppTab] = [:]
    /// Ponovljen dodir na „Put" vraća na početak taba, kao na sistemskoj traci.
    @State private var pathReselected = 0

    // Neizabran tab sistemske trake (`inkMuted`) se podesava jednom, u `ChesskoApp.init`.

    var body: some View {
        // Uzak prozor (telefon): sopstvena puna traka ispod sadržaja — sistemska
        // na novom iOS-u lebdi preko njega. Širok prozor: sistemska traka.
        // `TabView` je u oba slučaja isti pogled na istom mestu, pa prelaz (Split
        // View, veliki iPhone u pejzažu) čuva izabran tab i stanje svakog taba.
        let compact = hSize == .compact
        let barVisibility: Visibility = compact ? .hidden : .automatic

        VStack(spacing: 0) {
            TabView(selection: $selectedTab) {
                GameView(viewModel: gameViewModel, localization: localization)
                    .toolbar(barVisibility, for: .tabBar)
                    .tabItem { tabItemLabel(.game) }
                    .environment(\.appTab, .game)
                    .tag(AppTab.game)

                PuzzleView(viewModel: puzzleViewModel)
                    .toolbar(barVisibility, for: .tabBar)
                    .tabItem { tabItemLabel(.puzzles) }
                    .environment(\.appTab, .puzzles)
                    .tag(AppTab.puzzles)

                PathView(viewModel: learnViewModel, reselected: pathReselected)
                    .toolbar(barVisibility, for: .tabBar)
                    .tabItem { tabItemLabel(.path) }
                    .environment(\.appTab, .path)
                    .tag(AppTab.path)
            }

            if compact {
                let dimmed = openDialogs.values.contains(selectedTab)
                ChesskoTabBar(selection: $selectedTab, onReselect: { if $0 == .path { pathReselected += 1 } })
                    .accessibilityHidden(dimmed)
                    // Zatamnjenje i prima dodire: ispod otvorenog dijaloga tab se ne menja.
                    .overlay {
                        DS.scrim
                            .ignoresSafeArea(edges: [.bottom, .horizontal])
                            .opacity(dimmed ? 1 : 0)
                            .contentShape(Rectangle())
                            .onTapGesture {}
                            .allowsHitTesting(dimmed)
                            .animation(.easeInOut(duration: 0.2), value: dimmed)
                    }
            }
        }
        .environment(\.openDialogs, $openDialogs)
        .tint(DS.accent)
        .fullScreenCover(isPresented: $showOnlineAtLaunch) {
            OnlineGameView()
        }
        .onChange(of: scenePhase) { _, phase in
            // Ekran igre preko interneta sam prati `scenePhase`; ovde samo kad
            // ceka sacuvana partija a ekran je zatvoren (sprecava stvaranje `shared`).
            if !showOnlineAtLaunch, !OnlineViewModel.isCoverOpen, OnlineViewModel.hasStoredGame {
                OnlineViewModel.shared.scenePhaseChanged(phase)
            }
        }
        .preferredColorScheme(preferredColorScheme)
        // Rebuild the whole tree when the language changes so every Text
        // re-resolves against the newly selected .lproj bundle.
        .id(localization.refreshID)
        .environment(\.locale, localization.locale)
    }
}

private extension ContentView {
    /// Stavka sistemske trake (širok prozor) — iste ikonice kao `ChesskoTabBar`.
    func tabItemLabel(_ tab: AppTab) -> some View {
        Label {
            Text(tab.title)
        } icon: {
            Image(tab.icon(selected: selectedTab == tab)).renderingMode(.template)
        }
    }
}

// MARK: - Tabovi

enum AppTab: Hashable, CaseIterable {
    case game, puzzles, path

    var title: LocalizedStringKey {
        switch self {
        case .game: return "Igra"
        case .puzzles: return "Zadaci"
        case .path: return "Put"
        }
    }

    /// Samo „Igra" ima i pun oblik; ostala dva pri izboru menjaju samo boju.
    func icon(selected: Bool) -> String {
        switch self {
        case .game: return selected ? "ui.igra_fill" : "ui.igra"
        case .puzzles: return "ui.zadaci"
        case .path: return "ui.put"
        }
    }
}

/// Puna traka tabova za uzak prozor: podloga `ground`, bez indikatora, izabran
/// `accent`, ostali `inkMuted`. Stoji ISPOD sadržaja, ne preko njega.
struct ChesskoTabBar: View {
    @Binding var selection: AppTab
    let onReselect: (AppTab) -> Void

    var body: some View {
        HStack(spacing: 0) {
            ForEach(AppTab.allCases, id: \.self) { tab in
                let selected = tab == selection
                Button {
                    if selected { onReselect(tab) } else { selection = tab }
                } label: {
                    VStack(spacing: DS.Space.xs) {
                        Image(tab.icon(selected: selected))
                            .renderingMode(.template)
                            .resizable()
                            .scaledToFit()
                            .frame(width: 24, height: 24)
                            .accessibilityHidden(true)
                        Text(tab.title)
                            .dsTabLabel()
                            .lineLimit(1)
                    }
                    .foregroundStyle(selected ? DS.accent : DS.inkMuted)
                    .frame(maxWidth: .infinity, minHeight: 52)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(selected ? [.isSelected] : [])
                .accessibilityShowsLargeContentViewer {
                    Image(tab.icon(selected: selected)).renderingMode(.template)
                    Text(tab.title)
                }
            }
        }
        // Kao sistemska traka: natpisi ne rastu preko ove granice, a veći prikaz
        // daje „large content viewer".
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .background(DS.ground.ignoresSafeArea(edges: [.bottom, .horizontal]))
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
    }
}

/// Koliko sadržaj taba mora da ostavi dole zbog LEBDEĆE sistemske trake: samo u
/// širokom prozoru. U uskom je traka puna i stoji ispod sadržaja.
enum FloatingTabBar {
    static func clearance(_ hSize: UserInterfaceSizeClass?) -> CGFloat {
        hSize == .compact ? 0 : 24
    }
}

#Preview("Svetla tema") {
    ContentView()
        .preferredColorScheme(.light)
}

#Preview("Tamna tema") {
    ContentView()
        .preferredColorScheme(.dark)
}
