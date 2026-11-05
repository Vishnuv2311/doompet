import Testing
@testable import DoomPet

/// Apple's block screen in Cat's words, naming the app when Apple tells the shield its name
struct ShieldTextTests {
    @Test func shieldNamesTheApp() {
        #expect(ShieldText.make(appName: "Instagram", limitMinutes: 45) == ShieldText(
            title: "Cat can't take more Instagram.",
            subtitle: "45 of 45 minutes today. It opens again at midnight.",
            button: "Close Instagram"))
    }

    @Test func shieldWithoutAName() {
        for name in [nil, "", "  "] as [String?] {
            let text = ShieldText.make(appName: name, limitMinutes: 10)
            #expect(text.title == "Cat can't take more of this.")
            #expect(text.subtitle == "10 of 10 minutes today. It opens again at midnight.")
            #expect(text.button == "Close")
        }
    }
}
