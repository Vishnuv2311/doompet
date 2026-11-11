import Foundation

/// Cat's "Made it through yesterday.": the first Home of a day after a day Cat survived, while Cat is alive
/// (owner's pick B, 2026-11-11). Mirrors Android's goodMorningDue (ui/home/GoodMorning.kt). It is Home's mark of a
/// good day and shows with or without a review ask after it. It never asks anything: a question before the
/// store's review prompt is what the stores forbid.
nonisolated enum GoodMorning {
    static func due(setupAt: Date?, now: Date, lastDeadDay: String?, catAlive: Bool, lastShown: Date?,
                    calendar: Calendar) -> Bool {
        guard catAlive, let setupAt else { return false }
        let today = calendar.startOfDay(for: now)
        // Setup day has no yesterday to have made it through
        guard calendar.startOfDay(for: setupAt) < today else { return false }
        if let lastShown, calendar.startOfDay(for: lastShown) >= today { return false }
        guard let yesterday = calendar.date(byAdding: .day, value: -1, to: today) else { return false }
        return lastDeadDay != Ledger.dayKey(yesterday, calendar: calendar)
    }
}
