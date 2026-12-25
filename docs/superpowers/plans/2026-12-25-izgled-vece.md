# Izgled „Veče" (2.7) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Preneti odobreni izgled „Veče" na sve ekrane iOS i Android aplikacije, bez ijedne nove funkcije igre.

**Architecture:** Prvo zajednička osnova (fontovi, boje, ikonice, veličina table, traka tabova, komponente), pa ekran po ekran. Svaki task menja obe platforme u istom commit-u; ViewModel-i, modeli, motor, server i formati čuvanja se ne diraju.

**Tech Stack:** SwiftUI (iOS 18), Jetpack Compose (minSdk 26), SwiftPM testovi, JUnit.

**Spec:** `docs/superpowers/specs/2026-12-25-izgled-vece-design.md`. Slike: `chessko-dizajn-snimci/pravci-chessko-3/izabran-A/*.png` (nisu u git-u, postoje na disku), HTML izvor `…/izvor/s2.py` i `s.css`.

## Global Constraints

- Boje, skala i nijanse table: tačno iz tabela u spec-u.
- Bez novih zavisnosti (SPM, Gradle). `project.pbxproj` se ne menja; **nikad** `create_xcode_project.py` ni `xcodegen`. Nov Swift fajl traži ručni unos u `project.pbxproj` → zato nov kod ide u postojeće fajlove, osim ako task izričito kaže drugačije.
- Fontovi i sadržaj na iOS-u idu kroz `Chessko/Content/` (folder-referenca).
- Tekst u kodu: svaki nov ključ na svih 8 jezika, iOS preko `build_localizations.py` + `Localizable.xcstrings`, Android `Loc.kt`; isti tekst na obe. Srpski: „ti", rodno neutralno, bez emoji-ja u novim tekstovima.
- Dodir najmanje 44 pt / 48 dp. Ikona uz tekst je dekorativna; ikona sama ima opis.
- Fiksna podloga dobija fiksne boje (sat, scena na Putu), tokenizovana podloga tokene.
- 6 tema i 5 stilova ostaju. `BoardView` gestovi, animacije i `allowsStyleSwipe` se ne diraju.
- Dinamička veličina teksta: visine su najmanje, ne fiksne.
- Ne dirati `chessko-dizajn-snimci/` niti ga stage-ovati. Bez push-a. Emulator samo u Tasku 10, `-gpu host`, odmah ugašen.
- Provere pre commit-a svakog taska: sve, svaki put, ali **istovremeno u jednom koraku** kao nezavisni delovi (`nice -n 10`): (a) `swift build --build-tests`, pa paralelno `swift test --skip-build --filter Perft` i `swift test --skip-build --skip Perft`; (b) `xcodebuild -project Chessko.xcodeproj -scheme Chessko -destination 'generic/platform=iOS Simulator' build`; (c) `cd ChesskoAndroid && rm -rf app/build/test-results/testDebugUnitTest && ./gradlew testDebugUnitTest assembleDebug` (broj testova iz XML-a). Tokom rada pokretati samo ciljani test.
- Commit poruke se završavaju linijama `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>` i `Claude-Session: https://claude.ai/code/session_011rmJnGnJuVpzdjsr2gnBKi`.

## Review Focus

1. Ruski, kineski i hindi naslovi: moraju dobiti zamenski font, nikad kvadratiće ni pad (Task 1 test).
2. Mali telefon (375×667): red poteza i akcije ostaju na ekranu kad je tabla cele širine (Task 3 test).
3. Uključena eval traka na telefonu: tabla se sužava za traku, ništa se ne preliva (Task 3 test).
4. Korisnik sa sačuvanim stilom „classic" ili temom: izbor preživi nadogradnju; bez izbora dobija Staklene (Task 2 test).
5. Zadatak bez poznate teme i Put sa 0 ili 6 završenih poglavlja: naslov i scena imaju smisla (Task 5 i 6 test).

---

### Task 0: Materijal (radi kontroler)

**Files:** Create `design/vece/` (izvori + `build_assets.py`), `Chessko/Content/fonts/*.ttf` + `OFL.txt`, `ChesskoAndroid/app/src/main/res/font/*.ttf`, `Chessko/Assets.xcassets/ui.*.imageset`, `ChesskoAndroid/app/src/main/res/drawable/ic_ui_*.xml`, ikona aplikacije na obe platforme.

**Produces:** fontovi `Fraunces-Vece.ttf` (PostScript ime `Fraunces-Vece`), `Literata-Vece.ttf` (`Literata-Vece`); Android `R.font.fraunces_vece`, `R.font.literata_vece`. Fraunces nema `tnum`, pa za **svaki sat koji otkucava** postoji `Fraunces-VeceCifre` / `R.font.fraunces_vece_cifre` (samo `0-9 : . , + -`, jednaka širina cifara), na svim jezicima. Ikonice: iOS `Image("ui.<ime>")` (template), Android `R.drawable.ic_ui_<ime>`; imena: `igra igra_fill zadaci put vrati predaj vise plus podesavanja levo desno dole zatvori oko kalendar lekcija vezba kopiraj podeli info ponovo analiza sat online kvacica katanac racunar prijatelj savet`.

