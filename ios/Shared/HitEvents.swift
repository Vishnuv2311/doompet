import Foundation

/// Screen Time reports each 5-minute mark in the picked apps as a named event; the name carries the hit's number.
nonisolated enum HitEvents {
    private static let prefix = "hit."
    /// The marks of every day, counted from midnight
    static let dayActivity = "doompet.day"
    /// The marks of setup day only, counted from the setup minute
    static let setupActivity = "doompet.setup"

    static func name(_ n: Int) -> String { prefix + String(n) }

    /// The hit's number, or nil for an event that isn't a hit
    static func number(from name: String) -> Int? {
        guard name.hasPrefix(prefix) else { return nil }
        let digits = name.dropFirst(prefix.count)
        guard !digits.isEmpty, digits.allSatisfy({ ("0"..."9").contains($0) }), let n = Int(digits), n >= 1 else {
            return nil
        }
        return n
    }

    /// The minute of every hit in a day of limitMinutes
    static func marks(limitMinutes: Int) -> [Int] {
        let hits = CatDay(hits: 0, limitMinutes: limitMinutes).limitHits
        return (1...hits).map { $0 * CatDay.minutesPerHit }
    }
}
