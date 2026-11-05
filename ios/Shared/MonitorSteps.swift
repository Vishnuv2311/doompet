import Foundation

/// What the Monitor extension does when Screen Time calls it, apart from the lock itself
nonisolated enum MonitorSteps {
    /// A 5-minute mark passed in the picked apps: count it. True when Cat is dead today and the apps lock.
    /// On setup day only the setup schedule's marks count, and on other days only the day's. A mark that arrives
    /// before its minutes could have passed since the count started is from before, delivered late.
    static func onEvent(_ rawName: String, activity: String, ledger: Ledger, now: Date) -> Bool {
        let counting = ledger.setupStart(on: now) == nil ? HitEvents.dayActivity : HitEvents.setupActivity
        guard activity == counting, let n = HitEvents.number(from: rawName),
              ledger.minutesCounted(now) >= n * CatDay.minutesPerHit else { return false }
        return CatDay(hits: ledger.recordHit(n, at: now), limitMinutes: ledger.limitMinutes).dead
    }

    /// The day's interval started, at midnight or whenever the marks restart mid-day (a changed limit). True keeps
    /// today's lock; false lifts one left from yesterday. The ledger starts each day at 0 by itself.
    static func onDayStart(ledger: Ledger, now: Date) -> Bool {
        ledger.day(on: now).dead
    }
}
