import Foundation

// MARK: - Zašto je potez greška
//
// Čista računica nad pozicijom i tri poteza koja analiza ionako zna: odigranim, najboljim
// (motor, pozicija pre) i najboljim odgovorom protivnika (motor, pozicija posle). Ništa se
// ne nagađa: kad nijedno pravilo nije sigurno tačno, razloga nema i ekran kaže samo šta je
// bilo bolje. Android: `models/MistakeExplainer.kt`, ista pravila istim redom.

/// Razlog greške. Tekst bira prikaz (8 jezika); polje je „d4", potez je sačuvan zapis.
enum MistakeReason: Equatable, Sendable {
    /// Posle poteza protivnik matira u N.
    case allowedMate(Int)
    /// Imao je mat u N i nije ga odigrao.
    case missedMate(Int)
    /// Figura ostaje bez ijedne odbrane i protivnik je uzima.
    case undefended(PieceType, square: String)
    /// Figura je branjena, ali razmena na njenom polju ipak gubi materijal.
    case underdefended(PieceType, square: String)
    /// Protivnikov odgovor je viljuška.
    case allowedFork(reply: String)
    /// Mogla je da se osvoji figura.
    case missedCapture(PieceType, square: String)
    /// Bolji potez je bio viljuška.
    case missedFork

    /// Grupa za „Moje greške" („najčešće ostavljaš figure bez odbrane").
    var theme: MistakeTheme {
        switch self {
        case .allowedMate, .missedMate: return .mate
        case .undefended, .underdefended: return .hanging
        case .allowedFork, .missedFork: return .fork
        case .missedCapture: return .capture
        }
    }
}

/// `rawValue` se čuva na disku i isti je na Androidu; ne menjati.
enum MistakeTheme: String, CaseIterable, Sendable, Codable {
    case mate, hanging, fork, capture, other
}

/// Sve što ekran pokazuje uz jedan slab potez.
struct MistakeDetail: Equatable, Sendable, Identifiable {
    let ply: Int
    let played: ChessMove
    let better: ChessMove
    /// Zapis boljeg poteza, srpskim slovima kao i ostatak partije.
    let betterNotation: String
    let reason: MistakeReason?

    var id: Int { ply }
    var theme: MistakeTheme { reason?.theme ?? .other }
}

enum MistakeExplainer {

    /// Najmanji dobitak u materijalu koji se naziva osvajanjem figure: više od pešaka.
    static let minGain = 200

    /// Objašnjenja za sve poteze od netačnosti naviše. `states` je N+1 pozicija, `best[i]`
    /// najbolji potez iz pozicije `i`. Razlog dobijaju samo greška i promašaj.
    static func details(for analysis: GameAnalysis, states: [GameState],
                        played: [ChessMove?], best: [ChessMove?]) -> [MistakeDetail] {
        guard states.count == analysis.moves.count + 1, played.count == analysis.moves.count,
              best.count == states.count else { return [] }
        return analysis.moves.compactMap { move in
            let i = move.ply
            guard [.inaccuracy, .mistake, .blunder].contains(move.moveClass),
                  let mine = played[i], let better = best[i], better != mine else { return nil }
            let serious = move.moveClass != .inaccuracy
            return MistakeDetail(
                ply: i, played: mine, better: better,
                betterNotation: states[i].applying(better).moveNotations.last ?? better.to.algebraic,
                reason: serious ? reason(before: states[i], played: mine, better: better, reply: best[i + 1],
                                         scoreBefore: move.scoreBefore, scoreAfter: move.scoreAfter) : nil
            )
        }
    }

