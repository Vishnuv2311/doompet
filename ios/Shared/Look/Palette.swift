import SwiftUI
import UIKit

/// Night stage (dark) and Day stage (light) colours, the same values as Android's; the shield and the Report
/// extension use them too, so they live here as UIColors with a SwiftUI twin each.
nonisolated enum Palette {
    static let bg = dynamic(dark: rgb(0x0E0E0F), light: rgb(0xFFFFFF))
    static let t1 = dynamic(dark: rgb(0xF2F2F3), light: rgb(0x1C1C1E))
    static let t2 = dynamic(dark: rgb(0x8E8E93), light: rgb(0x6E6E73))
    static let card = dynamic(dark: rgb(0x1B1B1D), light: rgb(0xF5F5F6))
    static let raised = dynamic(dark: rgb(0x2A2A2D), light: rgb(0xFFFFFF))
    static let sheet = dynamic(dark: rgb(0x1C1C1E), light: rgb(0xFFFFFF))
    static let glass = dynamic(dark: rgb(0xFFFFFF, 0.10), light: rgb(0x1C1C1E, 0.06))
    static let glassLine = dynamic(dark: rgb(0xFFFFFF, 0.14), light: rgb(0x1C1C1E, 0.10))
    static let line = dynamic(dark: rgb(0x2C2C2F), light: rgb(0xE6E6E9))
    static let danger = dynamic(dark: rgb(0xFF6B6B), light: rgb(0xD64545))
    static let track = dynamic(dark: rgb(0x2C2C2F), light: rgb(0xE6E6E9))
    static let selBg = dynamic(dark: rgb(0xF2F2F3), light: rgb(0x1C1C1E))
    static let selT = dynamic(dark: rgb(0x1C1C1E), light: rgb(0xFFFFFF))
    static let accent = rgb(0xFE7A02)
    static let onAccent = rgb(0x1C1C1E)
    /// Apple draws the block screen's button text with vibrancy, which washes dark text out on orange in dark mode
    static let shieldButtonText = dynamic(dark: rgb(0xFFFFFF), light: onAccent)

    static func rgb(_ hex: Int, _ alpha: CGFloat = 1) -> UIColor {
        UIColor(red: CGFloat(hex >> 16 & 0xFF) / 255, green: CGFloat(hex >> 8 & 0xFF) / 255,
                blue: CGFloat(hex & 0xFF) / 255, alpha: alpha)
    }

    static func dynamic(dark: UIColor, light: UIColor) -> UIColor {
        UIColor { $0.userInterfaceStyle == .dark ? dark : light }
    }
}

extension ShapeStyle where Self == Color {
    static var bg: Color { Color(uiColor: Palette.bg) }
    static var t1: Color { Color(uiColor: Palette.t1) }
    static var t2: Color { Color(uiColor: Palette.t2) }
    static var card: Color { Color(uiColor: Palette.card) }
    static var raised: Color { Color(uiColor: Palette.raised) }
    static var sheet: Color { Color(uiColor: Palette.sheet) }
    static var glass: Color { Color(uiColor: Palette.glass) }
    static var glassLine: Color { Color(uiColor: Palette.glassLine) }
    static var line: Color { Color(uiColor: Palette.line) }
    static var danger: Color { Color(uiColor: Palette.danger) }
    static var track: Color { Color(uiColor: Palette.track) }
    static var selBg: Color { Color(uiColor: Palette.selBg) }
    static var selT: Color { Color(uiColor: Palette.selT) }
    // .accent itself is the app's AccentColor asset, the same orange
    static var onAccent: Color { Color(uiColor: Palette.onAccent) }
}

/// The Night stage type scale: size, weight, line height and tracking from the design, in Manrope
struct TextStyle: ViewModifier {
    let size: CGFloat
    let weight: CGFloat
    let lineHeight: CGFloat
    var tracking: CGFloat = 0
    var color: Color = .t1
    var relativeTo: Font.TextStyle = .body
    var tabular = false

    @Environment(\.dynamicTypeSize) private var typeSize

    func body(content: Content) -> some View {
        let traits = UITraitCollection(preferredContentSizeCategory: UIContentSizeCategory(typeSize))
        let scale = UIFontMetrics(forTextStyle: relativeTo.uiTextStyle).scaledValue(for: 1, compatibleWith: traits)
        let font = Manrope.uiFont(size: size * scale, weight: weight, tabular: tabular)
        content
            .font(Font(font as CTFont))
            .tracking(tracking)
            .lineHeight(.exact(points: lineHeight * scale))
            .foregroundStyle(color)
    }
}

extension View {
    /// The big number: 96, 800, tabular
    func tNum(_ size: CGFloat = 96) -> some View {
        modifier(TextStyle(size: size, weight: 800, lineHeight: size, tracking: -3 * size / 96, relativeTo: .largeTitle,
                           tabular: true))
    }
    func tBig() -> some View { modifier(TextStyle(size: 34, weight: 800, lineHeight: 40, tracking: -0.6, relativeTo: .largeTitle)) }
    func tH1() -> some View { modifier(TextStyle(size: 28, weight: 800, lineHeight: 34, tracking: -0.4, relativeTo: .title)) }
    func tH2() -> some View { modifier(TextStyle(size: 22, weight: 800, lineHeight: 28, tracking: -0.2, relativeTo: .title2)) }
    func tH3(_ size: CGFloat = 17) -> some View {
        modifier(TextStyle(size: size, weight: 700, lineHeight: size + 5, relativeTo: .headline))
    }
    func tBody(_ color: Color = .t2) -> some View {
        modifier(TextStyle(size: 15, weight: 500, lineHeight: 22, color: color, relativeTo: .body))
    }
    func tSm(_ color: Color = .t2) -> some View {
        modifier(TextStyle(size: 13, weight: 600, lineHeight: 18, color: color, relativeTo: .footnote))
    }
    func tXs() -> some View {
        modifier(TextStyle(size: 12, weight: 700, lineHeight: 16, tracking: 0.3, color: .t2, relativeTo: .caption))
    }
}
