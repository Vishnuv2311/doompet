import Foundation

// The stage to show: the last one from the limit on; before it the rest split [0, limit) into equal bands.
// A port of Android's stageFor (scene/SceneLogic.kt), so both phones put Cat in the same pose.
nonisolated func stageFor(count: Int, limit: Int, stages: Int) -> Int {
    let last = stages - 1
    let safeLimit = max(limit, 1)
    if count >= safeLimit { return last }
    return min(max(count * last / safeLimit, 0), last - 1)
}

/// One day of Cat: the hits it took against the hits it can take. Mirrors Android's Today (ui/home/Today.kt).
nonisolated struct CatDay: Equatable {
    static let minutesPerHit = 5

    let hits: Int
    let limitHits: Int

    init(hits: Int, limitMinutes: Int) {
        self.hits = hits
        limitHits = max(limitMinutes / Self.minutesPerHit, 1)
    }

    /// 0 to 4 while alive (the living poses), 5 when dead
    var stage: Int { stageFor(count: hits, limit: limitHits, stages: Self.poses.count) }

    var dead: Bool { hits >= limitHits }

    var health: Int { max(limitHits - hits, 0) }

    var status: String {
        switch stage {
        case 0: "All good."
        case 1: "Bit tense."
        case 2, 3: "This is fine."
        case 4: "I can see the light."
        default: "Cat didn't make it."
        }
    }

    /// The stage's picture in Cat.xcassets
    var art: String { Self.poses[stage].art }

    var artLabel: String { Self.poses[stage].label }

    // Android's idle_0 to idle_4 and dead: idle_1 and idle_2 are both the worried pose
    private static let poses: [(art: String, label: String)] = [
        ("cat_healthy", "Cat, healthy"), ("cat_worried", "Cat, worried"), ("cat_worried", "Cat, worried"),
        ("cat_hurt", "Cat, hurt"), ("cat_flinch", "Cat, flinching"), ("cat_dead", "Cat, dead"),
    ]
}