### Task 1: Fontovi i skala

**Files:** Modify `Chessko/Views/DesignSystem.swift`, `Chessko/Logic/PlatformHelper.swift`, `Chessko/Logic/LocalFormat.swift`, `Chessko/ChesskoApp.swift`; `ChesskoAndroid/.../ui/theme/Type.kt`, `Theme.kt`. Test: `Tests/ChesskoEngineTests/LocalFormatTests.swift`, `ChesskoAndroid/.../TitleFontTest.kt` (nov).

**Interfaces — Produces:**
- `enum TitleFace { case fraunces, literata, systemSerif }`, `func titleFace(languageCode: String) -> TitleFace` (`LocalFormat.swift` / `ui/theme/Type.kt`).
- iOS `Font.dsScreen` (33), `dsTitle` (22→24 serif), `dsSection` (22 serif), `dsNumber` (26 serif), `static func dsSerif(_ size: CGFloat, relativeTo: Font.TextStyle) -> Font`; `dsBody/dsCaption/dsLabel` ostaju sistemski; `dsReading` 16,5. `Font.dsClock(_ size:)` / `Type.clock(size)` = `Fraunces-VeceCifre`. `FontRegistry.registerAll()` (CTFontManager nad `Content/fonts`) iz `ChesskoApp.init`.
- Android `Type.screen/title/section/number/reading` + `Type.serif(size: TextUnit)`; stilovi čitaju jezik aplikacije kroz `CompositionLocal` u `ChesskoTheme`.

- [ ] Test (obe): `titleFace` za `sr en fr de it` = fraunces, `ru` = literata, `zh-Hans zh hi` = systemSerif, nepoznato = systemSerif. Pokreni, pada.
- [ ] Implementiraj; registracija koja ne uspe loguje i pada na sistemski serif, ne ruši.
- [ ] `dsTitle`/`Type.title` i naslovi sekcija prelaze na serif; `dsMono` za poteze → sistemski font sa tabularnim ciframa.
- [ ] `TypographyScaleTest` i dalje zelen; provere; commit.

### Task 2: Boje, Klasična tabla, podrazumevane figure

**Files:** `DesignSystem.swift`, `SettingsSheet.swift` (`BoardTheme`), `SquareView.swift`, `GameViewModel.swift:231,249` i sva `@AppStorage("pieceStyle")`; Android `DesignSystem.kt`, `BoardTheme.kt`, `BoardView.kt`, `SettingsManager.kt`. Test: `ContrastTest.kt`, `AppearanceCatalogTest.kt`.

**Interfaces — Produces:** `BoardTheme.lightSquareColor/darkSquareColor` prate temu samo za `classic` (iOS `Color.adaptive`; Android `lightColor(isDark: Boolean)`, `darkColor(isDark: Boolean)`); `PieceStyle.defaultStyle = glass`.

- [ ] Testovi: novi tokeni ≥ 4,5 za svih 6 tekstualnih boja nad ground/surface/fill u obe teme (`success/fill` izlazi iz spiska izuzetaka); Klasična = `#E4E9F3/#7E8FB8` i `#B9C3DB/#5A6C9A`; ostalih pet tema iste vrednosti kao pre u obe; bez sačuvanog stila → `glass`, sačuvan `classic` → `classic`, nepoznat → `glass`.
- [ ] Implementiraj. Podrazumevana vrednost je jedno mesto (`PieceStyle.defaultStyle`), ne literal po fajlovima. **Nadogradnja:** `register(defaults:)` nije korisnikov izbor; ali vrednost koju je aplikacija sama upisala (`GameViewModel.swift:249`) ne sme se upisivati kao izbor.
- [ ] Poslednji potez `#E0B252` 55 % na obe. `navBar` = `ground`. Komentari sa starim vrednostima kontrasta u dirnutim fajlovima se osvežavaju.
- [ ] Provere; commit.

### Task 3: Tabla do ivice i traka tabova

**Files:** `BoardSizing.swift/.kt` i testovi; `ContentView.swift`; `AppNavigation.kt`, `BoardLayout.kt`; pozivna mesta (`GameView`, `PuzzleView`, `StepPracticeView`, `StepGameView`, `OnlineGameView`, `LessonDetailView`, njihovi `.kt` parovi, `MainActivity.kt`).

