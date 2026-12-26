import Foundation

// MARK: - Poznate partije
//
// Sadržaj je u `Content/games`: `index.json` (potezi, ključna mesta) i po jedan fajl tekstova
// na jezik. Nova partija = unos u oba, bez koda. Foundation-only zbog `swift test`-a
// (`GreatGameTests` odigra svaku partiju). Android: `models/GreatGame.kt`, isti fajlovi.

struct GreatGame: Decodable, Identifiable, Sendable, Hashable {
    /// Mesto na kom igrač pogađa: `ply` je redni broj polupoteza (0 = prvi potez belog).
    struct Moment: Decodable, Sendable, Hashable {
        let ply: Int
        /// Drugi potezi koji su jednako dobri (provereno Stockfish-om pri pisanju sadržaja).
        let also: [String]
    }

    let id: String
    let year: Int
    /// Strana majstora čije poteze igrač pogađa.
    let master: PieceColor
    /// Polupotez od kog partija počinje; duga uvodna faza se preskače.
    let start: Int
    /// Pozicija na korici.
    let cover: Int
    /// UCI potezi.
    let moves: [String]
    let moments: [Moment]

    private enum CodingKeys: String, CodingKey { case id, year, master, start, cover, moves, moments }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        year = try c.decode(Int.self, forKey: .year)
        master = try c.decode(String.self, forKey: .master) == "black" ? .black : .white
        start = try c.decode(Int.self, forKey: .start)
        cover = try c.decode(Int.self, forKey: .cover)
        moves = try c.decode(String.self, forKey: .moves).split(separator: " ").map(String.init)
        moments = try c.decode([Moment].self, forKey: .moments)
    }

    /// Pozicije (jedna više nego poteza) i potezi do `limit` polupoteza; staje na nelegalnom.
    func replay(limit: Int = .max) -> (states: [GameState], moves: [ChessMove]) {
        var states = [GameState.initial()], played: [ChessMove] = []
        for uci in moves.prefix(max(0, limit)) {
            guard let move = ChessMove.fromUCI(uci, in: states[states.count - 1]) else { break }
            states.append(states[states.count - 1].applying(move))
            played.append(move)
        }
        return (states, played)
    }

    /// Razmak između poteza koji se sami igraju: dug niz ide brže, da ne traje više od ~6 s.
    static func stepInterval(gap: Int) -> Double { min(0.75, max(0.14, 6 / Double(max(gap, 1)))) }
}

struct GreatGameText: Decodable, Sendable {
    let title: String
    let white: String
    let black: String
    /// Ime u pitanju „Šta bi odigrao …?".
    let master: String
    let place: String
    let story: String
    /// Objašnjenje za svako ključno mesto, istim redom kao `GreatGame.moments`.
    let notes: [String]
    let ending: String
}

struct GreatGameIndex: Decodable, Sendable { let version: Int; let games: [GreatGame] }
struct GreatGameTexts: Decodable, Sendable { let version: Int; let games: [String: GreatGameText] }
