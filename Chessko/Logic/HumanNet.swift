import Accelerate
import Foundation

// MARK: - Mreža koja igra kao čovek
//
// Maia-2 (CSSLab, Univerzitet u Torontu, MIT): za poziciju i rejting daje verovatnoću
// svakog poteza koji bi čovek te jačine odigrao. Nije pretraga nego jedno množenje
// matrica (~10 ms), pa ne dira Stockfish i ne traži nijednu biblioteku osim Accelerate-a.
// Oblik datoteke: `build_human_engine.py`. Android: `cpp/human_net.cpp`, isti račun.

final class HumanNet: @unchecked Sendable {

    static let shared: HumanNet? = Bundle.main.url(forResource: "human", withExtension: "bin").flatMap(HumanNet.init(url:))

    private struct Matrix { let rows: Int, cols: Int, scale: Int, bias: Int, weights: Int }

    private let data: Data
    private let moveCodes: [UInt16]
    private let moveIndex: [UInt16: Int]
    private let norms: Int, position: Int, elo: Int
    private let conv: [Matrix], patch: Matrix, blocks: [[Matrix]], head: Matrix

    private static let width = 1024, tokens = 8, heads = 16

    init?(url: URL) {
        guard let data = try? Data(contentsOf: url, options: .mappedIfSafe), data.count > 8,
              data.prefix(4) == Data("MAI1".utf8) else { return nil }
        self.data = data
        let count = Int(data.withUnsafeBytes { $0.loadUnaligned(fromByteOffset: 4, as: UInt32.self) })
        moveCodes = data.withUnsafeBytes { raw in (0..<count).map { raw.loadUnaligned(fromByteOffset: 8 + $0 * 2, as: UInt16.self) } }
        moveIndex = Dictionary(uniqueKeysWithValues: moveCodes.enumerated().map { ($1, $0) })
        var at = 8 + count * 2
        func take(_ floats: Int) -> Int { defer { at += floats * 4 }; return at }
        func matrix(_ rows: Int, _ cols: Int) -> Matrix {
            let scale = take(rows), bias = take(rows), weights = at
            at += (rows * cols + 3) / 4 * 4
            return Matrix(rows: rows, cols: cols, scale: scale, bias: bias, weights: weights)
        }
        let w = Self.width
        norms = take(7 * 2 * w)
        position = take(Self.tokens * w)
        elo = take(11 * 128)
        conv = [matrix(256, 18 * 9)] + (0..<10).map { _ in matrix(256, 256 * 9) } + [matrix(Self.tokens, 256 * 9)]
        patch = matrix(w, 64)
        blocks = (0..<2).map { _ in [matrix(3 * w, w), matrix(w, 256), matrix(w, w), matrix(w, w), matrix(w, w)] }
        head = matrix(count, w)
        guard at == data.count else { return nil }
    }

    /// Verovatnoća svakog legalnog poteza. `rating` i `opponent` su Lichess rejtinzi;
    /// mreža ih razlikuje u koracima od 100, od 1100 do 2000.
    func probabilities(for state: GameState, rating: Int, opponent: Int) -> [(move: ChessMove, p: Double)] {
        let legal = MoveGenerator.legalMoves(for: state.currentTurn, in: state)
        guard !legal.isEmpty else { return [] }
        let logits = run(input(state), Self.bucket(rating), Self.bucket(opponent))
        let scored = legal.compactMap { move in
            moveIndex[Self.code(move, mirrored: state.currentTurn == .black)].map { (move, Double(logits[$0])) }
        }
        let top = scored.map(\.1).max() ?? 0
        let weights = scored.map { exp($0.1 - top) }
        let sum = weights.reduce(0, +)
        return zip(scored, weights).map { (move: $0.0, p: $1 / sum) }
    }

    static func bucket(_ rating: Int) -> Int { rating < 1100 ? 0 : min(10, (rating - 1100) / 100 + 1) }

    // MARK: Pozicija

    /// Mreža uvek gleda sa strane igrača na potezu: za crnog se tabla ogleda po redovima
    /// i boje se zamene. Red 0 mreže je prvi red belog; u `GameState` je to red 7.
    private static func rank(_ row: Int, mirrored: Bool) -> Int { mirrored ? row : 7 - row }