**Interfaces — Produces:** `boardSide(..., phoneSideInset: CGFloat = 0)` (telefon: `width − 2·phoneSideInset`, uz isto ograničenje visinom i 560); iOS `ChesskoTabBar(selection:)` u `ContentView.swift`, vidljiv samo za `horizontalSizeClass == .compact` (sistemska traka tada `.toolbar(.hidden, for: .tabBar)`), `VStack(spacing: 0) { TabView; ChesskoTabBar }`.

- [ ] Testovi (obe): telefon 393 → 393; 440 → 440; 700 → 560; pejzaž 844×390 rezerva 16 → 374; koraci 375×548 rezerva 220 → 328; sa eval trakom pozivalac prosleđuje `phoneSideInset` 6 (12 širina trake+razmak) → 381; tablet vrednosti nepromenjene.
- [ ] Traka: podloga `ground`, bez indikatora, izabran `accent` pun oblik, neizabran `inkMuted`; Android isto (indikator providan), rail isto. Labela `dsLabel` 11,5 semibold. Čitač ekrana: izabran tab ima `isSelected`.
- [ ] Ukloniti `safeAreaPadding(.bottom, 24)` i `tabBarClearance` koji su postojali zbog lebdeće trake (samo za compact).
- [ ] Provere; commit.

### Task 4: Komponente i ekran Igra

**Files:** `GameComponents.swift/.kt`, `GameView.swift`, `MoveHistoryView.swift/.kt`, `MainActivity.kt`, `StepGameView.swift/.kt` (samo ono što se ne kompajlira).

**Interfaces — Produces (oba jezika, ista imena):**
- `DSIcon(name, size = 24)`; `DSPrimaryButtonStyle`/`DSSecondaryButtonStyle` kapsula (accent / surface), Android `ButtonShape` = kapsula.
- `DSScreenBar(leading, title, trailing)` visina 48.
- `DSPlayerRow` zamenjuje `DSPlayerCard` (isti parametri): bez kartice, avatar krug 44 sa skakačem (protivnik) / kraljem svoje boje (ti, prijatelj), ime `dsSection`, drugi red, uzete figure, sat, strelica.
- `DSTurnHeader(title, subtitle, inCheck)`; `MoveRibbon(notations, selectedMoveIndex, onSelectMove, onOpenList)`; `GameActionBar` bez podloga: ikona 24 iznad labele.

- [ ] Telefon portret, od vrha: bar (plus, podešavanja) → protivnik → tabla do ivice → `DSTurnHeader` → `MoveRibbon` → akcije. Lista poteza se otvara kao sheet (`.medium/.large`; Android `ModalBottomSheet`) sa kontrolama na početak/kraj. Dok se pregleda, `DSTurnHeader` piše „Potez N od M".
- [ ] Naslov: ti na potezu „Ti si na potezu"; računar „Računar razmišlja"; prijatelj „Beli je na potezu"/„Crni je na potezu"; kraj = `statusMessage`; šah: „ · Šah" u `danger`. Podnaslov „Poslednji potez: %@", prazan pre prvog poteza. Ti si i dalje vidljiv: uzete figure i procena (kad je eval uključen) desno u `DSTurnHeader`.
- [ ] Pejzaž i tablet: tabla levo, panel desno (protivnik, naslov, cela lista, akcije na dnu), kao slika 5.
- [ ] Meniji „+", protivnik, „Više", potvrde i dijalozi rade isto. Kraj partije, birač boje i promocija: `surface`, serif naslov, kapsule, bez emoji-ja i materijala; na scrim-u.
- [ ] Provere; commit.

### Task 5: Zadaci i koraci

**Files:** `PuzzleView.swift/.kt`, `StepPracticeView.swift/.kt`, `StepGameView.swift/.kt`, `LocalFormat.swift` + `logic/PuzzleTitle.kt` (nov). Test: `LocalFormatTests.swift`, `PuzzleTitleTest.kt`.

**Interfaces — Produces:** `puzzleTitleTheme(themes: [String], known: Set<String>) -> String?`: prvo `mateIn1…mateIn5`, pa prva poznata po redu iz zadatka; `nil` → ekran piše „Pronađi najbolji potez".

- [ ] Test: `["sacrifice","mateIn2"]` → `mateIn2`; `["fork","short"]` → `fork`; `["xyz"]` → nil. Pada pa prolazi.
- [ ] Raspored po slici 1: datum sa strelicama i kalendarom, naslov, strana na potezu, tabla do ivice, Težina i Tvoj rejting (`dsNumber`), „Prikaži rešenje". Ishod (greška, rešeno, rešenje) menja red ispod naslova, sa ikonom u boji; „Sledeći zadatak" ostaje primarno posle rešenog.
- [ ] Koraci: isti raspored + napredak „Zadatak N od M"; bez „Prikaži rešenje" (nepromenjeno pravilo).
- [ ] Provere; commit.

### Task 6: Put

