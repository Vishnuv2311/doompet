import Foundation
import Testing
@testable import DoomPet

/// What Cat's widgets show, and when they change by themselves
struct WidgetFaceTests {
    private static let ist: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        return calendar
    }()

    private func at(_ day: Int, _ hour: Int, _ minute: Int) -> Date {
        Self.ist.date(from: DateComponents(year: 2026, month: 11, day: day, hour: hour, minute: minute))!
    }

    @Test func nothingPickedWatchesNothing() {
        #expect(WidgetFace.make(picks: 0, onboarded: true, day: CatDay(hits: 6, limitMinutes: 30), limitMinutes: 30)
            == .watchingNothing)
        #expect(WidgetFace.make(picks: 3, onboarded: false, day: CatDay(hits: 0, limitMinutes: 30), limitMinutes: 30)
            == .watchingNothing)
    }

    @Test func aliveCarriesMinutes() {
        let day = CatDay(hits: 2, limitMinutes: 30)
        #expect(WidgetFace.make(picks: 2, onboarded: true, day: day, limitMinutes: 30)
            == .alive(day, minutes: 10, limit: 30))
    }

    @Test func deadAtTheLimit() {
        let day = CatDay(hits: 6, limitMinutes: 30)
        #expect(WidgetFace.make(picks: 2, onboarded: true, day: day, limitMinutes: 30) == .dead(day, limit: 30))
    }

    @Test func datesEndAtMidnight() {
        #expect(WidgetFace.dates(after: at(5, 20, 44), calendar: Self.ist) == [at(5, 20, 44), at(6, 0, 0)])
    }

    /// The midnight entry reads the ledger at midnight, which already starts the day at 0
    @Test func midnightEntryReadsZero() {
        let name = "WidgetFaceTests-\(UUID())"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let ledger = Ledger(defaults: defaults, calendar: Self.ist)
        ledger.limitMinutes = 30
        ledger.recordHit(6, at: at(5, 20, 44))
        let dates = WidgetFace.dates(after: at(5, 20, 44), calendar: Self.ist)
        #expect(ledger.day(on: dates[0]).dead)
        #expect(ledger.day(on: dates[1]).hits == 0)
    }
}