    static func code(_ move: ChessMove, mirrored: Bool) -> UInt16 {
        let from = rank(move.from.row, mirrored: mirrored) * 8 + move.from.col
        let to = rank(move.to.row, mirrored: mirrored) * 8 + move.to.col
        var promotion = 0
        if case .promotion(let type) = move.flag {
            switch type {
            case .knight: promotion = 1
            case .bishop: promotion = 2
            case .rook: promotion = 3
            default: promotion = 4
            }
        }
        return UInt16(from | to << 6 | promotion << 12)
    }

    private func input(_ state: GameState) -> [Float] {
        let mine = state.currentTurn, mirrored = mine == .black
        var x = [Float](repeating: 0, count: 18 * 64)
        for row in 0..<8 {
            for col in 0..<8 {
                guard let piece = state.board[row][col] else { continue }
                let kind: Int
                switch piece.type {
                case .pawn: kind = 0
                case .knight: kind = 1
                case .bishop: kind = 2
                case .rook: kind = 3
                case .queen: kind = 4
                case .king: kind = 5
                }
                x[((piece.color == mine ? 0 : 6) + kind) * 64 + Self.rank(row, mirrored: mirrored) * 8 + col] = 1
            }
        }
        func fill(_ plane: Int) { for i in 0..<64 { x[plane * 64 + i] = 1 } }
        fill(12)
        let white = (state.whiteCanCastleKingside && state.hasCastlingRook(.white, kingside: true),
                     state.whiteCanCastleQueenside && state.hasCastlingRook(.white, kingside: false))
        let black = (state.blackCanCastleKingside && state.hasCastlingRook(.black, kingside: true),
                     state.blackCanCastleQueenside && state.hasCastlingRook(.black, kingside: false))
        let (own, other) = mirrored ? (black, white) : (white, black)
        for (i, right) in [own.0, own.1, other.0, other.1].enumerated() where right { fill(13 + i) }
        if let ep = state.enPassantTarget { x[17 * 64 + Self.rank(ep.row, mirrored: mirrored) * 8 + ep.col] = 1 }
        return x
    }

    // MARK: Račun

    /// izlaz[rows × n] = W · ulaz[cols × n] + pomeraj.
    private func multiply(_ m: Matrix, _ x: [Float], columns n: Int) -> [Float] {
        var weights = [Float](repeating: 0, count: m.rows * m.cols)
        var out = [Float](repeating: 0, count: m.rows * n)
        data.withUnsafeBytes { raw in
            let q = raw.baseAddress!.advanced(by: m.weights).assumingMemoryBound(to: Int8.self)
            vDSP_vflt8(q, 1, &weights, 1, vDSP_Length(m.rows * m.cols))
            vDSP_mmul(weights, 1, x, 1, &out, 1, vDSP_Length(m.rows), vDSP_Length(n), vDSP_Length(m.cols))
            out.withUnsafeMutableBufferPointer { o in
                for r in 0..<m.rows {
                    var scale = raw.loadUnaligned(fromByteOffset: m.scale + r * 4, as: Float.self)
                    var bias = raw.loadUnaligned(fromByteOffset: m.bias + r * 4, as: Float.self)
                    let row = o.baseAddress! + r * n
                    vDSP_vsmsa(row, 1, &scale, &bias, row, 1, vDSP_Length(n))
                }
            }
        }
        return out
    }

    /// 3×3 konvolucija na tabli 8×8, sa nulama oko ivice.
    private func convolve(_ m: Matrix, _ x: [Float]) -> [Float] {
        let channels = m.cols / 9
        var patches = [Float](repeating: 0, count: m.cols * 64)
        for c in 0..<channels {
            for dy in 0..<3 {
                for dx in 0..<3 {
                    let base = (c * 9 + dy * 3 + dx) * 64
                    for row in max(0, 1 - dy)..<min(8, 9 - dy) {
                        for col in max(0, 1 - dx)..<min(8, 9 - dx) {
                            patches[base + row * 8 + col] = x[c * 64 + (row + dy - 1) * 8 + col + dx - 1]
                        }
                    }
                }
            }
        }
        return multiply(m, patches, columns: 64)
    }