**Files:** `PathView.swift/.kt`, `Logic/ProgressStore.swift` i `logic/PathProgress.kt` (čista funkcija). Test: `ProgressTests.swift`, `PathProgressTest.kt`.

**Interfaces — Produces:** `enum FigureState { earned, current, locked }`, `PathProgress.figures(chapterDone: [Int], chapterTotal: [Int]) -> [FigureState]`: završeno = earned; prvo nezavršeno = current; ostala = locked.

- [ ] Test: `[3,2,0,0,0,0]`/`[3,2,3,3,3,3]` → earned, earned, current, locked×3; sve 0 → current, locked×5; sve puno → earned×6. Pada pa prolazi.
- [ ] Scena 276 pt, fiksne boje u obe teme: radijalno `#2B4078→#131B38→#0B1022`, pod od 212 pt `#0A0F20→#070A17`; figure `glass` bele redom pešak, skakač, lovac, top, dama, kralj; odraz; trenutna sa sjajem `#E0B252`; ostale siluete. Naslov „Tvoj put", red „2 od 6 figura, 4 dana zaredom" (množine), pa red dnevnog cilja. Scena ide ispod statusne trake; statusna traka svetla dok je scena vidljiva.
- [ ] Lista: završeno i zaključano kao red; trenutno poglavlje otvoreno u `surface` bloku sa koracima, „Nastavi" u redu trenutnog koraka. Dodir na završeno poglavlje otvara njegove korake (zatečena mogućnost ponavljanja ostaje). `StepRoute`, `NavigationLink(value:)` i zabrane iz komentara ostaju. Čitač: scena je jedan element sa istim tekstom.
- [ ] Provere; commit.

### Task 7: Lekcija

**Files:** `LessonDetailView.swift/.kt`, `LessonRenderer.swift/.kt`, `LearnView.kt`.

- [ ] Naslov 33 serif + podnaslov; `heading` 25 serif bez ikonice u pločici; pasus `dsReading` prored 1,5; table do ivice na telefonu; `info`/`quote` bez kutije (tanka linija levo), `rule`/`warning` kutija ostaje. Kartice vežbi: naslov, uputstvo, tabla, status; bez ivice osim ishoda. JSON se ne menja; `LessonSymbol`/`SYMBOL_TO_GLYPH` se ne menjaju.
- [ ] Provere (`LessonBoardsOptOutOfSwipeTest`, `BoardWidthCapTest`); commit.

### Task 8: Analiza i Podešavanja

**Files:** `AnalysisView.swift/.kt`, `MoveHistoryView.*`, `SettingsSheet.swift`, `SettingsView.kt`.

- [ ] Analiza po slici 2: „Tačnost belog/crnog" (40 serif; „—" i napomena kad je malo poteza), prelomni potez u `surface` traci cele širine sa „Pogledaj na tabli" (ista radnja kao danas), tabela sa oznakom posle poteza bez pločice; opis klase čitaču ostaje.
- [ ] Podešavanja: iste grupe, isti redosled, svi prekidači; bez okvira grupa, linije između redova; pločice teme i stila sa okvirom `accent` 2,5; `glass` pregled na boji polja izabrane teme. Emoji 🔥 i 🧩 se uklanjaju na obe. „Verzija 1.0.0" → stvarna verzija iz bundle-a / `PackageInfo` (ključ „Verzija %@").
- [ ] Provere; commit.

### Task 9: Igra preko interneta i sat

**Files:** `OnlineLobbyView.*`, `OnlineGameView.*`, `ChessClockView.*`.

- [ ] Lobi po slici 2: kod 60 serif (jedan red, smanjuje se), Kopiraj/Podeli kod, Novi kod, „Pozovi prijatelja", polje, Vreme, Pozovi. Poruke, čekanje, dijalozi i svi tokovi isti; `OnlineMachine` se ne dira. Partija: raspored iz Taska 4, sat u redu igrača (`dsClock(26)`), „Odigraj prvi potez" ostaje.
- [ ] Sat: cifre `dsClock(112)` (smanjuju se za `H:MM:SS`), boje polovina i trake iste; ikonice iz seta.
- [ ] Provere (`cd server/play` se ne dira); commit.

### Task 10: Završna provera (radi kontroler)

- [ ] Grep: nijedan `Image(systemName:` / `Icons.` na ekranima iz spec-a osim sistemskih menija i sadržaja lekcija; nijedna stara vrednost tokena.
- [ ] iOS simulator (iPhone 18 Pro, iPad Pro 11") i emulator, jedan prolaz: svi ekrani, obe teme, sr; Igra, Put, Zadaci, Podešavanja još na de, ru, hi, zh; najveći sistemski tekst na Igri i Putu; mali telefon 375×667. Snimci pored slika iz `izabran-A`.
- [ ] Instrumentisani testovi, broj iz XML-a. Završni pregled cele grane. `CLAUDE.md`: Dizajn sistem, Changelog.
