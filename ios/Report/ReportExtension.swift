import DeviceActivity
import ExtensionKit
import SwiftUI

// Draws Screen Time minutes inside DoomPet's own screens. The numbers can't leave this extension.
@main
struct ReportExtension: DeviceActivityReportExtension {
    init() {
        Manrope.register()
    }

    var body: some DeviceActivityReportScene {
        TotalActivityReport { minutes in
            TotalActivityView(minutes: minutes)
        }
    }
}
