import FamilyControls
import Foundation

/// What DoomPet, its Screen Time extensions and the shield share, in the App Group's defaults: the picks,
/// the minutes a day and today's hits. Nothing here leaves the phone.
nonisolated struct Ledger {
    static let appGroup = "group.dev.vishnuv.realitycheck"
    static let defaultMinutes = 45

    static var shared: Ledger { Ledger(defaults: UserDefaults(suiteName: appGroup)!, calendar: .current) }

    private let defaults: UserDefaults
    private let calendar: Calendar

    init(defaults: UserDefaults, calendar: Calendar) {
        self.defaults = defaults
        self.calendar = calendar
    }

    /// Empty when nothing was picked or the saved picks can't be read
    var selection: FamilyActivitySelection {
        get {
            guard let data = defaults.data(forKey: Key.selection),
                  let selection = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data) else {
                return FamilyActivitySelection()
            }
            return selection
        }
        nonmutating set { defaults.set(try? JSONEncoder().encode(newValue), forKey: Key.selection) }
    }

    var limitMinutes: Int {
        get { defaults.object(forKey: Key.limitMinutes) as? Int ?? Self.defaultMinutes }
        nonmutating set { defaults.set(newValue, forKey: Key.limitMinutes) }
    }

    var onboarded: Bool {
        get { defaults.bool(forKey: Key.onboarded) }
        nonmutating set { defaults.set(newValue, forKey: Key.onboarded) }
    }

    /// Hits recorded on now's day; a count left from an earlier day reads as 0
    func hits(on now: Date) -> Int {
        defaults.string(forKey: Key.hitsDay) == Self.dayKey(now, calendar: calendar) ? defaults.integer(forKey: Key.hits) : 0
    }

    /// Keeps the highest mark reached today, because restarting the events fires the marks already passed again
    @discardableResult
    func recordHit(_ n: Int, at now: Date) -> Int {
        let hits = max(hits(on: now), n)
        defaults.set(Self.dayKey(now, calendar: calendar), forKey: Key.hitsDay)
        defaults.set(hits, forKey: Key.hits)
        return hits
    }

    func day(on now: Date) -> CatDay { CatDay(hits: hits(on: now), limitMinutes: limitMinutes) }

    /// Whole minutes since local midnight
    func minutesIntoDay(_ now: Date) -> Int {
        Int(now.timeIntervalSince(calendar.startOfDay(for: now)) / 60)
    }

    static func dayKey(_ now: Date, calendar: Calendar) -> String {
        let date = calendar.dateComponents([.year, .month, .day], from: now)
        return String(format: "%04ld-%02ld-%02ld", date.year!, date.month!, date.day!)
    }

    private enum Key {
        static let selection = "selection"
        static let limitMinutes = "limitMinutes"
        static let onboarded = "onboarded"
        static let hitsDay = "hitsDay"
        static let hits = "hits"
    }
}
