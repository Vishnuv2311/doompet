import DeviceActivity
import SwiftUI
import Testing
@testable import DoomPet

/// Home's big number comes from the Report extension: whole minutes of today's use in the picked apps.
struct ReportMinutesTests {
    @Test func minutesFloor() {
        #expect([0, 59, 60, 1799, -5].map { ReportMinutes.minutes(seconds: $0) } == [0, 0, 1, 29, 0])
    }

    /// The picked apps' and sites' own times, not the segment's total, which is all screen-on time
    @Test func minutesSumTheAppsAndSites() {
        #expect(ReportMinutes.minutes(of: [600, 300, 59.5]) == 15)
        #expect(ReportMinutes.minutes(of: []) == 0)
    }

    @Test func contextName() {
        #expect(DeviceActivityReport.Context.totalActivity.rawValue == "Total Activity")
    }
}
