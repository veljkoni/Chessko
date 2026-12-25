import Foundation

// MARK: - Protivnici
//
// Šest likova iste mreže (`HumanNet`), različite jačine i naravi. Otvaranje igraju iz
// `openings.json` (mreža je učena bez prvih deset poteza), a posle toga potez biraju
// po verovatnoći, pa greše kao ljudi. Android: `logic/HumanOpponent.kt`, ista pravila.

enum HumanOpponent: String, CaseIterable, Codable, Sendable, Identifiable {
    case mila, stojan, vera, luka, nina, viktor

    var id: String { rawValue }

    enum Temper: String, Sendable { case attack, solid, open }

    /// Lichess rejting koji mreža oponaša.
    var rating: Int {
        switch self {
        case .mila: return 900
        case .stojan: return 1100
        case .vera: return 1300
        case .luka: return 1500
        case .nina: return 1700
        case .viktor: return 2000
        }
    }

    var temper: Temper {
        switch self {
        case .stojan, .viktor: return .attack
        case .vera, .nina: return .solid
        case .mila, .luka: return .open
        }
    }

    /// Iznad 1 bira i manje verovatne poteze, ispod 1 se drži najverovatnijih.
    var looseness: Double {
        switch self {
        case .mila: return 1.35
        case .stojan: return 1.1
        case .vera, .luka: return 1
        case .nina: return 0.85
        case .viktor: return 0.35
        }
    }

    /// Avatar je figura, od pešaka do kralja, kao na Putu.
    var piece: PieceType {
        switch self {
        case .mila: return .pawn
        case .stojan: return .knight
        case .vera: return .bishop
        case .luka: return .rook
        case .nina: return .queen
        case .viktor: return .king
        }
    }
}

struct OpeningBook: Sendable {
    struct Line: Codable, Sendable {
        let weight: Int
        let tags: [String]
        let moves: String
    }

    private let lines: [(weight: Int, tags: [String], moves: [String])]

    static let shared: OpeningBook = {
        let url = Bundle.main.url(forResource: "openings", withExtension: "json", subdirectory: "Content")
        return OpeningBook(data: url.flatMap { try? Data(contentsOf: $0) } ?? Data())
    }()

    init(data: Data) {
        lines = ((try? JSONDecoder().decode([Line].self, from: data)) ?? []).map {
            ($0.weight, $0.tags, $0.moves.split(separator: " ").map(String.init))
        }
    }

    /// Sledeći potez iz knjige za do sada odigrane poteze, ili `nil`. `roll` je 0..<1.
    func move(after played: [String], temper: HumanOpponent.Temper, roll: Double) -> String? {
        let options = lines.filter { $0.moves.count > played.count && $0.moves.starts(with: played) }
        let weights = options.map { Double($0.weight) * ($0.tags.contains(temper.rawValue) ? 3 : 1) }
        var left = roll * weights.reduce(0, +)
        for (line, weight) in zip(options, weights) {
            left -= weight
            if left < 0 { return line.moves[played.count] }
        }
        return options.last?.moves[played.count]
    }

    var isEmpty: Bool { lines.isEmpty }
    var allLines: [[String]] { lines.map(\.moves) }
}

extension HumanOpponent {

    /// Koliko poluteza traje otvaranje, gde mreža van knjige igra opreznije.
    static let openingPlies = 10

    /// Potez lika. `roll` (0..<1) dolazi spolja da izbor bude proverljiv u testu.
    func move(for state: GameState, played: [String], net: HumanNet, book: OpeningBook,
              roll: Double = .random(in: 0..<1)) -> ChessMove? {
        if let uci = book.move(after: played, temper: temper, roll: roll),
           let move = ChessMove.fromUCI(uci, in: state) { return move }
        let opening = played.count < Self.openingPlies
        let strength = opening ? max(rating, 1500) : rating
        return pick(from: net.probabilities(for: state, rating: strength, opponent: strength),
                    in: state, careful: opening, roll: roll)
    }

    /// Narav pomera verovatnoće malo, jačinu ne menja; sasvim neverovatni potezi otpadaju.
    func pick(from options: [(move: ChessMove, p: Double)], in state: GameState, careful: Bool, roll: Double) -> ChessMove? {
        let shaped = options.map { option -> (move: ChessMove, w: Double) in
            (option.move, pow(option.p, 1 / looseness) * bias(option.move, in: state))
        }
        guard let top = shaped.map(\.w).max(), top > 0 else { return options.first?.move }
        let kept = shaped.filter { $0.w >= top * (careful ? 0.25 : 0.06) }
        var left = roll * kept.reduce(0) { $0 + $1.w }
        for option in kept {
            left -= option.w
            if left < 0 { return option.move }
        }
        return kept.last?.move
    }

    private func bias(_ move: ChessMove, in state: GameState) -> Double {
        let next = state.applyingForSearch(move)
        let check = MoveGenerator.isInCheck(color: next.currentTurn, in: next)
        let capture = state.board[move.to.row][move.to.col] != nil
        let castles = move.flag == .castleKingside || move.flag == .castleQueenside
        switch temper {
        case .attack: return (check ? 1.6 : 1) * (capture ? 1.25 : 1)
        case .solid: return (castles ? 2 : 1) * (check ? 0.85 : 1)
        case .open: return castles ? 1.3 : 1
        }
    }
}
