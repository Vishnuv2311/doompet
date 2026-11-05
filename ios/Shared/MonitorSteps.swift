import Foundation

/// What the Monitor extension does when Screen Time calls it, apart from the lock itself
nonisolated enum MonitorSteps {
    /// A 5-minute mark passed in the picked apps: count it. True when Cat is dead today and the apps lock.
    /// A mark that arrives before its minutes could have passed since midnight is yesterday's, delivered late.
    static func onEvent(_ rawName: String, ledger: Ledger, now: Date) -> Bool {
        guard let n = HitEvents.number(from: rawName),
              ledger.minutesIntoDay(now) >= n * CatDay.minutesPerHit else { return false }
        return CatDay(hits: ledger.recordHit(n, at: now), limitMinutes: ledger.limitMinutes).dead
    }

    /// The day's interval started, at midnight or whenever the marks restart mid-day (a changed limit). True keeps
    /// today's lock; false lifts one left from yesterday. The ledger starts each day at 0 by itself.
    static func onDayStart(ledger: Ledger, now: Date) -> Bool {
        ledger.day(on: now).dead
    }
}
