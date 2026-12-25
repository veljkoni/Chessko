import Foundation

// MARK: - Sadržaj lekcije
//
// Lekcije od Faze 3 žive u `Chessko/Content/lessons/<id>.<lang>.json`, ne u
// Swift kodu. Nova lekcija = nov JSON. Ovaj fajl je JEDINO mesto koje zna
// kako sadržaj izgleda; `LessonRenderer` ga crta, `LessonRepository` učitava.
//
// Namerno NEMA `default` grane pri dekodiranju tipa bloka: nepoznat tip mora
// da baci grešku. Tiho preskakanje bi dalo lekciju sa rupom koju niko ne vidi.

struct LessonDocument: Codable, Equatable {
    let id: String
    let language: String
    let title: String
    let subtitle: String
    let icon: String
    let blocks: [LessonBlock]
}

enum BoxStyle: String, Codable, Equatable {
    case rule      // žuta „zlatno pravilo" kutija
    case warning   // crvena kutija (greške, šah-mat)
    case info      // kutija u akcentu lekcije
}

struct BulletItem: Codable, Equatable {
    let icon: String
    let title: String
    let text: String
    /// `nil` znaci akcent lekcije, sto je slucaj za vecinu stavki. Postoji jer
    /// tri stavke ("Tipicne greske" u lekciji o otvaranjima) NISU u akcentu
    /// nego crvene; bez ovog polja bi verno prenosenje tiho izgubilo tu
    /// razliku, a renderer bi morao da njuska imena ikona.
    let style: BoxStyle?
}

struct PieceValueRow: Codable, Equatable {
    let piece: String   // "pawn" | "knight" | "bishop" | "rook" | "queen" | "king"
    let name: String
    /// String, ne Int, jer Kralj u tabeli nosi "∞". Sa `Int`-om bi morala
    /// sentinel vrednost (0) koju renderer posebno hvata — a zaboravljena
    /// provera bi ispisala "0 bodova" za Kralja.
    let value: String
    /// Gotova labela ("1 bod", "3 points"). Kad je `nil`, renderer je sklapa iz
    /// `value` po SRPSKOJ mnozini i trazi kljuc u katalogu — a kljucevi postoje
    /// samo za 1/3/5/9/∞. Lekcija sa vrednoscu "2" bi tako na svih 8 jezika
    /// pokazala srpsko "2 boda". Nove lekcije zato zadaju `valueLabel`.
    let valueLabel: String?
}

enum ExerciseKind: String, Codable, Equatable {
    /// Protivnik igra po unapred zapisanoj UCI liniji (otvaranja, „mat u N").
    case scripted
    /// Protivnik je motor na lakoj težini (elementarni matovi).
    case vsEngine
}

struct ExerciseSpec: Codable, Equatable {
    let kind: ExerciseKind
    let title: String
    let hint: String
    let icon: String
    /// Samo za `.scripted`. Svi potezi, naizmenično beli/crni.
    let uciMoves: [String]?
    /// `nil` kod `.scripted` znači standardnu početnu poziciju.
    /// Kod `.vsEngine` je obavezan.
    let startFEN: String?
    let solvedMessage: String?
    let wrongMessage: String?
    let playingPrompt: String?
    /// Ako je zadat, kartica dobija bedž „Mat u N".
    let mateIn: Int?
}

enum LessonBlock: Codable, Equatable {
    case heading(text: String, icon: String)
    case paragraph(text: String)
    case bullets(items: [BulletItem])
    case box(style: BoxStyle, icon: String, title: String, text: String)
    case quote(text: String, author: String)
    case pieceRow(piece: String, name: String, count: String)
    case numberedRule(number: Int, title: String, text: String)
    case pieceValueTable(rows: [PieceValueRow])
    case board(fen: String, caption: String, interactive: Bool)
    case explorer
    case exercise(ExerciseSpec)
    /// Vodoravna linija. Eksplicitan blok, a NE nesto sto renderer zakljucuje
    /// iz susedstva: od 21 linije u izvoru 16 stoji ispred naslova, 5 razdvaja
    /// unose u listi figura (ispred `pieceRow`, ne naslova), a 5 naslova nema
    /// liniju ispred sebe — nijedno pravilo „linija pre naslova" to ne pogadja.
    case divider

    private enum CodingKeys: String, CodingKey {
        case type, text, icon, items, style, title, author, piece, name, count
        case number, rows, fen, caption, interactive
        case kind, hint, uciMoves, startFEN, solvedMessage, wrongMessage
        case playingPrompt, mateIn
    }

