import Testing
@testable import DoomPet

/// "I added it" checks Apple's list of DoomPet widgets on the phone
struct WidgetStepsTests {
    @Test func eitherKindCounts() {
        #expect(WidgetSteps.added(["doompet.cat.lock"]))
        #expect(WidgetSteps.added(["doompet.cat"]))
    }

    @Test func noneOrOthersDont() {
        #expect(!WidgetSteps.added([]))
        #expect(!WidgetSteps.added(["other"]))
    }
}
