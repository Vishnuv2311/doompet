import Testing
@testable import DoomPet

/// The note the Monitor posts when Cat takes a hit
struct HitNoteTests {
    private func body(_ hits: Int, _ limit: Int) -> String {
        HitNote.make(CatDay(hits: hits, limitMinutes: limit), limitMinutes: limit).body
    }

    @Test func aHitSaysTheMinutes() {
        #expect(body(2, 30) == "Cat took a hit. 10 of 30 minutes.")
    }

    @Test func oneLeftWarns() {
        #expect(body(5, 30) == "5 minutes left. Cat is bracing.")
    }

    @Test func deadSaysLocked() {
        #expect(body(6, 30) == "Cat didn't make it. Your apps are locked till midnight.")
    }

    @Test func oneHitLimitSaysDead() {
        #expect(body(1, 5) == "Cat didn't make it. Your apps are locked till midnight.")
    }

    @Test func oddLimitRoundsDown() {
        #expect(body(5, 32) == "5 minutes left. Cat is bracing.")
        #expect(body(4, 32) == "Cat took a hit. 20 of 32 minutes.")
    }

    @Test func artFollowsTheStage() {
        #expect(HitNote.make(CatDay(hits: 0, limitMinutes: 30), limitMinutes: 30).art == CatDay(hits: 0, limitMinutes: 30).art)
        #expect(HitNote.make(CatDay(hits: 6, limitMinutes: 30), limitMinutes: 30).art == "cat_dead")
    }
}
