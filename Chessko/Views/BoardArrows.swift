import SwiftUI

// MARK: - Strelice na tabli
//
// Analiza crta odigran potez (`danger`) i bolji (`success`). Koordinate su table, ne
// ekrana: `BoardView` crta strelice unutar rotiranog sloja, pa okretanje table ne traži
// ništa posebno. Android: `BoardArrow` u `ui/BoardView.kt`.

struct BoardArrow: Equatable, Hashable {
    enum Tone { case played, better }
    let from: Position
    let to: Position
    let tone: Tone

    init(_ move: ChessMove, _ tone: Tone) {
        from = move.from
        to = move.to
        self.tone = tone
    }
}

struct BoardArrowShape: Shape {
    let from: Position
    let to: Position

    func path(in rect: CGRect) -> Path {
        let square = rect.width / 8
        let a = CGPoint(x: (CGFloat(from.col) + 0.5) * square, y: (CGFloat(from.row) + 0.5) * square)
        let b = CGPoint(x: (CGFloat(to.col) + 0.5) * square, y: (CGFloat(to.row) + 0.5) * square)
        let dx = b.x - a.x, dy = b.y - a.y
        let length = max(hypot(dx, dy), 1)
        let ux = dx / length, uy = dy / length          // pravac
        let half = square * 0.075, head = square * 0.21, headLength = square * 0.36
        // Kreće van sredine figure, vrh staje malo pre sredine polja.
        let start = CGPoint(x: a.x + ux * square * 0.3, y: a.y + uy * square * 0.3)
        let tip = CGPoint(x: b.x - ux * square * 0.06, y: b.y - uy * square * 0.06)
        let neck = CGPoint(x: tip.x - ux * headLength, y: tip.y - uy * headLength)
        func off(_ p: CGPoint, _ d: CGFloat) -> CGPoint { CGPoint(x: p.x - uy * d, y: p.y + ux * d) }
        var path = Path()
        path.addLines([off(start, half), off(neck, half), off(neck, head), tip,
                       off(neck, -head), off(neck, -half), off(start, -half)])
        path.closeSubpath()
        return path
    }
}

struct BoardArrowsLayer: View {
    let arrows: [BoardArrow]

    var body: some View {
        ZStack {
            ForEach(arrows, id: \.self) { arrow in
                let color = arrow.tone == .better ? DS.success : DS.danger
                BoardArrowShape(from: arrow.from, to: arrow.to)
                    .fill(color.opacity(0.92))
                    .overlay(BoardArrowShape(from: arrow.from, to: arrow.to)
                        .stroke(DS.scrim, style: StrokeStyle(lineWidth: 1, lineJoin: .round)))
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}
