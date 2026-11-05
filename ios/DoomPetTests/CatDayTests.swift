import Testing
@testable import DoomPet

/// Cat's day follows Android's stages: five living poses, then dead at the limit.
struct CatDayTests {
    @Test func stageForMatchesAndroid() {
        let stages = [0, 1, 2, 4, 6, 8, 9, 12].map { stageFor(count: $0, limit: 9, stages: 6) }
        #expect(stages == [0, 0, 1, 2, 3, 4, 5, 5])
        #expect(stageFor(count: 0, limit: 0, stages: 6) == 0)
    }

    @Test func statusFollowsTheStage() {
        let lines = [0, 2, 4, 6, 8, 9].map { CatDay(hits: $0, limitMinutes: 45).status }
        #expect(lines == ["All good.", "Bit tense.", "This is fine.", "This is fine.",
                          "I can see the light.", "Cat didn't make it."])
    }

    @Test func healthAndDeath() {
        #expect(CatDay(hits: 5, limitMinutes: 45).health == 4)
        #expect(!CatDay(hits: 8, limitMinutes: 45).dead)
        #expect(CatDay(hits: 9, limitMinutes: 45).dead)
        #expect(CatDay(hits: 12, limitMinutes: 45).health == 0)
    }

    @Test func limitHitsFloorsAndNeverZero() {
        #expect([45, 5, 7, 0].map { CatDay(hits: 0, limitMinutes: $0).limitHits } == [9, 1, 1, 1])
    }

    @Test func artPerStage() {
        // Hits that land on stages 0 to 5 when the day holds 9
        let days = [0, 2, 4, 6, 8, 9].map { CatDay(hits: $0, limitMinutes: 45) }
        #expect(days.map(\.stage) == [0, 1, 2, 3, 4, 5])
        #expect(days.map(\.art) == ["cat_healthy", "cat_worried", "cat_worried", "cat_hurt", "cat_flinch", "cat_dead"])
        #expect(days.map(\.artLabel) == ["Cat, healthy", "Cat, worried", "Cat, worried", "Cat, hurt",
                                         "Cat, flinching", "Cat, dead"])
    }
}
