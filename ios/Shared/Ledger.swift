import FamilyControls
import Foundation

/// What DoomPet, its Screen Time extensions and the shield share, in the App Group's defaults: the picks,
/// the minutes a day, today's hits and the minute counting began. Nothing here leaves the phone.
nonisolated struct Ledger {
    static let appGroup = "group.dev.vishnuv.realitycheck"
    static let defaultMinutes = 45

    static var shared: Ledger { Ledger(defaults: UserDefaults(suiteName: appGroup)!, calendar: .autoupdatingCurrent) }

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
        nonmutating set {
            defaults.set(try? JSONEncoder().encode(newValue), forKey: Key.selection)
            defaults.set(newValue.pickedCount, forKey: Key.picks)
        }
    }

    /// How many apps, categories and sites are picked, stored beside the picks so the widgets needn't decode them
    /// (decoding needs Family Controls, which the widgets don't have). Picks saved before the count existed are
    /// counted from the picks themselves, and the app stores it on its next open (`keepPicksCount`).
    var picks: Int { defaults.object(forKey: Key.picks) as? Int ?? selection.pickedCount }

    /// Stores the count for picks saved before it existed
    func keepPicksCount() {
        if defaults.object(forKey: Key.picks) == nil { defaults.set(selection.pickedCount, forKey: Key.picks) }
    }

    var limitMinutes: Int {
        get { defaults.object(forKey: Key.limitMinutes) as? Int ?? Self.defaultMinutes }
        nonmutating set { defaults.set(newValue, forKey: Key.limitMinutes) }
    }

    var onboarded: Bool {
        get { defaults.bool(forKey: Key.onboarded) }
        nonmutating set { defaults.set(newValue, forKey: Key.onboarded) }
    }

    /// The minute the first apps were picked. On that day only, use from before it doesn't hurt Cat.
    var setupAt: Date? {
        get { defaults.object(forKey: Key.setupAt) as? Date }
        nonmutating set { defaults.set(newValue, forKey: Key.setupAt) }
    }

    /// The first apps were just picked: counting starts this minute, unless today already counts (Cat was hit, or
    /// setup was earlier today), so clearing the picks and picking again can't wipe a day
    func startCounting(at now: Date) {
        guard hits(on: now) == 0, setupStart(on: now) == nil else { return }
        setupAt = calendar.dateInterval(of: .minute, for: now)!.start
    }

    /// The setup minute when setup was on now's day, else nil
    func setupStart(on now: Date) -> Date? {
        guard let setupAt, calendar.isDate(setupAt, inSameDayAs: now) else { return nil }
        return setupAt
    }

    /// Where today's count starts: the setup minute on setup day, else midnight
    func countStart(on now: Date) -> Date {
        setupStart(on: now) ?? calendar.startOfDay(for: now)
    }

    /// Hits recorded on now's day; a count left from an earlier day reads as 0
    func hits(on now: Date) -> Int {
        defaults.string(forKey: Key.hitsDay) == Self.dayKey(now, calendar: calendar) ? defaults.integer(forKey: Key.hits) : 0
    }

    /// Keeps the highest mark reached today, because restarting the events fires the marks already passed again
    @discardableResult
    func recordHit(_ n: Int, at now: Date) -> Int {
        let hits = max(hits(on: now), n)
        let day = Self.dayKey(now, calendar: calendar)
        // The count before its day: stopped between the two, a new day reads 0 hits (its mark fires again later),
        // never yesterday's count under today's date, which could read as dead
        defaults.set(hits, forKey: Key.hits)
        defaults.set(day, forKey: Key.hitsDay)
        if CatDay(hits: hits, limitMinutes: limitMinutes).dead { defaults.set(day, forKey: Key.lastDeadDay) }
        return hits
    }

    /// The day key of the last day Cat died, so the next day can tell whether yesterday was survived
    var lastDeadDay: String? { defaults.string(forKey: Key.lastDeadDay) }

    func day(on now: Date) -> CatDay { CatDay(hits: hits(on: now), limitMinutes: limitMinutes) }

    /// Whole minutes since today's count started
    func minutesCounted(_ now: Date) -> Int {
        Int(now.timeIntervalSince(countStart(on: now)) / 60)
    }

    static func dayKey(_ now: Date, calendar: Calendar) -> String {
        let date = calendar.dateComponents([.year, .month, .day], from: now)
        return String(format: "%04ld-%02ld-%02ld", date.year!, date.month!, date.day!)
    }

    private enum Key {
        static let selection = "selection"
        static let picks = "picks"
        static let limitMinutes = "limitMinutes"
        static let onboarded = "onboarded"
        static let hitsDay = "hitsDay"
        static let hits = "hits"
        static let setupAt = "setupAt"
        static let lastDeadDay = "lastDeadDay"
    }
}
