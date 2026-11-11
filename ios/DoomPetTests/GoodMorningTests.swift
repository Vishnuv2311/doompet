import Foundation
import Testing
@testable import DoomPet

/// Cat says "Made it through yesterday." on the first Home of a day after a day it survived, once a day.
struct GoodMorningTests {
    private static let ist: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        return calendar
    }()

    private func at(_ month: Int, _ day: Int, _ hour: Int = 12) -> Date {
        Self.ist.date(from: DateComponents(year: 2026, month: month, day: day, hour: hour))!
    }

    private func due(setupAt: Date? = nil, now: Date? = nil, lastDeadDay: String? = nil, catAlive: Bool = true,
                     lastShown: Date? = nil) -> Bool {
        GoodMorning.due(setupAt: setupAt ?? at(11, 1, 22), now: now ?? at(11, 4, 9), lastDeadDay: lastDeadDay,
                        catAlive: catAlive, lastShown: lastShown, calendar: Self.ist)
    }

    @Test func dueTheMorningAfterASurvivedDay() { #expect(due()) }
    @Test func dueTheDayAfterSetup() { #expect(due(now: at(11, 2, 8))) }
    @Test func notOnSetupDay() { #expect(!due(now: at(11, 1, 23))) }
    @Test func notWithoutSetup() {
        #expect(!GoodMorning.due(setupAt: nil, now: at(11, 4), lastDeadDay: nil, catAlive: true, lastShown: nil,
                                 calendar: Self.ist))
    }
    @Test func notAfterCatDiedYesterday() { #expect(!due(lastDeadDay: "2026-11-03")) }
    @Test func anOlderDeathDoesNotCount() { #expect(due(lastDeadDay: "2026-11-02")) }
    @Test func notWhileCatIsDead() { #expect(!due(catAlive: false)) }
    @Test func onceADay() { #expect(!due(lastShown: at(11, 4, 7))) }
    @Test func againTheNextMorning() { #expect(due(lastShown: at(11, 3, 21))) }

    @Test func greetingRoundTrip() {
        let name = "GoodMorningTests-\(UUID())"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let asks = ReviewAsks(defaults: defaults)
        #expect(asks.greeted == nil)
        asks.greet(at(11, 4))
        #expect(asks.greeted == at(11, 4))
        // Its own key: a greeting is not a review ask
        #expect(asks.count == 0)
        #expect(asks.last == nil)
    }
}