    init(from decoder: any Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let type = try c.decode(String.self, forKey: .type)

        switch type {
        case "heading":
            self = .heading(text: try c.decode(String.self, forKey: .text),
                            icon: try c.decode(String.self, forKey: .icon))
        case "paragraph":
            self = .paragraph(text: try c.decode(String.self, forKey: .text))
        case "bullets":
            self = .bullets(items: try c.decode([BulletItem].self, forKey: .items))
        case "box":
            self = .box(style: try c.decode(BoxStyle.self, forKey: .style),
                        icon: try c.decode(String.self, forKey: .icon),
                        title: try c.decode(String.self, forKey: .title),
                        text: try c.decode(String.self, forKey: .text))
        case "quote":
            self = .quote(text: try c.decode(String.self, forKey: .text),
                          author: try c.decode(String.self, forKey: .author))
        case "pieceRow":
            self = .pieceRow(piece: try c.decode(String.self, forKey: .piece),
                             name: try c.decode(String.self, forKey: .name),
                             count: try c.decode(String.self, forKey: .count))
        case "numberedRule":
            self = .numberedRule(number: try c.decode(Int.self, forKey: .number),
                                 title: try c.decode(String.self, forKey: .title),
                                 text: try c.decode(String.self, forKey: .text))
        case "pieceValueTable":
            self = .pieceValueTable(rows: try c.decode([PieceValueRow].self, forKey: .rows))
        case "board":
            self = .board(fen: try c.decode(String.self, forKey: .fen),
                          caption: try c.decode(String.self, forKey: .caption),
                          interactive: try c.decode(Bool.self, forKey: .interactive))
        case "explorer":
            self = .explorer
        case "divider":
            self = .divider
        case "exercise":
            self = .exercise(ExerciseSpec(
                kind:          try c.decode(ExerciseKind.self, forKey: .kind),
                title:         try c.decode(String.self, forKey: .title),
                hint:          try c.decode(String.self, forKey: .hint),
                icon:          try c.decode(String.self, forKey: .icon),
                uciMoves:      try c.decodeIfPresent([String].self, forKey: .uciMoves),
                startFEN:      try c.decodeIfPresent(String.self, forKey: .startFEN),
                solvedMessage: try c.decodeIfPresent(String.self, forKey: .solvedMessage),
                wrongMessage:  try c.decodeIfPresent(String.self, forKey: .wrongMessage),
                playingPrompt: try c.decodeIfPresent(String.self, forKey: .playingPrompt),
                mateIn:        try c.decodeIfPresent(Int.self, forKey: .mateIn)))
        default:
            throw DecodingError.dataCorruptedError(
                forKey: .type, in: c,
                debugDescription: "Nepoznat tip bloka '\(type)'. Dodaj ga u LessonBlock ili ispravi JSON.")
        }
    }

    func encode(to encoder: any Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        switch self {
        case .heading(let text, let icon):
            try c.encode("heading", forKey: .type)
            try c.encode(text, forKey: .text); try c.encode(icon, forKey: .icon)
        case .paragraph(let text):
            try c.encode("paragraph", forKey: .type); try c.encode(text, forKey: .text)
        case .bullets(let items):
            try c.encode("bullets", forKey: .type); try c.encode(items, forKey: .items)
        case .box(let style, let icon, let title, let text):
            try c.encode("box", forKey: .type); try c.encode(style, forKey: .style)
            try c.encode(icon, forKey: .icon); try c.encode(title, forKey: .title)
            try c.encode(text, forKey: .text)
        case .quote(let text, let author):
            try c.encode("quote", forKey: .type); try c.encode(text, forKey: .text)
            try c.encode(author, forKey: .author)
        case .pieceRow(let piece, let name, let count):
            try c.encode("pieceRow", forKey: .type); try c.encode(piece, forKey: .piece)
            try c.encode(name, forKey: .name); try c.encode(count, forKey: .count)
        case .numberedRule(let number, let title, let text):
            try c.encode("numberedRule", forKey: .type); try c.encode(number, forKey: .number)
            try c.encode(title, forKey: .title); try c.encode(text, forKey: .text)
        case .pieceValueTable(let rows):
            try c.encode("pieceValueTable", forKey: .type); try c.encode(rows, forKey: .rows)
        case .board(let fen, let caption, let interactive):
            try c.encode("board", forKey: .type); try c.encode(fen, forKey: .fen)
            try c.encode(caption, forKey: .caption); try c.encode(interactive, forKey: .interactive)
        case .explorer:
            try c.encode("explorer", forKey: .type)
        case .divider:
            try c.encode("divider", forKey: .type)
        case .exercise(let spec):
            try c.encode("exercise", forKey: .type)
            try c.encode(spec.kind, forKey: .kind); try c.encode(spec.title, forKey: .title)
            try c.encode(spec.hint, forKey: .hint); try c.encode(spec.icon, forKey: .icon)
            try c.encodeIfPresent(spec.uciMoves, forKey: .uciMoves)
            try c.encodeIfPresent(spec.startFEN, forKey: .startFEN)
            try c.encodeIfPresent(spec.solvedMessage, forKey: .solvedMessage)
            try c.encodeIfPresent(spec.wrongMessage, forKey: .wrongMessage)
            try c.encodeIfPresent(spec.playingPrompt, forKey: .playingPrompt)
            try c.encodeIfPresent(spec.mateIn, forKey: .mateIn)
        }
    }
}

