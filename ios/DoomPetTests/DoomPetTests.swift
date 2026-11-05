import Foundation
import Testing
@testable import DoomPet

/// The iPhone app ships under the Android app's name and package, with its Screen Time extensions inside.
struct DoomPetTests {
    @Test func bundleIdentifierIsTheAndroidPackage() {
        #expect(Bundle.main.bundleIdentifier == "dev.vishnuv.realitycheck")
    }

    @Test func displayNameIsDoomPet() {
        #expect(Bundle.main.object(forInfoDictionaryKey: "CFBundleDisplayName") as? String == "DoomPet")
    }

    /// Apple's Family Controls approval names the four Screen Time bundle IDs exactly, capitals included. The widgets
    /// need only the App Group.
    @Test func embedsTheScreenTimeExtensionsAndTheWidgets() throws {
        let app = Bundle.main.bundleURL
        let ids = try ["PlugIns", "Extensions"].flatMap { folder in
            try FileManager.default.contentsOfDirectory(at: app.appending(path: folder), includingPropertiesForKeys: nil)
        }
        .filter { $0.pathExtension == "appex" }
        .compactMap { Bundle(url: $0)?.bundleIdentifier }
        #expect(Set(ids) == [
            "dev.vishnuv.realitycheck.monitor",
            "dev.vishnuv.realitycheck.shield",
            "dev.vishnuv.realitycheck.shieldaction",
            "dev.vishnuv.realitycheck.report",
            "dev.vishnuv.realitycheck.widgets",
        ])
    }
}
