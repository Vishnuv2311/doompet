import UserNotifications

/// Apple's answer about notes: not asked yet, on, or off (said no, or turned off in Settings)
nonisolated enum NoteStatus: Equatable {
    case notAsked, on, off
}

/// Asking Apple for notes, so Cat can say when it's hit. Closures, so tests and the Simulator can fake it.
struct NoteAccess {
    var status: () async -> NoteStatus
    var request: () async -> Bool

    static let live = NoteAccess(
        status: {
            switch await UNUserNotificationCenter.current().notificationSettings().authorizationStatus {
            case .notDetermined: .notAsked
            case .authorized, .provisional, .ephemeral: .on
            default: .off
            }
        },
        request: {
            (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        })
}
