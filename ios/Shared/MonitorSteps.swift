import Foundation

/// What a 5-minute mark did to Cat. A mark fired again (Screen Time restarts the marks when the limit changes) or one
/// that doesn't count today is none, so only a real hit gets a note.
nonisolated enum HitOutcome: Equatable {
    case none
    case hit(CatDay)
    case died(CatDay)
}

/// What the Monitor extension does when Screen Time calls it, apart from the lock itself
nonisolated enum MonitorSteps {
    /// A 5-minute mark passed in the picked apps: count it, and say whether it raised today's hits.
    /// On setup day only the setup schedule's marks count, and on other days only the day's. A mark that arrives
    /// before its minutes could have passed since the count started is from before, delivered late.
    static func onEvent(_ rawName: String, activity: String, ledger: Ledger, now: Date) -> HitOutcome {
        let counting = ledger.setupStart(on: now) == nil ? HitEvents.dayActivity : HitEvents.setupActivity
        guard activity == counting, let n = HitEvents.number(from: rawName),
              ledger.minutesCounted(now) >= n * CatDay.minutesPerHit else { return .none }
        let before = ledger.hits(on: now)
        let day = CatDay(hits: ledger.recordHit(n, at: now), limitMinutes: ledger.limitMinutes)
        guard day.hits > before else { return .none }
        return day.dead ? .died(day) : .hit(day)
    }

    /// The day's interval started, at midnight or whenever the marks restart mid-day (a changed limit). True keeps
    /// today's lock; false lifts one left from yesterday. The ledger starts each day at 0 by itself.
    static func onDayStart(ledger: Ledger, now: Date) -> Bool {
        ledger.day(on: now).dead
    }
}