// MARK: - Lekcijski simboli i oznake (dizajnerski pregled, spec § 9)
//
// Foundation-only, da ih pokrije `swift test`. Android ima iste odluke u
// `ui/LessonRenderer.kt` (`SYMBOL_TO_GLYPH`, `pieceCountLabel`) i `LearnView.LBox`.

/// Kako se crta `icon` iz JSON-a: SF simbol ili tekstualni glif.
enum LessonSymbol: Equatable {
    case sf(String)
    /// Unicode figura uz U+FE0E (tekstualna prezentacija — prima boju).
    case glyph(String)

    /// Spec § 9: 👑 → ♔, 🏰 → ♖, 🐴 → ♘, 📐 → ♗ (uvek uz U+FE0E), viljuška →
    /// `arrow.triangle.branch`, jedno polje → `square.fill`. iOS je do sada te
    /// SF simbole crtao doslovno (kruna, pravougaonik, džojstik, romb, viljuška
    /// za štimovanje, kvadrat sa tačkom) — Android ih je nosio kao emoji; posle
    /// ovoga obe platforme crtaju isti glif.
    ///
    /// Posledica, svesno prihvaćena: `crown.fill` je polisemičan (Dama, Kralj ili
    /// ništa od toga — CLAUDE.md „Lekcijski glifovi"); spec ga mapira na ♔, pa
    /// se i na mestima gde lekcija govori o Dami crta Kralj.
    ///
    /// `checkmark.seal.fill` (naslovi „Elementarni matovi" i „Zlatna pravila
    /// otvaranja") → `rosette`: kvačica je izgledala kao status „završeno".
    static func resolve(_ name: String) -> LessonSymbol {
        switch name {
        case "crown.fill":              return .glyph("\u{2654}\u{FE0E}")
        case "rectangle.portrait.fill": return .glyph("\u{2656}\u{FE0E}")
        case "l.joystick.fill":         return .glyph("\u{2658}\u{FE0E}")
        case "rhombus.fill":            return .glyph("\u{2657}\u{FE0E}")
        case "tuningfork":              return .sf("arrow.triangle.branch")
        case "dot.square.fill":         return .sf("square.fill")
        case "checkmark.seal.fill":     return .sf("rosette")
        default:                        return .sf(name)
        }
    }
}

enum LessonLabels {
    /// „× 2" iz `pieceRow.count` → 2 (prikazuje se kao „2 po strani", spec § 9).
    /// Sve što nije oblik „× N" (slova figura u lekciji o notaciji) daje `nil`
    /// i prikazuje se nepromenjeno.
    static func perSideCount(_ count: String) -> Int? {
        let t = count.trimmingCharacters(in: .whitespaces)
        guard t.hasPrefix("×") else { return nil }
        return Int(t.dropFirst().trimmingCharacters(in: .whitespaces))
    }

    /// Uslovi razdvojeni sa „ · " (kutija „Uslovi za rokadu") se crtaju kao lista
    /// sa tačkama (spec § 9). Jedan element = običan tekst.
    static func boxItems(_ text: String) -> [String] {
        text.components(separatedBy: " · ").map { $0.trimmingCharacters(in: .whitespaces) }
    }

    /// Poruka vežbe bez „✓" ili emoji-ja na kraju (i razmaka ispred) — za mesto gde
    /// uz nju već stoji ikona statusa. Poruka od samih znakova ostaje kakva jeste.
    /// Android ekvivalent: `withoutTrailingMark` u `models/LessonContent.kt`.
    static func withoutTrailingMark(_ text: String) -> String {
        var scalars = text.unicodeScalars
        while let last = scalars.last, isTrailingMark(last.value) || last.properties.isWhitespace {
            scalars.removeLast()
        }
        return scalars.isEmpty ? text : String(scalars)
    }

    /// Znakovi i simboli, emoji, i ono što ih sastavlja (FE0F, ZWJ).
    private static func isTrailingMark(_ v: UInt32) -> Bool {
        (0x2600...0x27BF).contains(v) || (0x2B00...0x2BFF).contains(v)
            || (0x1F000...0x1FAFF).contains(v) || v == 0xFE0F || v == 0x200D
    }
}
