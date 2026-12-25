import SwiftUI

// MARK: - Poznate partije
//
// Galerija: na svakoj korici je pozicija pred odlučujući potez. Android: `ui/GreatGamesView.kt`.

struct GreatGamesView: View {
    @State private var library = GreatGameLibrary.shared
    @State private var opened: GreatGame?
    @Environment(\.dismiss) private var dismiss
    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.dynamicTypeSize) private var typeSize

    private var spacing: CGFloat { hSize == .regular ? DS.Space.xl : DS.Space.m }

    var body: some View {
        ZStack {
            if let opened, let text = library.text(opened) {
                GreatGameView(game: opened, text: text, onOpen: { self.opened = $0 }, onClose: { self.opened = nil })
                    .id(opened.id)
            } else {
                gallery
            }
        }
        .background(DS.ground.ignoresSafeArea())
    }

    private var gallery: some View {
        VStack(spacing: 0) {
            DSTitleBar(title: Loc("Poznate partije"), onClose: { dismiss() })
            ScrollView {
                VStack(alignment: .leading, spacing: DS.Space.l) {
                    Text(Loc("Pogađaj poteze majstora u najlepšim partijama svih vremena."))
                        .font(.dsBody)
                        .foregroundStyle(DS.inkMuted)
                        .fixedSize(horizontal: false, vertical: true)
                    // `Grid`, ne `LazyVGrid`: kartice u istom redu su iste visine.
                    Grid(horizontalSpacing: spacing, verticalSpacing: spacing) {
                        ForEach(rows, id: \.first?.id) { row in
                            GridRow { ForEach(row) { card($0) } }
                        }
                    }
                }
                .padding(.horizontal, hSize == .regular ? 32 : DS.Space.l)
                .padding(.top, DS.Space.s)
                .padding(.bottom, DS.Space.xl)
                .frame(maxWidth: 1000)
                .frame(maxWidth: .infinity)
            }
        }
    }

    private var rows: [[GreatGame]] {
        let count = typeSize.isAccessibilitySize ? 1 : hSize == .regular ? 3 : 2
        return stride(from: 0, to: library.games.count, by: count).map {
            Array(library.games[$0..<min($0 + count, library.games.count)])
        }
    }

    @ViewBuilder
    private func card(_ game: GreatGame) -> some View {
        if let text = library.text(game) {
            let best = library.best[game.id]
            Button { opened = game } label: {
                VStack(alignment: .leading, spacing: 0) {
                    BoardThumbnail(board: library.cover(game).board, isFlipped: game.master == .black)
                        // Inače deli visinu sa tekstom, pa se skupi kad je naslov u jednom redu.
                        .layoutPriority(1)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(text.title)
                            .font(.dsSerif(19, relativeTo: .headline))
                            .foregroundStyle(DS.ink)
                            .fixedSize(horizontal: false, vertical: true)
                        Text(verbatim: "\(text.master), \(game.year)")
                            .font(.dsFootnote)
                            .foregroundStyle(DS.inkMuted)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                        Spacer(minLength: 0)
                        HStack(spacing: 5) {
                            if let best {
                                DSIcon("kvacica", size: 15).foregroundStyle(DS.success)
                                Text(LocF("%lld od %lld", best, game.moments.count)).foregroundStyle(DS.ink)
                            } else {
                                Text(LocPlural("%lld poteza", game.moments.count)).foregroundStyle(DS.accent)
                            }
                        }
                        .font(.dsFootnote.weight(.semibold))
                        .monospacedDigit()
                        .padding(.top, 3)
                    }
                    .padding(DS.Space.m)
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                .background(DS.surface)
                .clipShape(RoundedRectangle(cornerRadius: DS.Radius.l, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: DS.Radius.l, style: .continuous).strokeBorder(DS.line, lineWidth: 1))
            }
            .buttonStyle(DSPressableButtonStyle())
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isButton)
        }
    }
}

/// Mala tabla bez dodira i oznaka, u temi i stilu koje je igrač izabrao.
struct BoardThumbnail: View {
    let board: [[ChessPiece?]]
    var isFlipped = false
    @AppStorage("boardTheme") private var boardTheme = "classic"
    @AppStorage("pieceStyle") private var pieceStyle = PieceStyle.defaultStyle.rawValue

    var body: some View {
        let theme = BoardTheme(rawValue: boardTheme) ?? .classic
        let style = PieceStyle(rawValue: pieceStyle) ?? .defaultStyle
        Canvas { context, size in
            let side = size.width / 8
            for row in 0..<8 {
                for col in 0..<8 {
                    let rect = CGRect(x: CGFloat(col) * side, y: CGFloat(row) * side, width: side, height: side)
                    context.fill(Path(rect.insetBy(dx: -0.25, dy: -0.25)),
                                 with: .color((row + col).isMultiple(of: 2) ? theme.lightSquareColor : theme.darkSquareColor))
                    guard let piece = board[isFlipped ? 7 - row : row][isFlipped ? 7 - col : col] else { continue }
                    let image = context.resolve(Image(PieceImageView.assetName(piece, style: style)))
                    let box = rect.insetBy(dx: side * 0.05, dy: side * 0.05)
                    let scale = min(box.width / image.size.width, box.height / image.size.height)
                    let w = image.size.width * scale, h = image.size.height * scale
                    context.draw(image, in: CGRect(x: box.midX - w / 2, y: box.midY - h / 2, width: w, height: h))
                }
            }
        }
        .aspectRatio(1, contentMode: .fit)
        .accessibilityHidden(true)
    }
}
