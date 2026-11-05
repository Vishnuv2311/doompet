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
}
