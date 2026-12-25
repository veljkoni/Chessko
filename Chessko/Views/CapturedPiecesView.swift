import SwiftUI

// MARK: - Captured Pieces View

struct CapturedPiecesView: View {
    let pieces: [ChessPiece]
    /// Which player made these captures (e.g. .white = white player captured these pieces).
    let capturedByColor: PieceColor
    var flyingCapture: FlyingCapture?

    /// True when this view is the destination for the currently flying piece.
    /// White captures black pieces, so a flying black piece lands in the white player's section.
    private var isDestination: Bool {
        guard let fc = flyingCapture else { return false }
        return fc.piece.color != capturedByColor
    }

    /// Sorted by material value, with the flying piece temporarily excluded while in flight.
    private var sorted: [ChessPiece] {
        var all = pieces.sorted { $0.type.materialValue > $1.type.materialValue }
        if isDestination, let fc = flyingCapture,
           let idx = all.firstIndex(where: { $0.type == fc.piece.type && $0.color == fc.piece.color }) {
            all.remove(at: idx)
        }
        return all
    }

    var pieceSize: CGFloat = 20

    /// Iste figure se preklapaju jače, pa i dugačak niz staje u red.
    private func overlap(at index: Int) -> CGFloat {
        guard index > 0 else { return 0 }
        return sorted[index].type == sorted[index - 1].type ? -pieceSize * 0.5 : -pieceSize * 0.15
    }

    var body: some View {
        // Red ima istu visinu i kad je prazan (figura još leti ka njemu).
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 0) {
                ForEach(Array(sorted.enumerated()), id: \.offset) { index, piece in
                    PieceImageView(piece: piece)
                        .frame(width: pieceSize, height: pieceSize)
                        .padding(.leading, overlap(at: index))
                        .transition(.asymmetric(
                            insertion: .scale(scale: 0.15).combined(with: .opacity),
                            removal: .opacity
                        ))
                }
            }
            .animation(.spring(duration: 0.4, bounce: 0.3), value: sorted.count)
        }
        .defaultScrollAnchor(.trailing)
        .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
        .frame(height: pieceSize)
        // Figure su više od reda sitnog teksta: bez ovoga bi prva uzeta pomerila ekran.
        .padding(.vertical, -2)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(sorted.map(\.type.srbName).joined(separator: ", "))
    }
}

#Preview {
    VStack(alignment: .leading, spacing: 12) {
        CapturedPiecesView(
            pieces: [
                ChessPiece(type: .queen,  color: .black),
                ChessPiece(type: .rook,   color: .black),
                ChessPiece(type: .bishop, color: .black),
                ChessPiece(type: .pawn,   color: .black),
                ChessPiece(type: .pawn,   color: .black),
            ],
            capturedByColor: .white
        )
        CapturedPiecesView(pieces: [], capturedByColor: .white)
    }
    .padding()
}