    private func relu(_ x: [Float]) -> [Float] { vDSP.threshold(x, to: 0, with: .clampToThreshold) }

    private func transpose(_ x: [Float], rows: Int, cols: Int) -> [Float] {
        var out = [Float](repeating: 0, count: x.count)
        vDSP_mtrans(x, 1, &out, 1, vDSP_Length(cols), vDSP_Length(rows))
        return out
    }

    /// Redovi su žetoni; množenje traži kolone, pa se tablica okrene i vrati.
    private func linear(_ m: Matrix, _ x: [Float], rows n: Int) -> [Float] {
        transpose(multiply(m, transpose(x, rows: n, cols: m.cols), columns: n), rows: m.rows, cols: n)
    }

    private func normalize(_ index: Int, _ x: [Float], rows n: Int) -> [Float] {
        let w = Self.width
        var out = x
        data.withUnsafeBytes { raw in
            let base = norms + index * 2 * w * 4
            for r in 0..<n {
                let row = Array(x[r * w..<(r + 1) * w])
                let mean = vDSP.mean(row)
                let centered = vDSP.add(-mean, row)
                let inverse = 1 / (vDSP.meanSquare(centered) + 1e-5).squareRoot()
                for i in 0..<w {
                    out[r * w + i] = centered[i] * inverse * raw.loadUnaligned(fromByteOffset: base + i * 4, as: Float.self)
                        + raw.loadUnaligned(fromByteOffset: base + (w + i) * 4, as: Float.self)
                }
            }
        }
        return out
    }

    private func floats(at offset: Int, count: Int) -> [Float] {
        data.withUnsafeBytes { raw in (0..<count).map { raw.loadUnaligned(fromByteOffset: offset + $0 * 4, as: Float.self) } }
    }

    private func run(_ planes: [Float], _ mine: Int, _ theirs: Int) -> [Float] {
        let w = Self.width, n = Self.tokens, heads = Self.heads, size = w / heads
        var h = relu(convolve(conv[0], planes))
        for i in 0..<5 {
            let y = convolve(conv[2 * i + 2], relu(convolve(conv[2 * i + 1], h)))
            h = relu(vDSP.add(y, h))
        }
        h = convolve(conv[11], h)
        var t = vDSP.add(normalize(0, linear(patch, h, rows: n), rows: n), floats(at: position, count: n * w))
        let rating = floats(at: elo + mine * 512, count: 128) + floats(at: elo + theirs * 512, count: 128)

        for (b, block) in blocks.enumerated() {
            let qkv = linear(block[0], normalize(1 + 2 * b, t, rows: n), rows: n)
            let shift = linear(block[1], rating, rows: 1)
            var mixed = [Float](repeating: 0, count: n * w)
            for head in 0..<heads {
                func row(_ part: Int, _ token: Int) -> ArraySlice<Float> {
                    let start = token * 3 * w + part * w + head * size
                    return qkv[start..<start + size]
                }
                let bias = shift[head * size..<(head + 1) * size]
                for i in 0..<n {
                    let q = zip(row(0, i), bias).map(+)
                    var score = (0..<n).map { j in zip(q, row(1, j)).reduce(Float(0)) { $0 + $1.0 * $1.1 } / 8 }
                    let top = score.max() ?? 0
                    score = score.map { exp($0 - top) }
                    let sum = score.reduce(0, +)
                    for j in 0..<n {
                        let a = score[j] / sum
                        for (k, v) in row(2, j).enumerated() { mixed[i * w + head * size + k] += a * v }
                    }
                }
            }
            t = vDSP.add(t, linear(block[2], mixed, rows: n))
            let inner = linear(block[3], normalize(2 + 2 * b, t, rows: n), rows: n)
                .map { 0.5 * $0 * (1 + erff($0 / Float(2).squareRoot())) }
            t = vDSP.add(t, linear(block[4], inner, rows: n))
        }

        t = normalize(5, t, rows: n)
        var mean = [Float](repeating: 0, count: w)
        for i in 0..<n { for k in 0..<w { mean[k] += t[i * w + k] / Float(n) } }
        return multiply(head, normalize(6, mean, rows: 1), columns: 1)
    }
}
