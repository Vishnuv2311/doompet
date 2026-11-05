import Foundation

/// The note the Monitor posts at a hit, in Cat's words, with the stage's picture. iOS shows "DoomPet" as its title.
nonisolated struct HitNote: Equatable {
    let body: String
    /// The picture's name, the same as in Cat.xcassets
    let art: String

    static func make(_ day: CatDay, limitMinutes: Int) -> HitNote {
        let body = if day.dead {
            "Cat didn't make it. Your apps are locked till midnight."
        } else if day.health == 1 {
            "\(CatDay.minutesPerHit) minutes left. Cat is bracing."
        } else {
            "Cat took a hit. \(day.hits * CatDay.minutesPerHit) of \(limitMinutes) minutes."
        }
        return HitNote(body: body, art: day.art)
    }
}
