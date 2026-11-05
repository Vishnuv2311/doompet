import DeviceActivity
import Foundation
import SwiftUI

extension DeviceActivityReport.Context {
    /// Today's minutes in the picked apps: Home asks for it, the Report extension draws it
    nonisolated static let totalActivity = Self("Total Activity")
}

/// Whole minutes, as Home shows them. The number exists only inside the Report extension.
nonisolated enum ReportMinutes {
    static func minutes(seconds: TimeInterval) -> Int {
        max(Int(seconds / 60), 0)
    }

    /// The picked apps' and websites' own times. A segment's total is all screen-on time, picked or not.
    static func minutes(of durations: [TimeInterval]) -> Int {
        minutes(seconds: durations.reduce(0, +))
    }
}
