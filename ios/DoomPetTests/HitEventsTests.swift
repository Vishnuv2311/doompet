import Testing
@testable import DoomPet

/// Screen Time reports each 5-minute mark as a named event; the name carries the hit's number.
struct HitEventsTests {
    @Test func eventNamesRoundTrip() {
        #expect(HitEvents.name(7) == "hit.7")
        #expect(HitEvents.number(from: HitEvents.name(7)) == 7)
        for name in ["hit.0", "hit.x", "hit.", "lights", "hit.-1", "hit.+2", "xhit.3"] {
            #expect(HitEvents.number(from: name) == nil, "\(name)")
        }
    }

    @Test func marksEveryFiveMinutes() {
        #expect(HitEvents.marks(limitMinutes: 45) == [5, 10, 15, 20, 25, 30, 35, 40, 45])
        #expect(HitEvents.marks(limitMinutes: 5) == [5])
    }
}
