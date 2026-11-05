import FamilyControls
import Foundation
import Testing
@testable import DoomPet

/// Apple can say no in several ways: a person's Don't Allow, or Apple refusing by itself, each with one
/// plain sentence and the place to fix it.
struct AccessProblemTests {
    @Test func canceledIsSaidNo() {
        #expect(AccessOutcome.from(FamilyControlsError.authorizationCanceled) == .saidNo)
    }

    @Test func eachRefusalHasItsCopy() {
        var cases: [(FamilyControlsError, String, String, String)] = [
            (.authenticationMethodUnavailable, "passcode", "Apple needs a passcode first.", "Settings › Face ID & Passcode"),
            (.networkError, "offline", "Apple needs the internet for this.", "Wi-Fi or mobile data"),
            (.invalidAccountType, "icloud", "Apple needs you signed in to iCloud.", "Settings › your name"),
            (.restricted, "restricted", "Someone else runs Screen Time here.", "Settings › Screen Time"),
            (.unavailable, "other", "Screen Time didn't answer.", "Settings › Screen Time"),
            (.authorizationConflict, "other", "Screen Time didn't answer.", "Settings › Screen Time"),
            (.invalidArgument, "other", "Screen Time didn't answer.", "Settings › Screen Time"),
        ]
        if #available(iOS 26.4, *) {
            cases.append((.unauthorized, "other", "Screen Time didn't answer.", "Settings › Screen Time"))
        }
        for (error, id, title, fix) in cases {
            guard case .problem(let problem) = AccessOutcome.from(error) else {
                Issue.record("\(error) should be a problem")
                continue
            }
            #expect(problem.id == id, "\(error)")
            #expect(problem.title == title, "\(error)")
            #expect(problem.fix == fix, "\(error)")
        }
        guard case .problem(let passcode) = AccessOutcome.from(FamilyControlsError.authenticationMethodUnavailable) else {
            return
        }
        #expect(passcode.body == "Screen Time only turns on for an iPhone with a passcode. Set one, then come back and ask again.")
        #expect(passcode.symbol == "lock")
    }

    @Test func bothApprovalsCountAsOn() {
        #expect(ScreenTimeAccess.isOn(.approved))
        #expect(!ScreenTimeAccess.isOn(.denied))
        #expect(!ScreenTimeAccess.isOn(.notDetermined))
        if #available(iOS 26.4, *) {
            #expect(ScreenTimeAccess.isOn(.approvedWithDataAccess))
        }
    }

    @Test func unknownErrorsAreOther() {
        #expect(AccessOutcome.from(NSError(domain: "x", code: 1)) == .problem(.other))
    }
}
