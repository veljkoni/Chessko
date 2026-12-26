import SwiftUI
import UIKit

// MARK: - Haptics

enum Haptics {
    @MainActor
    static func impact(_ style: UIImpactFeedbackGenerator.FeedbackStyle) {
        guard UserDefaults.standard.bool(forKey: "hapticsEnabled") else { return }
        UIImpactFeedbackGenerator(style: style).impactOccurred()
    }
    @MainActor
    static func notification(_ type: UINotificationFeedbackGenerator.FeedbackType) {
        guard UserDefaults.standard.bool(forKey: "hapticsEnabled") else { return }
        UINotificationFeedbackGenerator().notificationOccurred(type)
    }
    @MainActor
    static func selection() {
        guard UserDefaults.standard.bool(forKey: "hapticsEnabled") else { return }
        UISelectionFeedbackGenerator().selectionChanged()
    }
}

// MARK: - Difficulty

enum GameDifficulty: String, CaseIterable, Sendable, Codable {
    case beginner  = "beginner"
    case easy      = "easy"
    case medium    = "medium"
    case hard      = "hard"
    case stockfish = "stockfish"

    var label: String {
        switch self {
        case .beginner:  return Loc("Početnik")
        case .easy:      return Loc("Lako")
        case .medium:    return Loc("Srednje")
        case .hard:      return Loc("Teško")
        case .stockfish: return "Stockfish"
        }
    }

    var chessAIDifficulty: ChessAI.Difficulty {
        switch self {
        case .beginner:         return .beginner
        case .easy:             return .easy
        case .medium:           return .medium
        case .hard, .stockfish: return .hard
        }
    }
}

// MARK: - Stockfish Level
//
// Strength of the Stockfish engine, controlled purely by search depth.
// (UCI_LimitStrength/UCI_Elo wedged the engine on the 2nd move, so we weaken
//  it by limiting `go depth` instead — the same flow that always worked.)

enum StockfishLevel: String, CaseIterable, Sendable, Codable {
    case beginner
    case casual
    case intermediate
    case advanced
    case expert
    case maximum

    /// Search depth passed to `go depth`. Higher = stronger.
    var searchDepth: Int {
        switch self {
        case .beginner:     return 1
        case .casual:       return 3
        case .intermediate: return 5
        case .advanced:     return 8
        case .expert:       return 11
        case .maximum:      return 15
        }
    }

    /// Approximate ELO for display purposes only (not used for engine strength).
    var elo: String? {
        switch self {
        case .beginner:     return "~1320"
        case .casual:       return "~1600"
        case .intermediate: return "~1900"
        case .advanced:     return "~2200"
        case .expert:       return "~2600"
        case .maximum:      return nil
        }
    }
}

// MARK: - Jačina Chesska
//
// Jedan klizač umesto pet nivoa i posebnog Stockfish menija. Stockfish od oko 1320 i 1600 se
// ne nudi: te jačine već daju slabiji nivoi. Android: `logic/ComputerStrength.kt`, isti spisak.

struct ComputerStrength: Equatable, Sendable {
    let difficulty: GameDifficulty
    /// Samo uz `.stockfish`.
    let level: StockfishLevel?
    /// `nil` = najjače, bez broja.
    let rating: Int?

    static let all: [ComputerStrength] = [
        .init(difficulty: .beginner, level: nil, rating: 500),
        .init(difficulty: .easy, level: nil, rating: 900),
        .init(difficulty: .medium, level: nil, rating: 1300),
        .init(difficulty: .hard, level: nil, rating: 1700),
        .init(difficulty: .stockfish, level: .intermediate, rating: 1900),
        .init(difficulty: .stockfish, level: .advanced, rating: 2200),
        .init(difficulty: .stockfish, level: .expert, rating: 2600),
        .init(difficulty: .stockfish, level: .maximum, rating: nil),
    ]

    /// Sačuvan nivo koji se više ne nudi pada na prvi Stockfish.
    static func index(difficulty: GameDifficulty, level: StockfishLevel) -> Int {
        all.firstIndex { $0.difficulty == difficulty && ($0.level == nil || $0.level == level) }
            ?? all.firstIndex { $0.difficulty == difficulty } ?? 0
    }

    @MainActor var text: String { rating.map { LocF("oko %@", String($0)) } ?? Loc("Najjače") }
}

// MARK: - Animating Piece

struct AnimatingPiece: Sendable {
    let piece: ChessPiece
    let from: Position
    let to: Position
}

// MARK: - Flying Capture
// Tracks a piece that was just captured and is animating from board to captured section.

struct FlyingCapture: Sendable {
    let piece: ChessPiece
    let fromPosition: Position
}

// MARK: - Game Mode

enum GameMode: String, Codable {
    case vsComputer
    case localFriend
    /// Partija sa prijateljem preko interneta (`OnlineViewModel` drzi vezu).
    case online
}

// MARK: - Game View Model

@Observable
@MainActor
final class GameViewModel {

    // MARK: State

    var gameState: GameState = .initial()
    var selectedPosition: Position?
    var legalMovesForSelected: [ChessMove] = []
    var isThinking = false
    var lastMove: ChessMove?
    var difficulty: GameDifficulty = {
        if let raw = UserDefaults.standard.string(forKey: "selectedDifficulty"),
           let diff = GameDifficulty(rawValue: raw) {
            return diff
        }
        return .medium
    }()
    /// Lik protiv kog se igra; `nil` = računar na nivou `difficulty`.
    private(set) var opponent: HumanOpponent? = nil
    static let opponentKey = "chessko.opponent"
    private var hasRecordedGameEnd: Bool = false
    var stockfishLevel: StockfishLevel = .intermediate
    var promotionMove: ChessMove?
    var showPromotion = false
    var animatingPiece: AnimatingPiece?
    var flyingCapture: FlyingCapture?

