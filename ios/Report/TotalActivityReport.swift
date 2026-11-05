import DeviceActivity
import ExtensionKit
import SwiftUI

// Today's use in the picked apps and websites, in whole minutes. The filter narrows each segment's categories to the
// picks; the segment's own total would be all screen-on time.
nonisolated struct TotalActivityReport: DeviceActivityReportScene {
    let context: DeviceActivityReport.Context = .totalActivity
    let content: (Int) -> TotalActivityView

    func makeConfiguration(representing data: DeviceActivityResults<DeviceActivityData>) async -> Int {
        var durations: [TimeInterval] = []
        for await device in data {
            for await segment in device.activitySegments {
                for await category in segment.categories {
                    for await app in category.applications { durations.append(app.totalActivityDuration) }
                    for await site in category.webDomains { durations.append(site.totalActivityDuration) }
                }
            }
        }
        return ReportMinutes.minutes(of: durations)
    }
}
