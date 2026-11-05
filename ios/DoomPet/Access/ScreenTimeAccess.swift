import Combine
import FamilyControls

/// Screen Time access through Apple's AuthorizationCenter, held as values so tests and the Simulator can stand in.
/// The status is only a hint: it can read the old value at launch and after Apple's sheet, stay notDetermined after a
/// no, and read approved after a revoke until relaunch. Screen Time's own refusal (KeeperError.noAccess) is the answer.
struct ScreenTimeAccess {
    var isOn: () -> Bool
    var request: () async -> AccessOutcome
    /// Apple's status as it changes, beginning with the current one
    var changes: () -> any AsyncSequence<Bool, Never> = { AsyncStream { $0.finish() } }

    static func isOn(_ status: AuthorizationStatus) -> Bool {
        if status == .approved { return true }
        if #available(iOS 26.4, *) { return status == .approvedWithDataAccess }
        return false
    }

    static let live = ScreenTimeAccess(
        isOn: { isOn(AuthorizationCenter.shared.authorizationStatus) },
        request: {
            do {
                try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
                return .approved
            } catch {
                return .from(error)
            }
        },
        changes: { AuthorizationCenter.shared.$authorizationStatus.values.map { isOn($0) } })
}
