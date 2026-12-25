import Foundation

// MARK: - Koordinate na tabli
//
// Veličina prati polje, a boja kontrast: na svakom polju tamno ili belo, šta se bolje vidi.
// Do 2.8 su bile 9 pt u boji suprotnog polja (oko 3 : 1) i nisu se čitale ni na tabletu.
// Android: `logic/BoardCoordinateStyle.kt`, isti brojevi.

enum BoardCoordinateStyle {
    static func fontSize(squareSide: Double) -> Double {
        min(18, max(11, squareSide * 0.23))
    }

    /// Relativna osvetljenost po WCAG-u (linearne komponente). Ispod ove vrednosti
    /// belo ima veći kontrast od tamnog mastila.
    static func prefersWhite(luminance: Double) -> Bool { luminance < 0.191 }

    static func luminance(linearRed r: Double, green g: Double, blue b: Double) -> Double {
        0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    static let darkInk = "#0B1022"
}
