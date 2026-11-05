import CoreText
import SwiftUI
import UIKit

/// The app's typeface, bundled as one variable font (OFL, licence next to it). Every process that draws DoomPet's
/// own text registers it: the app and the Report extension.
nonisolated enum Manrope {
    static let family = "Manrope"
    private static let weightAxis = 0x77676874  // 'wght'

    private static let registered: Void = {
        guard let url = Bundle.main.url(forResource: "Manrope", withExtension: "ttf") else { return }
        CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
    }()

    static func register() { _ = registered }

    /// weight is the font's own wght value (Manrope runs 200 to 800); tabular gives figures of equal width
    static func uiFont(size: CGFloat, weight: CGFloat, tabular: Bool = false) -> UIFont {
        register()
        var attributes: [UIFontDescriptor.AttributeName: Any] = [
            .family: family,
            UIFontDescriptor.AttributeName(rawValue: kCTFontVariationAttribute as String): [weightAxis: min(max(weight, 200), 800)],
        ]
        if tabular {
            attributes[.featureSettings] = [[UIFontDescriptor.FeatureKey.type: kNumberSpacingType,
                                             UIFontDescriptor.FeatureKey.selector: kMonospacedNumbersSelector]]
        }
        return UIFont(descriptor: UIFontDescriptor(fontAttributes: attributes), size: size)
    }
}

extension Font {
    /// Manrope that grows with Dynamic Type like the given text style
    static func manrope(_ size: CGFloat, _ weight: CGFloat, relativeTo style: Font.TextStyle = .body) -> Font {
        let font = UIFontMetrics(forTextStyle: style.uiTextStyle).scaledFont(for: Manrope.uiFont(size: size, weight: weight))
        return Font(font as CTFont)
    }
}

extension Font.TextStyle {
    nonisolated var uiTextStyle: UIFont.TextStyle {
        switch self {
        case .largeTitle: .largeTitle
        case .title: .title1
        case .title2: .title2
        case .title3: .title3
        case .headline: .headline
        case .subheadline: .subheadline
        case .callout: .callout
        case .footnote: .footnote
        case .caption: .caption1
        case .caption2: .caption2
        default: .body
        }
    }
}
