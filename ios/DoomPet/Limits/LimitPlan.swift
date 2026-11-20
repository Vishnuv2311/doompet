import DeviceActivity
import FamilyControls
import Foundation

/// The one limit in Screen Time's terms: a repeating whole-day schedule with an event at every 5-minute mark in the
/// picked apps, and on setup day a second schedule from the setup minute, whose marks are the ones that count
nonisolated enum LimitPlan {
    static let activity = DeviceActivityName(HitEvents.dayActivity)
    static let schedule = DeviceActivitySchedule(
        intervalStart: DateComponents(hour: 0, minute: 0), intervalEnd: DateComponents(hour: 23, minute: 59), repeats: true)
    static let setupActivity = DeviceActivityName(HitEvents.setupActivity)
    /// Screen Time refuses a shorter interval
    static let shortestInterval: TimeInterval = 15 * 60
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

    /// Setup day's schedule: once, from the setup minute to the day's end. Its marks count use since setup, because
    /// past activity means the interval's. Nil when the day ends too soon for Screen Time; that day's rest is free.
    static func setupSchedule(from start: Date, calendar: Calendar) -> DeviceActivitySchedule? {
        let parts: Set<Calendar.Component> = [.year, .month, .day, .hour, .minute]
        var end = calendar.dateComponents(parts, from: start)
        end.hour = 23
        end.minute = 59
        guard let endDate = calendar.date(from: end), endDate.timeIntervalSince(start) >= shortestInterval else { return nil }
        return DeviceActivitySchedule(intervalStart: calendar.dateComponents(parts, from: start), intervalEnd: end,
                                      repeats: false)
    }

    static func stepped(_ minutes: Int, by delta: Int) -> Int {
        min(max(minutes + delta, self.minutes.lowerBound), self.minutes.upperBound)
    }

    /// The picked apps stay shut while Cat is dead today
    static func lockWanted(picks: Int, hits: Int, limitMinutes: Int) -> Bool {
        picks > 0 && CatDay(hits: hits, limitMinutes: limitMinutes).dead
    }

    /// Setup's Continue needs an app; an edit may clear every pick, which stops the marks and lifts the lock
    static func savable(picks: Int, inSetup: Bool) -> Bool {
        picks > 0 || !inSetup
    }
}
