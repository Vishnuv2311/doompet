import Foundation
import UserNotifications

/// Posts the hit note, with Cat's stage picture copied from this extension's bundle (an attachment moves its file, and
/// decoding the picture would cost the Monitor's 6 MB). Every note shares one identifier, so a burst of hits after a
/// changed limit leaves one note. When notes are off Apple refuses quietly.
enum HitNotes {
    static let identifier = "doompet.hit"

    static func post(_ note: HitNote) {
        let content = UNMutableNotificationContent()
        content.body = note.body
        content.sound = .default
        content.interruptionLevel = .active
        if let attachment = picture(note.art) { content.attachments = [attachment] }
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: identifier, content: content, trigger: nil))
    }

    private static func picture(_ art: String) -> UNNotificationAttachment? {
        let bundle = Bundle.main
        guard let source = bundle.url(forResource: art, withExtension: "png", subdirectory: "NoteArt")
            ?? bundle.url(forResource: art, withExtension: "png") else { return nil }
        let copy = FileManager.default.temporaryDirectory.appending(path: "\(UUID().uuidString).png")
        guard (try? FileManager.default.copyItem(at: source, to: copy)) != nil else { return nil }
        return try? UNNotificationAttachment(identifier: "cat", url: copy)
    }
}
