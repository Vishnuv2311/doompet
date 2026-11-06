import FamilyControls
import Foundation
import Testing
@testable import DoomPet

/// The ledger is what the app, the Monitor extension and the shield share: picks, minutes and today's hits.
struct LedgerTests {
    private static let ist: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        return calendar
    }()

    private func at(_ day: Int, _ hour: Int, _ minute: Int) -> Date {
        Self.ist.date(from: DateComponents(year: 2026, month: 11, day: day, hour: hour, minute: minute))!
    }

    /// A ledger on a defaults domain of its own, removed when the test ends
    private func withLedger(_ body: (Ledger, UserDefaults) -> Void) {
        let name = "LedgerTests-\(UUID())"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        body(Ledger(defaults: defaults, calendar: Self.ist), defaults)
    }

    @Test func hitsStartAtZero() {
        withLedger { ledger, _ in
            #expect(ledger.hits(on: at(4, 12, 0)) == 0)
        }
    }

    @Test func recordHitKeepsTheHighest() {
        withLedger { ledger, _ in
            let noon = at(4, 12, 0)
            // Restarting the events fires marks already passed again; they must not count twice
            #expect([3, 2, 5].map { ledger.recordHit($0, at: noon) } == [3, 3, 5])
            #expect(ledger.hits(on: noon) == 5)
        }
    }

    @Test func aNewDayStartsOver() {
        withLedger { ledger, _ in
            ledger.recordHit(6, at: at(4, 23, 50))
            #expect(ledger.hits(on: at(5, 0, 10)) == 0)
            #expect(ledger.recordHit(1, at: at(5, 0, 10)) == 1)
        }
    }

    @Test func aHitAtTheLimitMarksTheDayDead() {
        withLedger { ledger, _ in
            ledger.limitMinutes = 30
            ledger.recordHit(5, at: at(4, 20, 0))
            #expect(ledger.lastDeadDay == nil)
            ledger.recordHit(6, at: at(4, 21, 0))
            #expect(ledger.lastDeadDay == "2026-11-04")
            ledger.recordHit(1, at: at(5, 9, 0))
            #expect(ledger.lastDeadDay == "2026-11-04")
        }
    }

    @Test func dayKeyIsLocal() {
        let utc = ISO8601DateFormatter().date(from: "2026-11-04T19:00:00Z")!
        #expect(Ledger.dayKey(utc, calendar: Self.ist) == "2026-11-05")
    }

    @Test func limitDefaultsTo45AndRoundTrips() {
        withLedger { ledger, _ in
            #expect(ledger.limitMinutes == 45)
            ledger.limitMinutes = 30
            #expect(ledger.limitMinutes == 30)
        }
    }

    @Test func onboardedRoundTrips() {
        withLedger { ledger, _ in
            #expect(!ledger.onboarded)
            ledger.onboarded = true
            #expect(ledger.onboarded)
        }
    }

    @Test func selectionReadsEmptyFromGarbage() {
        withLedger { ledger, defaults in
            #expect(ledger.selection == FamilyActivitySelection())
            defaults.set(Data("x".utf8), forKey: "selection")
            #expect(ledger.selection == FamilyActivitySelection())
            ledger.selection = FamilyActivitySelection()
            #expect(defaults.data(forKey: "selection") != Data("x".utf8))
            #expect(ledger.selection == FamilyActivitySelection())
        }
    }

    @Test func dayUsesTodaysHits() {
        withLedger { ledger, _ in
            ledger.limitMinutes = 30
            ledger.recordHit(4, at: at(4, 12, 0))
            #expect(ledger.day(on: at(4, 13, 0)) == CatDay(hits: 4, limitMinutes: 30))
            #expect(ledger.day(on: at(5, 9, 0)) == CatDay(hits: 0, limitMinutes: 30))
        }
    }

    @Test func countStartsAtMidnightWithoutSetup() {
        withLedger { ledger, _ in
            #expect(ledger.setupStart(on: at(5, 14, 0)) == nil)
            #expect(ledger.countStart(on: at(5, 14, 0)) == at(5, 0, 0))
            #expect(ledger.minutesCounted(at(5, 14, 0)) == 14 * 60)
        }
    }

    @Test func setupDayCountsFromTheSetupMinute() {
        withLedger { ledger, _ in
            let setup = at(5, 14, 0).addingTimeInterval(40)
            ledger.startCounting(at: setup)
            #expect(ledger.setupStart(on: at(5, 20, 0)) == at(5, 14, 0))
            #expect(ledger.countStart(on: at(5, 20, 0)) == at(5, 14, 0))
            #expect(ledger.minutesCounted(at(5, 14, 25)) == 25)
            // The next day is a whole day again
            #expect(ledger.setupStart(on: at(6, 9, 0)) == nil)
            #expect(ledger.countStart(on: at(6, 9, 0)) == at(6, 0, 0))
        }
    }

    /// Clearing the picks and picking again later the same day keeps the first setup minute
    @Test func pickingAgainKeepsTheFirstSetup() {
        withLedger { ledger, _ in
            ledger.startCounting(at: at(5, 10, 0))
            ledger.startCounting(at: at(5, 18, 0))
            #expect(ledger.setupStart(on: at(5, 19, 0)) == at(5, 10, 0))
        }
    }

    /// Once Cat was hit today, picking again can't make the day's earlier use free
    @Test func aHitDayKeepsCountingFromMidnight() {
        withLedger { ledger, _ in
            ledger.recordHit(3, at: at(5, 12, 0))
            ledger.startCounting(at: at(5, 13, 0))
            #expect(ledger.setupStart(on: at(5, 13, 0)) == nil)
            #expect(ledger.hits(on: at(5, 13, 0)) == 3)
        }
    }

    /// A setup on an earlier day doesn't stop a new one
    @Test func aLaterDayCanStartAgain() {
        withLedger { ledger, _ in
            ledger.startCounting(at: at(3, 10, 0))
            ledger.startCounting(at: at(5, 16, 0))
            #expect(ledger.setupStart(on: at(5, 16, 0)) == at(5, 16, 0))
        }
    }

    /// The widgets read how many apps are picked without decoding the picks, which needs Family Controls
    @Test func savingPicksStoresTheirCount() {
        withLedger { ledger, defaults in
            #expect(ledger.picks == 0)
            ledger.selection = FamilyActivitySelection()
            #expect(defaults.object(forKey: "picks") as? Int == 0)
        }
    }

    @Test func picksReadsTheStoredCount() {
        withLedger { ledger, defaults in
            defaults.set(3, forKey: "picks")
            #expect(ledger.picks == 3)
        }
    }
}
