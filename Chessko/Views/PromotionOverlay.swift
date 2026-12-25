import SwiftUI

// MARK: - Promotion Overlay
//
// Birac figure pri promociji pesaka. Izdvojen iz `GameView`-a u Fazi 4a jer ga
// od tada koriste DVA ekrana: slobodna partija i partija `game` koraka Puta.
//
// Bez njega bi ekran koraka imao promociju bez ijednog nacina da se figura
// izabere (osim podesavanja „automatski u damu"), pa bi partija stala na
// promociji — a korak koji se zavrsava tek kad partija dodje do kraja ne bi
// mogao da se zavrsi.
//
// Izgled „Veče": kartica `surface` na scrim-u, serif naslov, bez materijala.

/// Kartica dijaloga na `DS.scrim`: `surface`, `Radius.l`, najviše 400. Kad sadržaj ne
/// staje po visini (vrlo velik tekst, telefon u pejzažu), skroluje.
struct DSDialogCard<Content: View>: View {
    /// Dodir van kartice; `nil` = izbor je obavezan.
    var onDismiss: (() -> Void)? = nil
    @ViewBuilder let content: () -> Content
    @Environment(\.openDialogs) private var openDialogs
    @Environment(\.appTab) private var appTab
    @State private var dialogID = UUID()

    var body: some View {
        ZStack {
            DS.scrim.ignoresSafeArea()
                .onTapGesture { onDismiss?() }

            ViewThatFits(in: .vertical) {
                card
                ScrollView { card }
                    .scrollBounceBehavior(.basedOnSize)
            }
            .frame(maxWidth: 400)
            .background(DS.surface, in: RoundedRectangle(cornerRadius: DS.Radius.l, style: .continuous))
            .clipShape(RoundedRectangle(cornerRadius: DS.Radius.l, style: .continuous))
            .padding(DS.Space.xl)
        }
        .accessibilityAddTraits(.isModal)
        .onAppear { openDialogs.wrappedValue[dialogID] = appTab }
        .onDisappear { openDialogs.wrappedValue[dialogID] = nil }
    }

    private var card: some View {
        VStack(spacing: 20, content: content)
            .frame(maxWidth: .infinity)
            .padding(DS.Space.xl)
    }
}

extension EnvironmentValues {
    /// Otvoreni dijalozi u tabu. Traka tabova stoji ispod sadržaja, van domašaja scrim-a,
    /// pa se po ovome i sama zatamni i prestaje da prima dodire (`ContentView`). Po
    /// oznaci, a ne brojač: ponovljen `onAppear` ne ostavlja traku trajno zaključanu. Uz
    /// tab: dijalog iz drugog taba (mat dok gledaš Zadatke) ne sme da zaključa ovaj.
    @Entry var openDialogs: Binding<[UUID: AppTab]> = .constant([:])
    @Entry var appTab: AppTab = .game
}

/// Naslov dijaloga: serif, u sredini, prelazi u više redova.
struct DSDialogTitle: View {
    let text: String
    init(_ text: String) { self.text = text }

    var body: some View {
        Text(text)
            .font(.dsTitle)
            .foregroundStyle(DS.ink)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isHeader)
    }
}

/// Figura na tamnom polju izabrane table: jedina podloga na kojoj se svaki stil i obe
/// boje sigurno vide u obe teme.
struct DSPieceTile: View {
    let piece: ChessPiece
    @AppStorage("boardTheme") private var boardTheme: String = BoardTheme.classic.rawValue

    var body: some View {
        PieceImageView(piece: piece)
            .padding(DS.Space.s)
            .frame(maxWidth: .infinity)
            .aspectRatio(1, contentMode: .fit)
            .background((BoardTheme(rawValue: boardTheme) ?? .classic).darkSquareColor,
                        in: RoundedRectangle(cornerRadius: DS.Radius.m, style: .continuous))
    }
}

struct PromotionOverlay: View {

    /// Boja figure koja se promovise.
    let color: PieceColor
    let onSelect: (PieceType) -> Void

    var body: some View {
        DSDialogCard {
            DSDialogTitle(Loc("Izaberi figuru"))

            HStack(spacing: DS.Space.s) {
                ForEach([PieceType.queen, .rook, .bishop, .knight], id: \.self) { type in
                    Button {
                        onSelect(type)
                    } label: {
                        DSPieceTile(piece: ChessPiece(type: type, color: color))
                    }
                    .buttonStyle(DSPressableButtonStyle())
                    .accessibilityLabel(type.srbName)
                }
            }
        }
        .transition(.opacity.combined(with: .scale(scale: 0.95)))
    }
}
