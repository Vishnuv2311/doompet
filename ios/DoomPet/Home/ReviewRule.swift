import Foundation

/// When to ask for an App Store review: the happy moment is Home with Cat alive after a day Cat survived.
/// Mirrors Android's reviewDue (ui/onboarding/ReviewRule.kt): from day 4 after setup, at most 3 asks ever,
/// 30 days apart. Apple also caps the prompt at 3 a year and may show nothing.
nonisolated enum ReviewRule {
    static let afterDays = 3
    static let gapDays = 30
    static let maxAsks = 3

    static func due(setupAt: Date?, now: Date, lastDeadDay: String?, catAlive: Bool, asks: Int, lastAsked: Date?,
                    calendar: Calendar) -> Bool {
        guard catAlive, asks < maxAsks, let setupAt else { return false }
        let today = calendar.startOfDay(for: now)
        guard let fourthDay = calendar.date(byAdding: .day, value: afterDays, to: calendar.startOfDay(for: setupAt)),
              today >= fourthDay else { return false }
        if let lastAsked, let next = calendar.date(byAdding: .day, value: gapDays, to: calendar.startOfDay(for: lastAsked)),
           today < next { return false }
        guard let yesterday = calendar.date(byAdding: .day, value: -1, to: today) else { return false }
        return lastDeadDay != Ledger.dayKey(yesterday, calendar: calendar)
    }
}

/// How often the review was asked for, and when last, and when Cat last said its good morning (GoodMorning):
/// the app's own defaults, since no extension asks
nonisolated struct ReviewAsks {
    static var standard: ReviewAsks { ReviewAsks(defaults: .standard) }

    private let defaults: UserDefaults

    init(defaults: UserDefaults) {
        self.defaults = defaults
    }

    var count: Int { defaults.integer(forKey: Key.count) }

    var last: Date? { defaults.object(forKey: Key.last) as? Date }

    func record(_ now: Date) {
        defaults.set(count + 1, forKey: Key.count)
        defaults.set(now, forKey: Key.last)
    }

    var greeted: Date? { defaults.object(forKey: Key.greeted) as? Date }

    func greet(_ now: Date) {
        defaults.set(now, forKey: Key.greeted)
    }

    private enum Key {
        static let count = "reviewAsks"
        static let last = "reviewLastAsked"
        static let greeted = "goodMorningShown"
    }
}
