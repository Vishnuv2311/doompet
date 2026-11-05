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
}
