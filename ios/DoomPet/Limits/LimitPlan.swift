import DeviceActivity
import FamilyControls
import Foundation

/// The one limit in Screen Time's terms: a repeating whole-day schedule with an event at every 5-minute mark in the
/// picked apps
nonisolated enum LimitPlan {
    static let activity = DeviceActivityName("doompet.day")
    static let schedule = DeviceActivitySchedule(
        intervalStart: DateComponents(hour: 0, minute: 0), intervalEnd: DateComponents(hour: 23, minute: 59), repeats: true)
    static let minutes = 5...240
    static let chips = [15, 30, 45, 60, 90]

    // The marks count the day's use from midnight (includesPastActivity), so restarting them mid-day, as a changed
    // limit does, fires the passed ones again at once; the ledger keeps the highest, so nothing counts twice
    static func events(_ selection: FamilyActivitySelection, minutes: Int) -> [DeviceActivityEvent.Name: DeviceActivityEvent] {
        let marks = HitEvents.marks(limitMinutes: minutes).enumerated().map { index, mark in
            (DeviceActivityEvent.Name(HitEvents.name(index + 1)),
             DeviceActivityEvent(applications: selection.applicationTokens, categories: selection.categoryTokens,
                                 webDomains: selection.webDomainTokens,
                                 threshold: DateComponents(hour: mark / 60, minute: mark % 60), includesPastActivity: true))
        }
        return Dictionary(uniqueKeysWithValues: marks)
    }

    static func stepped(_ minutes: Int, by delta: Int) -> Int {
        min(max(minutes + delta, self.minutes.lowerBound), self.minutes.upperBound)
    }

    /// The picked apps stay shut while Cat is dead today
    static func lockWanted(picks: Int, hits: Int, limitMinutes: Int) -> Bool {
        picks > 0 && CatDay(hits: hits, limitMinutes: limitMinutes).dead
    }
}