    var gameMode: GameMode = .vsComputer
    var playerColor: PieceColor = .white

    // MARK: Online (igra preko interneta)

    /// Poziva se posle svakog SOPSTVENOG poteza u `.online`: `ply` = broj poteza
    /// PRE ovog, `uci` = potez sa slovom promocije ako je ima.
    var onLocalMove: ((Int, String) -> Void)?
    /// Poziva se kad je tabla gotova po pravilima (mat, pat, remi po pravilu)
    /// posle bilo kog poteza ili posle `replaceMoves`.
    var onBoardFinished: (() -> Void)?
    /// Postavlja ga `OnlineViewModel` iz `OnlineMachine.canAct`; gleda se samo u `.online`.
    var onlineCanMove: Bool = true {
        didSet {
            // Otvoren izbor promocije ne sme ostati mrtav kad masina prestane da dozvoljava poteze.
            if gameMode == .online, !onlineCanMove, showPromotion { cancelPromotion() }
        }
    }
    /// Kraj online partije; dok je postavljen, tabla je u `.online` zakljucana.
    private(set) var onlineResult: OnlineResult?

    /// Slot online partije — preziveva gasenje aplikacije dok partija traje.
    static let onlineSaveKey = "chessko.savedGame.online"

    var activePlayerColor: PieceColor {
        gameMode == .localFriend ? gameState.currentTurn : playerColor
    }

    // Game review (move-by-move navigation)
    var viewingMoveIndex: Int? = nil

    // Evaluation bar
    var evaluationScore: Double = 0.0
    var evaluationMateIn: Int? = nil

    private let stockfish = StockfishBridge()
    private var gameGeneration = 0

    // Undo history: (state before move, lastMove before move)
    private var history: [(state: GameState, lastMove: ChessMove?)] = []

    // MARK: Init

    /// `saveKey` odredjuje slot u `UserDefaults`-u u koji ovaj primerak cuva
    /// partiju. Podrazumevana vrednost je slot slobodne partije, pa nijedno
    /// postojece mesto poziva ne menja ponasanje niti gubi zateceni save.
    init(saveKey: String = GameViewModel.freePlaySaveKey) {
        self.savedGameKey = saveKey
        UserDefaults.standard.register(defaults: [
            "soundEnabled": true,
            "hapticsEnabled": true,
            "boardTheme": "classic",
            "showCoordinates": true,
            "showLastMoveHighlight": true,
            "showLegalMoves": true,
            "autoPromoteToQueen": false,
            "pieceStyle": PieceStyle.defaultStyle.rawValue,
            "rotateBoardInLocalPlay": true,
            "showEvalBar": false
        ])
        Task { await stockfish.start() }
        load()   // restore game from previous session (no-op if nothing saved)
        updateEvaluation()
    }

    /// Teme Polarna/Smaragd/Pesak/Sajber i stilovi Neonski/Drvene/Metalne/Ravne/Tanke su obrisani
    /// (odluka vlasnika, spec § 11/§ 12). Obrisana TEMA se prepisuje na `classic` (mreža u
    /// Podešavanjima poredi sirov string). Obrisan STIL se briše: važi `PieceStyle.defaultStyle`,
    /// a aplikacija ne upisuje vrednost koja bi posle izgledala kao korisnikov izbor. Idempotentno.
    static func migrateRemovedAppearance(_ defaults: UserDefaults = .standard) {
        if let raw = defaults.string(forKey: "boardTheme"), BoardTheme(rawValue: raw) == nil {
            defaults.set(BoardTheme.classic.rawValue, forKey: "boardTheme")
        }
        if let raw = defaults.string(forKey: "pieceStyle"), PieceStyle(rawValue: raw) == nil {
            defaults.removeObject(forKey: "pieceStyle")
        }
    }

    // MARK: Computed

    var allHistoryStates: [(state: GameState, lastMove: ChessMove?)] {
        var list: [(state: GameState, lastMove: ChessMove?)] = []
        if !history.isEmpty {
            list.append((history[0].state, nil))
            for i in 1..<history.count {
                list.append((history[i].state, history[i].lastMove))
            }
            list.append((gameState, lastMove))
        } else {
            list.append((gameState, lastMove))
        }
        return list
    }

    /// Partija za ekran analize: potezi se odigravaju ponovo od početne pozicije.
    var analysisInput: AnalysisInput {
        let all = allHistoryStates
        let moves = all.dropFirst().compactMap(\.lastMove)
        return AnalysisInput(
            replay: GameReplay(start: all.first?.state ?? .initial(), moves: moves),
            mine: gameMode == .localFriend ? nil : playerColor,
            archiveId: isStepGame ? nil : GameArchive.gameId(opponent: archivedOpponent, playerIsWhite: archivedSide,
                                                             moves: moves.map(\.uci)))
    }

    private var archivedOpponent: ArchivedOpponent {
        switch gameMode {
        case .vsComputer: return .computer
        case .localFriend: return .friend
        case .online: return .online
        }
    }

    private var archivedSide: Bool? { gameMode == .localFriend ? nil : playerColor == .white }

    /// Upisuje završenu partiju u arhivu. `loser == nil` je remi. Koraci Puta ne ulaze.
    private func archiveGame(loser: PieceColor?) {
        guard !isStepGame else { return }
        let result: ArchivedResult
        if let loser {
            if gameMode == .localFriend { result = loser == .white ? .blackWon : .whiteWon }
            else { result = loser == playerColor ? .loss : .win }
        } else {
            result = .draw
        }
        GameArchive.shared.add(opponent: archivedOpponent, person: gameMode == .vsComputer ? opponent : nil, playerIsWhite: archivedSide, result: result,
                               moves: allHistoryStates.dropFirst().compactMap { $0.lastMove?.uci })
    }

