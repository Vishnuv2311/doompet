import FamilyControls
import Foundation

/// What came of asking Apple for Screen Time
nonisolated enum AccessOutcome: Equatable {
    case approved
    case saidNo
    case problem(AccessProblem)

    /// Don't Allow on either of Apple's two steps is a no; anything else is Apple refusing by itself
    static func from(_ error: Error) -> AccessOutcome {
        switch error as? FamilyControlsError {
        case .authorizationCanceled: .saidNo
        case .authenticationMethodUnavailable: .problem(.passcode)
        case .networkError: .problem(.offline)
        case .invalidAccountType: .problem(.iCloud)
        case .restricted: .problem(.restricted)
        default: .problem(.other)
        }
    }
}

/// Apple refusing by itself: why, in one sentence, and where to fix it. An app can only open its own page in
/// Settings, so the place is named, not linked.
nonisolated struct AccessProblem: Equatable, Identifiable {
    let id: String
    let symbol: String
    let title: String
    let body: String
    let fix: String

    static let passcode = AccessProblem(
        id: "passcode", symbol: "lock", title: "Apple needs a passcode first.",
        body: "Screen Time only turns on for an iPhone with a passcode. Set one, then come back and ask again.",
        fix: "Settings › Face ID & Passcode")
    static let offline = AccessProblem(
        id: "offline", symbol: "wifi.slash", title: "Apple needs the internet for this.",
        body: "Turning Screen Time on checks in with Apple once. Connect, then ask again.",
        fix: "Wi-Fi or mobile data")
    static let iCloud = AccessProblem(
        id: "icloud", symbol: "icloud.slash", title: "Apple needs you signed in to iCloud.",
        body: "Screen Time only turns on for an iPhone signed in to iCloud. Sign in, then come back and ask again.",
        fix: "Settings › your name")
    static let restricted = AccessProblem(
        id: "restricted", symbol: "hand.raised", title: "Someone else runs Screen Time here.",
        body: "A parent or a work setting controls Screen Time on this iPhone, so Apple won't let DoomPet in.",
        fix: "Settings › Screen Time")
    static let other = AccessProblem(
        id: "other", symbol: "exclamationmark.triangle", title: "Screen Time didn't answer.",
        body: "Apple's side didn't start this time. Wait a minute, then ask again.",
        fix: "Settings › Screen Time")
}
