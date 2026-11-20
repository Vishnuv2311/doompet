import DeviceActivity
import FamilyControls
import Foundation
import Testing
@testable import DoomPet

/// One schedule a day with an event at every 5-minute mark, and the rule for when the picked apps lock.
struct LimitPlanTests {
    @Test func eventsAtEveryMark() {
        let events = LimitPlan.events(FamilyActivitySelection(), minutes: 45)
        #expect(Set(events.keys.map(\.rawValue)) == Set((1...9).map { "hit.\($0)" }))
        let last = events[DeviceActivityEvent.Name("hit.9")]
        #expect(last?.threshold.hour == 0)
        #expect(last?.threshold.minute == 45)
        // Marks count the whole day, so restarting them mid-day can't reset Cat
        #expect(last?.includesPastActivity == true)
        let long = LimitPlan.events(FamilyActivitySelection(), minutes: 65)[DeviceActivityEvent.Name("hit.13")]
        #expect(long?.threshold.hour == 1)
        #expect(long?.threshold.minute == 5)
    }

    @Test func scheduleIsTheWholeDay() {
        let schedule = LimitPlan.schedule
        #expect(schedule.intervalStart.hour == 0)
        #expect(schedule.intervalStart.minute == 0)
        #expect(schedule.intervalEnd.hour == 23)
        #expect(schedule.intervalEnd.minute == 59)
        #expect(schedule.repeats)
    }

    private static let ist: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        return calendar
    }()

    private func at(_ hour: Int, _ minute: Int) -> Date {
        Self.ist.date(from: DateComponents(year: 2026, month: 11, day: 5, hour: hour, minute: minute))!
    }

    /// Setup day's schedule runs once, from the setup minute to the day's end, on that date only
    @Test func setupScheduleRunsFromSetupToTheDaysEnd() throws {
        let schedule = try #require(LimitPlan.setupSchedule(from: at(14, 32), calendar: Self.ist))
        #expect(schedule.intervalStart == DateComponents(year: 2026, month: 11, day: 5, hour: 14, minute: 32))
        #expect(schedule.intervalEnd == DateComponents(year: 2026, month: 11, day: 5, hour: 23, minute: 59))
        #expect(!schedule.repeats)
    }

    /// Screen Time refuses an interval under 15 minutes, so a setup that late gets none
    @Test func noSetupScheduleInTheDaysLast15Minutes() {
        #expect(LimitPlan.setupSchedule(from: at(23, 44), calendar: Self.ist) != nil)
        #expect(LimitPlan.setupSchedule(from: at(23, 45), calendar: Self.ist) == nil)
    }

    @Test func setupAndDayActivitiesDiffer() {
        #expect(LimitPlan.activity.rawValue == HitEvents.dayActivity)
        #expect(LimitPlan.setupActivity.rawValue == HitEvents.setupActivity)
        #expect(LimitPlan.activity != LimitPlan.setupActivity)
    }

    @Test func steppedClamps() {
        #expect(LimitPlan.stepped(5, by: -5) == 5)
        #expect(LimitPlan.stepped(240, by: 5) == 240)
        #expect(LimitPlan.stepped(45, by: 5) == 50)
        #expect(LimitPlan.stepped(45, by: -5) == 40)
    }

    @Test func lockWantedWhenTheLimitDropsBelowHits() {
        #expect(LimitPlan.lockWanted(picks: 1, hits: 6, limitMinutes: 30))
    }

    @Test func noLockWhenRaisedOrNewDayOrNothingPicked() {
        #expect(!LimitPlan.lockWanted(picks: 1, hits: 9, limitMinutes: 60))
        #expect(!LimitPlan.lockWanted(picks: 1, hits: 0, limitMinutes: 45))
        #expect(!LimitPlan.lockWanted(picks: 0, hits: 9, limitMinutes: 45))
    }

    /// Setup needs an app to go on; an edit may clear them all, and Cat then watches nothing
    @Test func savingWithNoPicksOnlyOutsideSetup() {
        #expect(!LimitPlan.savable(picks: 0, inSetup: true))
        #expect(LimitPlan.savable(picks: 1, inSetup: true))
        #expect(LimitPlan.savable(picks: 0, inSetup: false))
        #expect(LimitPlan.savable(picks: 2, inSetup: false))
    }
}
