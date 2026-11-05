import SwiftUI

@main
struct DoomPetApp: App {
    init() {
        Manrope.register()
    }

    var body: some Scene {
        WindowGroup {
            RootView()
        }
    }
}
