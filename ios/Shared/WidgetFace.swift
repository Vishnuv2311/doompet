import Foundation

/// What Cat's widgets show. They read the ledger at each entry's date, so the midnight entry shows the new day without
/// anything waking up.
nonisolated enum WidgetFace: Equatable {
    /// Setup isn't done, or nothing is picked
    case watchingNothing
    case alive(CatDay, minutes: Int, limit: Int)
    case dead(CatDay, limit: Int)

    static func make(picks: Int, onboarded: Bool, day: CatDay, limitMinutes: Int) -> WidgetFace {
        guard onboarded, picks > 0 else { return .watchingNothing }
        if day.dead { return .dead(day, limit: limitMinutes) }
        return .alive(day, minutes: day.hits * CatDay.minutesPerHit, limit: limitMinutes)
    }

    static func make(ledger: Ledger, at date: Date) -> WidgetFace {
        make(picks: ledger.selection.pickedCount, onboarded: ledger.onboarded, day: ledger.day(on: date),
             limitMinutes: ledger.limitMinutes)
    }

    /// Now, and the next midnight, when Cat comes back
    static func dates(after now: Date, calendar: Calendar) -> [Date] {
        [now, calendar.startOfDay(for: calendar.date(byAdding: .day, value: 1, to: now)!)]
    }
}

/// The widgets' kinds, which the app also needs for its "I added it" check
nonisolated enum WidgetKinds {
    static let home = "doompet.cat"
    static let lock = "doompet.cat.lock"
    static let all = [home, lock]
}
