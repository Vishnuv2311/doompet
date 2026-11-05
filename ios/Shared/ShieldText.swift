import Foundation

/// Apple's block screen in Cat's words. Apple tells the shield the app's name, which never reaches DoomPet itself.
nonisolated struct ShieldText: Equatable {
    let title: String
    let subtitle: String
    let button: String

    static func make(appName: String?, limitMinutes: Int) -> ShieldText {
        let name = appName?.trimmingCharacters(in: .whitespaces)
        let named = name?.isEmpty == false ? name : nil
        return ShieldText(
            title: named.map { "Cat can't take more \($0)." } ?? "Cat can't take more of this.",
            subtitle: "\(limitMinutes) of \(limitMinutes) minutes today. It opens again at midnight.",
            button: named.map { "Close \($0)" } ?? "Close")
    }
}