    /// Kraj na tabli ili predaja; ne radi ništa dok partija traje.
    private func archiveIfFinished() {
        switch gameState.status {
        case .checkmate(let loser), .resigned(let loser): archiveGame(loser: loser)
        case .draw: archiveGame(loser: nil)
        case .playing, .check: break
        }
    }

    var displayState: GameState {
        guard let idx = viewingMoveIndex, idx < allHistoryStates.count else { return gameState }
        return allHistoryStates[idx].state
    }

    var displayLastMove: ChessMove? {
        guard let idx = viewingMoveIndex, idx < allHistoryStates.count else { return lastMove }
        return allHistoryStates[idx].lastMove
    }

    var isReviewing: Bool {
        viewingMoveIndex != nil && viewingMoveIndex != (allHistoryStates.count - 1)
    }

    var currentReviewMoveIndex: Int {
        viewingMoveIndex ?? max(0, allHistoryStates.count - 1)
    }

    var totalReviewMoves: Int {
        max(0, allHistoryStates.count - 1)
    }

    var canStepBackward: Bool {
        currentReviewMoveIndex > 0
    }

    var canStepForward: Bool {
        viewingMoveIndex != nil && viewingMoveIndex! < (allHistoryStates.count - 1)
    }

    func goToStart() {
        if !allHistoryStates.isEmpty {
            viewingMoveIndex = 0
            updateEvaluation()
        }
    }

    func stepBackward() {
        let cur = viewingMoveIndex ?? (allHistoryStates.count - 1)
        if cur > 0 {
            viewingMoveIndex = cur - 1
            updateEvaluation()
        }
    }

    func stepForward() {
        let cur = viewingMoveIndex ?? (allHistoryStates.count - 1)
        if cur < allHistoryStates.count - 1 {
            let next = cur + 1
            viewingMoveIndex = (next == allHistoryStates.count - 1) ? nil : next
            updateEvaluation()
        }
    }

    func goToEnd() {
        viewingMoveIndex = nil
        updateEvaluation()
    }

    func goToMove(_ moveNumber: Int) {
        if moveNumber >= 0 && moveNumber < allHistoryStates.count {
            viewingMoveIndex = (moveNumber == allHistoryStates.count - 1) ? nil : moveNumber
            updateEvaluation()
        }
    }

    func updateEvaluation() {
        let state = displayState
        Task.detached {
            let (score, mate) = ChessAI.evaluatePosition(state: state)
            await MainActor.run {
                self.evaluationScore = score
                self.evaluationMateIn = mate
            }
        }
    }

    func resign() {
        guard canResign, gameMode != .online else { return }   // online: predaju vodi OnlineMachine
        let loser = activePlayerColor
        gameState.status = .resigned(loser)
        viewingMoveIndex = nil
        save()
        SoundManager.shared.playMove()
        Haptics.notification(.error)
        updateEvaluation()

        // Predaja u koraku Puta se NE upisuje u statistiku. To je jedini
        // predvidjen izlaz iz koraka koji igrac ne moze da dobije, pa bi upis
        // poraza i gasenje niza pobeda kaznjavali korisnika sto je upotrebio
        // ono sto mu je samo ponudjeno. Odigrana partija u koraku se broji
        // normalno — kaznjava se samo predaja.
        if gameMode == .vsComputer && !hasRecordedGameEnd && !isStepGame {
            hasRecordedGameEnd = true
            if loser == playerColor {
                StatsManager.shared.recordGameLost()
            } else {
                StatsManager.shared.recordGameWon()
            }
        }
        archiveIfFinished()
    }

    var isPlayerTurn: Bool {
        if isReviewing { return false }
        if gameMode == .online {
            return onlineResult == nil && onlineCanMove && !isGameOver
                && gameState.currentTurn == playerColor
        }
        if gameMode == .localFriend {
            return !isGameOver && !isThinking
        } else {
            return gameState.currentTurn == playerColor && !isThinking
        }
    }

    var isGameOver: Bool {
        switch gameState.status {
        case .checkmate, .draw, .resigned: return true
        default: return false
        }
    }

    var isStockfishAvailable: Bool { stockfish.isAvailable }

    var canUndo: Bool { gameMode != .online && !history.isEmpty && !isThinking && !isGameOver && !isReviewing }

    var canResign: Bool { gameMode != .online && !isGameOver && !isThinking && (!history.isEmpty || !gameState.moveNotations.isEmpty) }

    var hasSavedGame: Bool { UserDefaults.standard.data(forKey: savedGameKey) != nil }

    /// True when the board should be displayed from black's perspective (rows and cols reversed).
    var isFlipped: Bool {
        if gameMode == .localFriend {
            // Posle mata niko nije na potezu, pa tabla ostaje okrenuta onome ko je matirao.
            var facing = gameState.currentTurn
            if case .checkmate(let loser) = gameState.status { facing = loser.opposite }
            return UserDefaults.standard.bool(forKey: "rotateBoardInLocalPlay") && facing == .black
        } else {
            return playerColor == .black
        }
    }