    static func reason(before: GameState, played: ChessMove, better: ChessMove, reply: ChessMove?,
                       scoreBefore: EngineScore, scoreAfter: EngineScore) -> MistakeReason? {
        // Posle poteza je na potezu protivnik: `.mate(n > 0)` znači da on matira.
        if case .mate(let n) = scoreAfter, n > 0 {
            if case .mate(let m) = scoreBefore, m <= 0 {} else { return .allowedMate(n) }
        }
        if case .mate(let n) = scoreBefore, n > 0 {
            if case .mate(let m) = scoreAfter, m <= 0 {} else { return .missedMate(n) }
        }

        let after = before.applyingForSearch(played)
        let playedGain = isCapture(played, in: before) ? max(0, captureGain(played, in: before)) : 0

        if let reply {
            if let target = after.board[reply.to.row][reply.to.col], target.type != .pawn {
                // Uzeto odigranim potezom se odbija: razmena nije ostavljena figura.
                let taken = capturedValue(played, in: before)
                if captureGain(reply, in: after) - taken >= minGain {
                    let next = after.applyingForSearch(reply)
                    let recapture = MoveGenerator.legalMoves(for: next.currentTurn, in: next).contains { $0.to == reply.to }
                    let square = reply.to.algebraic
                    return recapture ? .underdefended(target.type, square: square) : .undefended(target.type, square: square)
                }
            } else if isFork(reply, in: after) {
                return .allowedFork(reply: after.applying(reply).moveNotations.last ?? reply.to.algebraic)
            }
        }

        if let target = before.board[better.to.row][better.to.col], target.type != .pawn,
           captureGain(better, in: before) - playedGain >= minGain {
            return .missedCapture(target.type, square: better.to.algebraic)
        }
        if isFork(better, in: before) { return .missedFork }
        return nil
    }

    // MARK: Razmena

    private static func capturedValue(_ move: ChessMove, in state: GameState) -> Int {
        if move.flag == .enPassant { return PieceType.pawn.materialValue }
        return state.board[move.to.row][move.to.col]?.type.materialValue ?? 0
    }

    private static func isCapture(_ move: ChessMove, in state: GameState) -> Bool {
        capturedValue(move, in: state) > 0
    }

    /// Čist dobitak uzimanja kad obe strane na tom polju nastave da uzimaju najjeftinijom
    /// figurom dok im se isplati. Koristi legalne poteze, pa vezana figura ne brani.
    static func captureGain(_ move: ChessMove, in state: GameState) -> Int {
        var gain = capturedValue(move, in: state)
        if case .promotion(let type) = move.flag { gain += type.materialValue - PieceType.pawn.materialValue }
        let next = state.applyingForSearch(move)
        let recaptures = MoveGenerator.legalMoves(for: next.currentTurn, in: next).filter { $0.to == move.to }
        guard let cheapest = recaptures.min(by: { attackerValue($0, in: next) < attackerValue($1, in: next) }) else { return gain }
        return gain - max(0, captureGain(cheapest, in: next))
    }

    private static func attackerValue(_ move: ChessMove, in state: GameState) -> Int {
        // Od četiri promocije uzima se dama: najveći dobitak ide prvi.
        let piece = state.board[move.from.row][move.from.col]?.type.materialValue ?? 0
        if case .promotion(let type) = move.flag { return piece * 10 - type.materialValue }
        return piece * 10
    }

    // MARK: Viljuška

    /// Figura posle poteza napada bar dve mete (kralja, ili figuru čije uzimanje donosi bar
    /// `minGain`), a protivnik ne može da je uzme bez gubitka.
    static func isFork(_ move: ChessMove, in state: GameState) -> Bool {
        let next = state.applyingForSearch(move)
        guard let piece = next.board[move.to.row][move.to.col], piece.type != .king else { return false }
        let answers = MoveGenerator.legalMoves(for: next.currentTurn, in: next).filter { $0.to == move.to }
        if answers.contains(where: { captureGain($0, in: next) > -100 }) { return false }

        // Isti raspored, ali kao da je napadač opet na potezu.
        var again = next
        again.currentTurn = piece.color
        again.enPassantTarget = nil
        let hits = MoveGenerator.pseudoLegalMoves(for: piece, at: move.to, in: again).filter { hit in
            // Vezana figura ne preti.
            if MoveGenerator.isInCheck(color: piece.color, in: again.applyingForSearch(hit)) { return false }
            guard let target = again.board[hit.to.row][hit.to.col] else { return false }
            return target.type == .king || captureGain(hit, in: again) >= minGain
        }
        return Set(hits.map(\.to)).count >= 2
    }
}
