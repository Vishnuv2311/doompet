import Foundation

/// The words around the picks, from counts: Apple's tokens can be drawn but never read as text
nonisolated enum PicksCopy {
    static func summary(apps: Int, categories: Int, sites: Int) -> String {
        let parts = [counted(apps, "app", "apps"), counted(categories, "category", "categories"),
                     counted(sites, "website", "websites")].compactMap { $0 }
        return parts.isEmpty ? "No apps yet" : parts.joined(separator: ", ")
    }

    static func howLong(_ count: Int) -> String {
        switch count {
        case ...1: "HOW LONG A DAY"
        case 2: "HOW LONG A DAY, BOTH TOGETHER"
        default: "HOW LONG A DAY, ALL TOGETHER"
        }
    }

    static func hitsLine(_ minutes: Int) -> String {
        let hits = CatDay(hits: 0, limitMinutes: minutes).limitHits
        return hits == 1 ? "1 hit, at 5 minutes." : "\(hits) hits. One every 5 minutes."
    }

    // The marks count the day from midnight, so time already spent today hurts Cat as soon as the limit is set
    static let earlierLine = "Minutes already spent today count too."

    /// Whether earlierLine is true. Not in setup, which makes today setup day, nor on setup day ([setupStart] is the setup
    /// minute then): until midnight the count starts at that minute, so the minutes before it don't count.
    static func showsEarlierLine(inSetup: Bool, setupStart: Date?) -> Bool { !inSetup && setupStart == nil }

    static func endLine(_ minutes: Int, count: Int) -> String {
        let lock = switch count {
        case ...1: "it locks"
        case 2: "both lock"
        default: "they all lock"
        }
        return "At \(minutes) Cat is done for the day and \(lock) until midnight."
    }

    private static func counted(_ n: Int, _ one: String, _ many: String) -> String? {
        n == 0 ? nil : "\(n) \(n == 1 ? one : many)"
    }
}