    var statusMessage: String {
        switch gameState.status {
        case .playing:
            if gameMode == .localFriend {
                return gameState.currentTurn == .white
                    ? Loc("Beli je na potezu")
                    : Loc("Crni je na potezu")
            } else if gameMode == .online {
                return gameState.currentTurn == playerColor
                    ? Loc("Tvoj potez")
                    : Loc("Prijatelj je na potezu")
            } else {
                return gameState.currentTurn == playerColor
                    ? Loc("Tvoj potez")
                    : LocF("%@ razmišlja", opponent?.name ?? HumanOpponent.computerName)
            }
        case .check(let c):
            if gameMode == .localFriend {
                return c == .white
                    ? Loc("Šah! Beli kralj je napadnut.")
                    : Loc("Šah! Crni kralj je napadnut.")
            } else {
                return c == playerColor
                    ? Loc("Šah! Tvoj kralj je napadnut.")
                    : Loc("Šah! Napadaš kralja.")
            }
        // Ishod je rodno neutralan (spec § 5, § 16): „Partija je predata · pobeda
        // crnih", ne „Izgubio si". Bez emoji-ja (izgled „Veče") — poruka je naslov.
        case .checkmate(let c):
            return c == .white ? Loc("Mat · pobeda crnih") : Loc("Mat · pobeda belih")
        case .resigned(let c):
            return c == .white
                ? Loc("Partija je predata · pobeda crnih")
                : Loc("Partija je predata · pobeda belih")
        case .draw(let reason):
            switch reason {
            case .stalemate:            return Loc("Pat – remi!")
            case .fiftyMoves:           return Loc("Remi – pravilo 50 poteza.")
            case .repetition:           return Loc("Remi – ponavljanje pozicije.")
            case .insufficientMaterial: return Loc("Remi – nedovoljan materijal.")
            case .agreement:            return Loc("Remi – dogovor.")
            }
        }
    }

    // MARK: - User Interaction

    func tap(position: Position) {
        if isReviewing {
            goToEnd()
            return
        }
        guard isPlayerTurn, !isGameOver else { return }

        if selectedPosition != nil,
           let move = legalMovesForSelected.first(where: { $0.to == position }) {
            handleMove(move)
            return
        }

        if let piece = gameState.board[position.row][position.col], piece.color == activePlayerColor {
            if selectedPosition != position {
                Haptics.selection()
            }
            selectedPosition = position
            legalMovesForSelected = MoveGenerator.legalMoves(for: activePlayerColor, in: gameState)
                .filter { $0.from == position }
        } else {
            selectedPosition = nil
            legalMovesForSelected = []
        }
    }

    private func handleMove(_ move: ChessMove) {
        if case .promotion = move.flag {
            if UserDefaults.standard.bool(forKey: "autoPromoteToQueen") {
                execute(ChessMove(from: move.from, to: move.to, flag: .promotion(.queen)))
            } else {
                // Show promotion picker — wait for player to choose
                promotionMove = move
                showPromotion = true
            }
        } else {
            execute(move)
        }
    }

    /// Called by the UI when the player picks a promotion piece.
    func confirmPromotion(_ type: PieceType) {
        if gameMode == .online, !onlineCanMove || onlineResult != nil {
            cancelPromotion()   // nema poteza i nema onLocalMove dok masina ne moze da deluje
            return
        }
        guard let move = promotionMove else { return }
        promotionMove = nil
        showPromotion = false
        execute(ChessMove(from: move.from, to: move.to, flag: .promotion(type)))
    }

    /// Called if the player dismisses the promotion sheet without choosing.
    func cancelPromotion() {
        promotionMove = nil
        showPromotion = false
        selectedPosition = nil
        legalMovesForSelected = []
    }

