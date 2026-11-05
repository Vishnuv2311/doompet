import CoreText
import Testing
import UIKit
@testable import DoomPet

/// The look ships inside the app: Manrope at every weight the screens use, and a picture for every stage.
struct LookTests {
    @Test func manropeHasItsWeights() {
        Manrope.register()
        Manrope.register()  // a second call changes nothing
        for weight: CGFloat in [500, 600, 700, 800] {
            let font = Manrope.uiFont(size: 17, weight: weight)
            #expect(font.familyName.contains("Manrope"))
            let variation = CTFontCopyVariation(font) as? [NSNumber: NSNumber]
            #expect(variation?[NSNumber(value: 0x77676874)]?.doubleValue == Double(weight), "weight \(weight)")
        }
    }

    // Apple draws the block screen's button text with vibrancy, which washed #1C1C1E out to tan on orange in dark mode
    // (seen on the iPhone 12, 5 Nov)
    @Test func shieldButtonTextIsLightInDarkMode() {
        let dark = Palette.shieldButtonText.resolvedColor(with: UITraitCollection(userInterfaceStyle: .dark))
        let light = Palette.shieldButtonText.resolvedColor(with: UITraitCollection(userInterfaceStyle: .light))
        #expect(dark == Palette.rgb(0xFFFFFF))
        #expect(light == Palette.onAccent)
    }

    @Test func everyStagePictureLoads() {
        for hits in [0, 2, 4, 6, 8, 9] {
            let art = CatDay(hits: hits, limitMinutes: 45).art
            let image = UIImage(named: art, in: .main, with: nil)
            #expect(image != nil, "\(art)")
            #expect(image.map { $0.size.width * $0.scale } == 512, "\(art)")
            #expect(image.map { $0.size.height * $0.scale } == 512, "\(art)")
        }
    }
}
