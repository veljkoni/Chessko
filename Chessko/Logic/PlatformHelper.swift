import SwiftUI

extension Font {
    /// Mac verzija je Catalyst sa Mac izgledom (porodica uređaja 6), pa se zna već pri gradnji.
    #if targetEnvironment(macCatalyst)
    private static let isMac = true
    #else
    private static let isMac = false
    #endif

    /// Veličina zadata brojem (serif, telo lekcije), uvećana na Mac-u u istoj meri
    /// kao sistemski stilovi ispod.
    static func appSize(_ size: CGFloat) -> CGFloat {
        isMac ? (size * 1.18).rounded() : size
    }

    static func appFont(_ style: Font.TextStyle) -> Font {
        if isMac {
            switch style {
            case .caption2:
                return .system(size: 13)
            case .caption:
                return .system(size: 15)
            case .footnote:
                return .system(size: 16)
            case .subheadline:
                return .system(size: 18)
            case .callout:
                return .system(size: 19)
            case .body:
                return .system(size: 20)
            case .headline:
                return .system(size: 20, weight: .semibold)
            case .title3:
                return .system(size: 23)
            case .title2:
                return .system(size: 26)
            case .title:
                return .system(size: 32)
            case .largeTitle:
                return .system(size: 40)
            @unknown default:
                return .system(style)
            }
        } else {
            return .system(style)
        }
    }
}