    private func execute(_ move: ChessMove, addToHistory: Bool = true, remote: Bool = false) {
        let plyBefore = gameState.moveHistory.count
        // Online nema undo (`canUndo`), ali istoriju stanja drzi kao i ostali modovi:
        // iz nje se racuna `allHistoryStates` (pregled poteza i analiza partije).
        // ── Capture info BEFORE state change ────────────────────────────────
        let capturedPiece: ChessPiece?
        let captureFromPos: Position
        if move.flag == .enPassant {
            // En passant: captured pawn is one row in front of the destination
            let dir = gameState.currentTurn == .white ? 1 : -1
            let epPos = Position(row: move.to.row + dir, col: move.to.col)
            capturedPiece = gameState.board[epPos.row][epPos.col]
            captureFromPos = epPos
        } else {
            capturedPiece = gameState.board[move.to.row][move.to.col]
            captureFromPos = move.to
        }
        let isCapture = capturedPiece != nil

        // Exclude captured piece from display immediately (BEFORE state change)
        if let captured = capturedPiece {
            flyingCapture = FlyingCapture(piece: captured, fromPosition: captureFromPos)
        }

        if addToHistory {
            history.append((state: gameState, lastMove: lastMove))
        }

        // Set up piece animation BEFORE state change (same render cycle = no flicker)
        if let piece = gameState.board[move.from.row][move.from.col] {
            animatingPiece = AnimatingPiece(piece: piece, from: move.from, to: move.to)
        }

        let newState = gameState.applying(move)
        viewingMoveIndex = nil

        if gameMode == .localFriend {
            withAnimation(.easeInOut(duration: 0.5)) {
                gameState = newState
                lastMove = move
                selectedPosition = nil
                legalMovesForSelected = []
            }
        } else {
            gameState = newState
            withAnimation(.easeInOut(duration: 0.2)) {
                lastMove = move
                selectedPosition = nil
                legalMovesForSelected = []
            }
        }
        save()   // persist after every move
        updateEvaluation()

        // Sound + haptics based on outcome
        switch newState.status {
        case .checkmate(let c):
            SoundManager.shared.playMove()
            Haptics.notification(c == playerColor ? .error : .success)
            if !hasRecordedGameEnd && gameMode == .vsComputer {
                hasRecordedGameEnd = true
                if c != playerColor {
                    StatsManager.shared.recordGameWon()
                } else {
                    StatsManager.shared.recordGameLost()
                }
            }
        case .resigned(let c):
            SoundManager.shared.playMove()
            Haptics.notification(c == playerColor ? .error : .success)
            if !hasRecordedGameEnd && gameMode == .vsComputer {
                hasRecordedGameEnd = true
                if c != playerColor {
                    StatsManager.shared.recordGameWon()
                } else {
                    StatsManager.shared.recordGameLost()
                }
            }
        case .draw:
            SoundManager.shared.playMove()
            Haptics.notification(.warning)
            if !hasRecordedGameEnd && gameMode == .vsComputer {
                hasRecordedGameEnd = true
                StatsManager.shared.recordGameDrawn()
            }
        case .check:
            SoundManager.shared.playMove()
            Haptics.notification(.warning)
        case .playing:
            if isCapture { SoundManager.shared.playCapture() } else { SoundManager.shared.playMove() }
            Haptics.impact(isCapture ? .medium : .light)
        }

        // Clear slide animation then spring the captured piece into its section
        Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(280))
            animatingPiece = nil
            if self.flyingCapture != nil {
                withAnimation(.spring(duration: 0.4, bounce: 0.3)) {
                    self.flyingCapture = nil
                }
            }
        }

        if gameMode != .online { archiveIfFinished() }
        if gameMode == .online {
            if !remote { onLocalMove?(plyBefore, move.uci) }
            if isGameOver { onBoardFinished?() }
            return
        }
        if !isGameOver { triggerAI() }
    }

    // MARK: - Undo

    func undo() {
        guard gameMode != .online, canUndo else { return }
        flyingCapture = nil
        viewingMoveIndex = nil

        if gameMode == .localFriend {
            if let last = history.popLast() {
                withAnimation(.easeInOut(duration: 0.5)) {
                    gameState = last.state
                    lastMove = last.lastMove
                    selectedPosition = nil
                    legalMovesForSelected = []
                }
                SoundManager.shared.playMove()
                Haptics.impact(.rigid)
                save()
                updateEvaluation()
            }
            return
        }

        // Pop states until we're back at the player's turn
        while let last = history.last {
            history.removeLast()
            if last.state.currentTurn == playerColor {
                withAnimation(.easeInOut(duration: 0.2)) {
                    gameState = last.state
                    lastMove = last.lastMove
                    selectedPosition = nil
                    legalMovesForSelected = []
                }
                SoundManager.shared.playMove()
                Haptics.impact(.rigid)
                save()
                updateEvaluation()
                return
            }
        }
    }

    // MARK: - Difficulty

    func setOpponent(_ new: HumanOpponent?) {
        opponent = new
        UserDefaults.standard.set(new?.rawValue, forKey: Self.opponentKey)
        save()
    }

    /// Izbor nivoa je izbor računara, pa lik prestaje da igra.
    func setDifficulty(_ newDifficulty: GameDifficulty) {
        if opponent != nil { setOpponent(nil) }
        difficulty = newDifficulty
        UserDefaults.standard.set(newDifficulty.rawValue, forKey: "selectedDifficulty")
        save()
    }

    /// Ime i jačina protivnika u jednom redu, za Podešavanja: „Vera, oko 1300".
    var opponentSummary: String {
        (opponent?.name ?? HumanOpponent.computerName) + ", " + opponentStrengthText
    }

    var opponentStrengthText: String {
        opponent?.ratingText
            ?? ComputerStrength.all[ComputerStrength.index(difficulty: difficulty, level: stockfishLevel)].text
    }

    func setStockfishLevel(_ level: StockfishLevel) {
        stockfishLevel = level
        save()
    }

    // MARK: - AI

    private func triggerAI() {
        guard gameMode == .vsComputer else { return }
        guard gameState.currentTurn != playerColor else { return }
        guard !isThinking else { return }
        isThinking = true

        let capturedState = gameState
        let capturedColor = gameState.currentTurn
        let capturedDifficulty = difficulty
        let capturedDepth = stockfishLevel.searchDepth
        let capturedGeneration = gameGeneration
        let stockfishRef = stockfish
        let person = opponent

        Task {
            try? await Task.sleep(for: .milliseconds(person == nil ? 300 : Int.random(in: 400...1100)))

            let move: ChessMove?

            let human = await Task.detached(priority: .userInitiated) { () -> ChessMove? in
                guard let person, let net = HumanNet.shared else { return nil }
                return person.move(for: capturedState, ply: capturedState.moveHistory.count, net: net, book: .shared)
            }.value

            if let human {
                move = human
            } else if capturedDifficulty == .stockfish && stockfishRef.isAvailable {
                move = await stockfishRef.bestMove(for: capturedState, depth: capturedDepth)
            } else {
                let aiDiff = capturedDifficulty.chessAIDifficulty
                move = await Task.detached(priority: .userInitiated) {
                    ChessAI(difficulty: aiDiff).bestMove(for: capturedColor, in: capturedState)
                }.value
            }

            guard self.gameGeneration == capturedGeneration else {
                self.isThinking = false
                return
            }

            if let move {
                // Capture info BEFORE state change
                let capturedPiece: ChessPiece?
                let captureFromPos: Position
                if move.flag == .enPassant {
                    let dir = self.gameState.currentTurn == .white ? 1 : -1
                    let epPos = Position(row: move.to.row + dir, col: move.to.col)
                    capturedPiece = self.gameState.board[epPos.row][epPos.col]
                    captureFromPos = epPos
                } else {
                    capturedPiece = self.gameState.board[move.to.row][move.to.col]
                    captureFromPos = move.to
                }
                let isCapture = capturedPiece != nil

                if let captured = capturedPiece {
                    self.flyingCapture = FlyingCapture(piece: captured, fromPosition: captureFromPos)
                }

                self.history.append((state: self.gameState, lastMove: self.lastMove))

                if let piece = self.gameState.board[move.from.row][move.from.col] {
                    self.animatingPiece = AnimatingPiece(piece: piece, from: move.from, to: move.to)
                }

                let newState = self.gameState.applying(move)
                self.gameState = newState
                withAnimation(.easeInOut(duration: 0.2)) {
                    self.lastMove = move
                }
                self.save()   // posle `lastMove`: inače se čuva prethodni potez
                self.archiveIfFinished()

                switch newState.status {
                case .checkmate(let c):
                    SoundManager.shared.playMove()
                    Haptics.notification(c == self.playerColor ? .error : .success)
                    if !self.hasRecordedGameEnd && self.gameMode == .vsComputer {
                        self.hasRecordedGameEnd = true
                        if c != self.playerColor {
                            StatsManager.shared.recordGameWon()
                        } else {
                            StatsManager.shared.recordGameLost()
                        }
                    }
                case .resigned(let c):
                    SoundManager.shared.playMove()
                    Haptics.notification(c == self.playerColor ? .error : .success)
                    if !self.hasRecordedGameEnd && self.gameMode == .vsComputer {
                        self.hasRecordedGameEnd = true
                        if c != self.playerColor {
                            StatsManager.shared.recordGameWon()
                        } else {
                            StatsManager.shared.recordGameLost()
                        }
                    }
                case .draw:
                    SoundManager.shared.playMove()
                    Haptics.notification(.warning)
                    if !self.hasRecordedGameEnd && self.gameMode == .vsComputer {
                        self.hasRecordedGameEnd = true
                        StatsManager.shared.recordGameDrawn()
                    }
                case .check:
                    SoundManager.shared.playMove()
                    Haptics.notification(.warning)
                case .playing:
                    if isCapture { SoundManager.shared.playCapture() } else { SoundManager.shared.playMove() }
                    Haptics.impact(isCapture ? .medium : .light)
                }

                Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(280))
                    self.animatingPiece = nil
                    if self.flyingCapture != nil {
                        withAnimation(.spring(duration: 0.4, bounce: 0.3)) {
                            self.flyingCapture = nil
                        }
                    }
                }
            }
            self.isThinking = false
        }
    }

    // MARK: - Persistence

    /// Codable snapshot of everything needed to resume a game.
    private struct SavedGame: Codable {
        struct HistoryEntry: Codable {
            let state: GameState
            let lastMove: ChessMove?
        }
        let gameState: GameState
        let history: [HistoryEntry]
        let lastMove: ChessMove?
        let difficulty: GameDifficulty
        let playerColor: PieceColor
        let stockfishLevel: StockfishLevel
        let gameMode: GameMode
        let opponent: HumanOpponent?

        private enum CodingKeys: String, CodingKey {
            case gameState, history, lastMove, difficulty, playerColor, stockfishLevel, gameMode, opponent
        }

        init(gameState: GameState, history: [HistoryEntry], lastMove: ChessMove?,
             difficulty: GameDifficulty, playerColor: PieceColor, stockfishLevel: StockfishLevel, gameMode: GameMode,
             opponent: HumanOpponent?) {
            self.opponent       = opponent
            self.gameState      = gameState
            self.history        = history
            self.lastMove       = lastMove
            self.difficulty     = difficulty
            self.playerColor    = playerColor
            self.stockfishLevel = stockfishLevel
            self.gameMode       = gameMode
        }

        init(from decoder: Decoder) throws {
            let c          = try decoder.container(keyedBy: CodingKeys.self)
            gameState      = try c.decode(GameState.self,        forKey: .gameState)
            history        = try c.decode([HistoryEntry].self,   forKey: .history)
            lastMove       = try c.decodeIfPresent(ChessMove.self, forKey: .lastMove)
            difficulty     = try c.decode(GameDifficulty.self,   forKey: .difficulty)
            playerColor    = (try? c.decode(PieceColor.self,     forKey: .playerColor)) ?? .white
            stockfishLevel = (try? c.decode(StockfishLevel.self, forKey: .stockfishLevel)) ?? .intermediate
            gameMode       = (try? c.decode(GameMode.self,       forKey: .gameMode)) ?? .vsComputer
            opponent       = try? c.decode(HumanOpponent.self,   forKey: .opponent)
        }
    }

    /// Slot slobodne partije (tab Igra). Ime je zateceno — menjanje bi obrisalo
    /// partiju svakom korisniku koji nadogradi aplikaciju.
    static let freePlaySaveKey = "chessko.savedGame"

    /// Slot partije jednog `game` koraka Puta. Zaseban po koraku, pa prekinuta
    /// partija iz koraka moze da se nastavi a da ne dodirne slobodnu partiju.
    static func stepSaveKey(_ stepId: String) -> String { "chessko.savedGame.step.\(stepId)" }

    /// Tacno kad je ovaj model pokrenut kao korak Puta. Izvodi se iz kljuca da
    /// ne bi postojao drugi izvor istine.
    var isStepGame: Bool { savedGameKey.hasPrefix("chessko.savedGame.step.") }

    /// Brise slot koraka. Napredak Puta pamti `ProgressStore`, pa sacuvana
    /// partija posle zavrsenog koraka nema kome da sluzi — a `UserDefaults` se
    /// pri pokretanju ucitava ceo, pa bi se sa vise `game` koraka samo gomilao.
    func clearStepSave() {
        guard isStepGame else { return }
        UserDefaults.standard.removeObject(forKey: savedGameKey)
    }

    /// Kljuc pod kojim OVAJ primerak cuva i cita partiju.
    ///
    /// Od Faze 4a postoje dva ziva primerka modela: slobodna partija na tabu
    /// Igra i partija `game` koraka Puta. Sa jednim zajednickim kljucem drugi
    /// primerak bi pri kreiranju ucitao partiju koju korisnik ima u toku na
    /// tabu Igra, a prvim potezom je pregazio — partija u toku bi nestala bez
    /// ijednog upozorenja. Zato je kljuc svojstvo primerka, a ne konstanta.
    private let savedGameKey: String

    /// Serialise current state to UserDefaults.
    private func save() {
        // Posle kraja online partije slot se ne sme ponovo napraviti (relaunch bi je vratio kao zivu).
        if gameMode == .online, onlineResult != nil { return }
        let snap = SavedGame(
            gameState:      gameState,
            history:        history.map { SavedGame.HistoryEntry(state: $0.state, lastMove: $0.lastMove) },
            lastMove:       lastMove,
            difficulty:     difficulty,
            playerColor:    playerColor,
            stockfishLevel: stockfishLevel,
            gameMode:       gameMode,
            opponent:       opponent
        )
        if let data = try? JSONEncoder().encode(snap) {
            UserDefaults.standard.set(data, forKey: savedGameKey)
        }
    }

    /// Restore state from UserDefaults; no-op if nothing is saved or data is corrupt.
    private func load() {
        opponent = UserDefaults.standard.string(forKey: Self.opponentKey).flatMap(HumanOpponent.init)
        if let raw = UserDefaults.standard.string(forKey: "selectedDifficulty"),
           let diff = GameDifficulty(rawValue: raw) {
            difficulty = diff
        }

        guard
            let data  = UserDefaults.standard.data(forKey: savedGameKey),
            let saved = try? JSONDecoder().decode(SavedGame.self, from: data)
        else { return }

        gameState      = saved.gameState
        // Do 2.8 se posle poteza računara čuvao prethodni potez, pa se poslednji potez svake
        // pozicije uzima iz njenog spiska odigranih.
        history        = saved.history.map { ($0.state, $0.state.moveHistory.last ?? $0.lastMove) }
        lastMove       = saved.gameState.moveHistory.last ?? saved.lastMove
        difficulty     = saved.difficulty
        playerColor    = saved.playerColor
        stockfishLevel = saved.stockfishLevel
        gameMode       = saved.gameMode
        opponent       = saved.opponent

        // If it's the AI's turn at load time, trigger it
        if gameMode == .vsComputer && gameState.currentTurn != playerColor && !isGameOver {
            triggerAI()
        }
    }

    private func clearSave() {
        UserDefaults.standard.removeObject(forKey: savedGameKey)
    }

    // MARK: - New Game

    func newGame(gameMode: GameMode = .vsComputer, playerColor: PieceColor = .white) {
        self.gameMode = gameMode
        self.playerColor = playerColor
        self.hasRecordedGameEnd = false
        self.onlineResult = nil
        self.viewingMoveIndex = nil
        if let raw = UserDefaults.standard.string(forKey: "selectedDifficulty"),
           let diff = GameDifficulty(rawValue: raw) {
            self.difficulty = diff
        }
        gameGeneration += 1
        flyingCapture = nil
        clearSave()
        history.removeAll()
        withAnimation {
            gameState = .initial()
            selectedPosition = nil
            legalMovesForSelected = []
            lastMove = nil
            isThinking = false
        }
        updateEvaluation()
        // When player picks black, AI (white) moves first
        if gameMode == .vsComputer && playerColor == .black {
            triggerAI()
        }
    }

    // MARK: - Partija iz koraka Puta

    /// Igrač je dobio partiju (mat ili predaja protivnika).
    var playerWon: Bool {
        switch gameState.status {
        case .checkmate(let loser), .resigned(let loser): return loser != playerColor
        default: return false
        }
    }

    /// Priprema partiju za `game` korak Puta.
    ///
    /// NAMERNO ne zove `newGame()`: on tezinu cita iz `selectedDifficulty`
    /// (podesavanje korisnika) i time bi pregazio tezinu koju propisuje korak,
    /// pa bi „Početnik" iz kurikuluma igrao Stockfish-om ako je korisnik tako
    /// podesio tab Igra. Ovaj primerak tezinu ne upisuje u podesavanja —
    /// slobodna partija je ne sme osetiti.
    ///
    /// Zapoceta partija iz ISTOG koraka se nastavlja: primerak ima sopstveni
    /// slot, pa ju je `init` vec ucitao. Zavrsena se ne nastavlja — ulazak u
    /// korak bi zavrsio na gotovoj tabli bez ijednog poteza koji se moze
    /// odigrati.
    func startStepGame(difficulty: GameDifficulty, startFEN: String?, opponent: HumanOpponent? = nil) {
        self.difficulty = difficulty
        self.opponent = opponent   // protivnika propisuje korak, ne podešavanja
        gameMode = .vsComputer

        if !gameState.moveNotations.isEmpty && !isGameOver {
            return   // nastavak; `load()` je po potrebi vec pokrenuo AI
        }

        hasRecordedGameEnd = false
        viewingMoveIndex = nil
        gameGeneration += 1
        flyingCapture = nil
        animatingPiece = nil
        promotionMove = nil
        showPromotion = false
        history.removeAll()

        // Neispravan FEN ne sme da ostavi korak bez table — isti obrazac kao
        // vezbe u lekcijama (`OpeningExerciseViewModel`).
        let start = startFEN.flatMap { GameState.fromFEN($0) } ?? .initial()
        // Igrac vodi stranu koja je na potezu u startnoj poziciji. Bez toga bi
        // korak sa `startFEN`-om u kome je crni na potezu odmah cekao potez
        // igraca koji tu stranu uopste ne igra.
        playerColor = start.currentTurn

        withAnimation {
            gameState = start
            selectedPosition = nil
            legalMovesForSelected = []
            lastMove = nil
            isThinking = false
        }
        save()   // slot koraka postoji od prvog trenutka, ne tek od prvog poteza
        updateEvaluation()
    }

    // MARK: - Igra preko interneta

    /// Gradi tablu iz pocetne pozicije sa tacno ovim potezima (UCI), bez zvuka i
    /// animacije. Staje na prvom potezu koji se ne razresava ili nije legalan.
    private func rebuildQuietly(moves: [String]) {
        var state = GameState.initial()
        var last: ChessMove?
        var rebuilt: [(state: GameState, lastMove: ChessMove?)] = []
        for uci in moves {
            guard let move = ChessMove.fromUCI(uci, in: state) else { break }
            rebuilt.append((state: state, lastMove: last))
            state = state.applying(move)
            last = move
        }
        gameGeneration += 1
        flyingCapture = nil
        animatingPiece = nil
        promotionMove = nil
        showPromotion = false
        viewingMoveIndex = nil
        isThinking = false
        history = rebuilt
        gameState = state
        lastMove = last
        selectedPosition = nil
        legalMovesForSelected = []
        save()
        updateEvaluation()
    }

    /// Pocinje (ili nastavlja posle ponovnog povezivanja) online partiju.
    func startOnlineGame(color: PieceColor, moves: [String]) {
        gameMode = .online
        playerColor = color
        hasRecordedGameEnd = true   // online se nikad ne upisuje u statistiku
        onlineResult = nil
        rebuildQuietly(moves: moves)
    }

    /// Primenjuje potez protivnika. `false` (bez ikakve promene) ako nije
    /// protivnikov red, partija je zakljucana ili potez nije legalan.
    func applyRemoteMove(_ uci: String) -> Bool {
        guard gameMode == .online, onlineResult == nil, !isGameOver,
              gameState.currentTurn != playerColor,
              let move = ChessMove.fromUCI(uci, in: gameState) else { return false }
        execute(move, addToHistory: true, remote: true)
        return true
    }

    /// Zamenjuje tablu tacno ovim potezima (stanje sa servera posle sinhronizacije).
    func replaceMoves(_ moves: [String]) {
        guard gameMode == .online, onlineResult == nil else { return }
        rebuildQuietly(moves: moves)
        if isGameOver { onBoardFinished?() }
    }

    /// Zakljucava online partiju i brise njen slot da je sledece pokretanje ne otvori.
    func endOnline(_ result: OnlineResult) {
        guard gameMode == .online else { return }
        onlineResult = result
        selectedPosition = nil
        legalMovesForSelected = []
        promotionMove = nil
        showPromotion = false
        switch result {
        case .drawAgreed:
            gameState.status = .draw(.agreement)
            SoundManager.shared.playMove()
            Haptics.notification(.warning)
        case .opponentResigned:
            gameState.status = .resigned(playerColor == .white ? .black : .white)
            SoundManager.shared.playMove()
            Haptics.notification(.success)
        case .iResigned:
            gameState.status = .resigned(playerColor)
            SoundManager.shared.playMove()
            Haptics.notification(.error)
        case .board, .aborted, .iFlagged, .opponentFlagged, .firstMoveExpired:
            break   // tekst kraja crta `OnlineGameView` (`resultText`)
        }
        // Istek vremena se na tabli ne vidi, pa se rezultat kaže izričito; prekinuta partija ne ulazi.
        switch result {
        case .iFlagged: archiveGame(loser: playerColor)
        case .opponentFlagged: archiveGame(loser: playerColor.opposite)
        case .aborted, .firstMoveExpired: break
        case .board, .drawAgreed, .opponentResigned, .iResigned: archiveIfFinished()
        }
        clearSave()
        updateEvaluation()
    }

    func generatePGN() -> String {
        var pgn = ""
        pgn += "[Event \"Chessko Game\"]\n"
        pgn += "[Site \"Chessko App\"]\n"
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        pgn += "[Date \"\(formatter.string(from: Date()))\"]\n"
        pgn += "[White \"\(gameMode == .localFriend ? "Player 1" : (playerColor == .white ? "Player" : (gameMode == .online ? "Friend" : opponent?.rawValue.capitalized ?? HumanOpponent.computerName)))\"]\n"
        pgn += "[Black \"\(gameMode == .localFriend ? "Player 2" : (playerColor == .black ? "Player" : (gameMode == .online ? "Friend" : opponent?.rawValue.capitalized ?? HumanOpponent.computerName)))\"]\n"

        let result: String
        switch gameState.status {
        case .checkmate(let loser), .resigned(let loser):
            result = loser == .white ? "0-1" : "1-0"
        case .draw:
            result = "1/2-1/2"
        default:
            result = "*"
        }
        pgn += "[Result \"\(result)\"]\n\n"

        for (index, notation) in gameState.moveNotations.enumerated() {
            if index % 2 == 0 {
                pgn += "\(index / 2 + 1). "
            }
            pgn += "\(MoveNotation.english(notation)) "
        }
        if !gameState.moveNotations.isEmpty {
            pgn += result
        }
        return pgn.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    func loadDebugPromotion() {
        gameGeneration += 1
        clearSave()
        history.removeAll()
        withAnimation {
            gameState = .debugPromotion()
            selectedPosition = nil
            legalMovesForSelected = []
            lastMove = nil
            isThinking = false
        }
    }
}
