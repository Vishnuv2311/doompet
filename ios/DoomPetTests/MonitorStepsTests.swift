import Foundation
import Testing
@testable import DoomPet

/// What the Monitor extension does when Screen Time calls it: count the mark, and say when the apps lock or open.
struct MonitorStepsTests {
    private static let ist: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        return calendar
    }()

    private func at(_ day: Int, _ hour: Int) -> Date {
        Self.ist.date(from: DateComponents(year: 2026, month: 11, day: day, hour: hour))!
    }

    /// A ledger with a 10-minute day (2 hits), on a defaults domain removed when the test ends
    private func withLedger(_ body: (Ledger) -> Void) {
        let name = "MonitorStepsTests-\(UUID())"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let ledger = Ledger(defaults: defaults, calendar: Self.ist)
        ledger.limitMinutes = 10
        body(ledger)
    }

    @Test func eventsCountAndLockAtTheLimit() {
        withLedger { ledger in
            #expect(!MonitorSteps.onEvent("hit.1", activity: HitEvents.dayActivity, ledger: ledger, now: at(4, 12)))
            #expect(MonitorSteps.onEvent("hit.2", activity: HitEvents.dayActivity, ledger: ledger, now: at(4, 12)))
            // A mark fired again after a restart keeps Cat where it was
            #expect(MonitorSteps.onEvent("hit.1", activity: HitEvents.dayActivity, ledger: ledger, now: at(4, 13)))
            #expect(ledger.hits(on: at(4, 13)) == 2)
        }
    }

    /// A mark can't really pass before its minutes have: hit.2 at 00:01 is yesterday's, delivered late
    @Test func earlyMarksAfterMidnightAreIgnored() {
        withLedger { ledger in
            let oneAfterMidnight = Self.ist.date(from: DateComponents(year: 2026, month: 11, day: 5, hour: 0, minute: 1))!
            #expect(!MonitorSteps.onEvent("hit.2", activity: HitEvents.dayActivity, ledger: ledger, now: oneAfterMidnight))
            #expect(ledger.hits(on: oneAfterMidnight) == 0)
            let fiveAfter = Self.ist.date(from: DateComponents(year: 2026, month: 11, day: 5, hour: 0, minute: 5))!
            #expect(!MonitorSteps.onEvent("hit.1", activity: HitEvents.dayActivity, ledger: ledger, now: fiveAfter))
            #expect(ledger.hits(on: fiveAfter) == 1)
        }
    }

    private func at(_ day: Int, _ hour: Int, _ minute: Int) -> Date {
        Self.ist.date(from: DateComponents(year: 2026, month: 11, day: day, hour: hour, minute: minute))!
    }

    /// On setup day the day's marks carry use from before setup; only the setup schedule's marks count
    @Test func setupDayCountsOnlyTheSetupMarks() {
        withLedger { ledger in
            ledger.startCounting(at: at(5, 14, 0))
            #expect(!MonitorSteps.onEvent("hit.2", activity: HitEvents.dayActivity, ledger: ledger, now: at(5, 14, 0)))
            #expect(ledger.hits(on: at(5, 14, 1)) == 0)
            // A setup mark can't pass sooner than its minutes after setup
            #expect(!MonitorSteps.onEvent("hit.1", activity: HitEvents.setupActivity, ledger: ledger, now: at(5, 14, 3)))
            #expect(ledger.hits(on: at(5, 14, 3)) == 0)
            #expect(!MonitorSteps.onEvent("hit.1", activity: HitEvents.setupActivity, ledger: ledger, now: at(5, 14, 6)))
            #expect(MonitorSteps.onEvent("hit.2", activity: HitEvents.setupActivity, ledger: ledger, now: at(5, 14, 20)))
            #expect(ledger.hits(on: at(5, 14, 20)) == 2)
        }
    }

    /// The next day counts from midnight again, and a setup mark delivered late is ignored
    @Test func theDayAfterSetupCountsTheDayMarks() {
        withLedger { ledger in
            ledger.startCounting(at: at(5, 14, 0))
            #expect(!MonitorSteps.onEvent("hit.1", activity: HitEvents.setupActivity, ledger: ledger, now: at(6, 9, 0)))
            #expect(ledger.hits(on: at(6, 9, 0)) == 0)
            #expect(!MonitorSteps.onEvent("hit.1", activity: HitEvents.dayActivity, ledger: ledger, now: at(6, 9, 0)))
            #expect(ledger.hits(on: at(6, 9, 0)) == 1)
        }
    }

    @Test func nonHitEventsDoNothing() {
        withLedger { ledger in
            #expect(!MonitorSteps.onEvent("lights", activity: HitEvents.dayActivity, ledger: ledger, now: at(4, 12)))
            #expect(ledger.hits(on: at(4, 12)) == 0)
        }
    }

    @Test func dayStartKeepsTodayAndLiftsYesterday() {
        withLedger { ledger in
            ledger.recordHit(2, at: at(4, 12))
            // Restarting the marks mid-day starts the interval again: today's death keeps the lock
            #expect(MonitorSteps.onDayStart(ledger: ledger, now: at(4, 15)))
            #expect(ledger.hits(on: at(4, 15)) == 2)
            // Midnight: a new day, Cat alive, the lock lifts
            #expect(!MonitorSteps.onDayStart(ledger: ledger, now: at(5, 0)))
            #expect(ledger.hits(on: at(5, 0)) == 0)
        }
    }
}
