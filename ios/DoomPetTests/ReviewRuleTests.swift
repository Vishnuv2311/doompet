import Foundation
import Testing
@testable import DoomPet

/// The App Store review is asked for on Home with Cat alive after a survived day, from day 4, at most 3 times, 30 days apart.
struct ReviewRuleTests {
    private static let ist: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        return calendar
    }()

    private func at(_ month: Int, _ day: Int, _ hour: Int = 12) -> Date {
        Self.ist.date(from: DateComponents(year: 2026, month: month, day: day, hour: hour))!
    }

    private func due(setupAt: Date? = nil, now: Date? = nil, lastDeadDay: String? = nil, catAlive: Bool = true,
                     asks: Int = 0, lastAsked: Date? = nil) -> Bool {
        ReviewRule.due(setupAt: setupAt ?? at(11, 1, 22), now: now ?? at(11, 4, 9), lastDeadDay: lastDeadDay,
                       catAlive: catAlive, asks: asks, lastAsked: lastAsked, calendar: Self.ist)
    }

    @Test func dueOnDayFour() { #expect(due()) }
    @Test func notOnDayThree() { #expect(!due(now: at(11, 3, 23))) }
    @Test func notWithoutSetup() {
        #expect(!ReviewRule.due(setupAt: nil, now: at(11, 4), lastDeadDay: nil, catAlive: true, asks: 0, lastAsked: nil,
                                calendar: Self.ist))
    }
    @Test func notAfterCatDiedYesterday() { #expect(!due(lastDeadDay: "2026-11-03")) }
    @Test func anOlderDeathDoesNotCount() { #expect(due(lastDeadDay: "2026-11-02")) }
    @Test func notWhileCatIsDead() { #expect(!due(catAlive: false)) }
    @Test func notWithinThirtyDays() { #expect(!due(now: at(11, 30), lastAsked: at(11, 1))) }
    @Test func againAfterThirtyDays() { #expect(due(now: at(12, 1), lastAsked: at(11, 1))) }
    @Test func neverAfterThreeAsks() { #expect(!due(now: at(12, 30), asks: 3, lastAsked: at(1, 1))) }

    @Test func asksRoundTrip() {
        let name = "ReviewRuleTests-\(UUID())"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let asks = ReviewAsks(defaults: defaults)
        #expect(asks.count == 0 && asks.last == nil)
        asks.record(at(11, 4))
        #expect(asks.count == 1 && asks.last == at(11, 4))
    }
}
