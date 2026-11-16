import Foundation

/// What Home shows
nonisolated enum HomeState: Equatable {
    /// No Screen Time: the lights are off
    case off
    /// Screen Time is on but nothing is picked
    case noPicks
    case alive(CatDay)
    case dead(CatDay)

    static func make(access: Bool, picks: Int, day: CatDay) -> HomeState {
        guard access else { return .off }
        guard picks > 0 else { return .noPicks }
        return day.dead ? .dead(day) : .alive(day)
    }
}

nonisolated enum HomeCopy {
    /// Home offers "Hear each hit" only until Apple has an answer; after a no, only Settings can change it
    static func showsNoteAsk(_ status: NoteStatus) -> Bool { status == .notAsked }

    /// Cat's line on the first Home after a day it survived (GoodMorning). A statement, never a question.
    static let goodMorning = "Made it through yesterday."

    static func obituary(limitMinutes: Int) -> String { "\(limitMinutes) minutes. Back at midnight." }

    static func date(_ date: Date, locale: Locale = .current, timeZone: TimeZone = .autoupdatingCurrent) -> String {
        date.formatted(Date.FormatStyle(locale: locale, timeZone: timeZone).weekday(.abbreviated).day().month(.abbreviated))
    }
}
