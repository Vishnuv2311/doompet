import Foundation
import Testing
@testable import DoomPet

/// The words around the picks. Apple's tokens can't be made in a test, so the copy works from counts.
struct PicksCopyTests {
    @Test func summaryWords() {
        #expect(PicksCopy.summary(apps: 3, categories: 0, sites: 0) == "3 apps")
        #expect(PicksCopy.summary(apps: 1, categories: 0, sites: 0) == "1 app")
        #expect(PicksCopy.summary(apps: 0, categories: 2, sites: 0) == "2 categories")
        #expect(PicksCopy.summary(apps: 0, categories: 1, sites: 0) == "1 category")
        #expect(PicksCopy.summary(apps: 0, categories: 0, sites: 1) == "1 website")
        #expect(PicksCopy.summary(apps: 0, categories: 0, sites: 2) == "2 websites")
        #expect(PicksCopy.summary(apps: 2, categories: 1, sites: 0) == "2 apps, 1 category")
        #expect(PicksCopy.summary(apps: 0, categories: 0, sites: 0) == "No apps yet")
    }

    @Test func howLongAndEndLines() {
        #expect(PicksCopy.howLong(1) == "HOW LONG A DAY")
        #expect(PicksCopy.howLong(2) == "HOW LONG A DAY, BOTH TOGETHER")
        #expect(PicksCopy.howLong(3) == "HOW LONG A DAY, ALL TOGETHER")
        #expect(PicksCopy.endLine(45, count: 1) == "At 45 Cat is done for the day and it locks until midnight.")
        #expect(PicksCopy.endLine(45, count: 2) == "At 45 Cat is done for the day and both lock until midnight.")
        #expect(PicksCopy.endLine(45, count: 3) == "At 45 Cat is done for the day and they all lock until midnight.")
        #expect(PicksCopy.hitsLine(45) == "9 hits. One every 5 minutes.")
        #expect(PicksCopy.hitsLine(5) == "1 hit, at 5 minutes.")
    }

    /// The marks count from midnight, so the screen says so before the person taps Continue
    @Test func earlierMinutesCount() {
        #expect(PicksCopy.earlierLine == "Minutes already spent today count too.")
    }

    /// IOS-09: setup said it, but on setup day the count starts at the setup minute
    @Test func earlierLineOnlyAfterSetupDay() {
        #expect(!PicksCopy.showsEarlierLine(inSetup: true, setupStart: nil))
        #expect(!PicksCopy.showsEarlierLine(inSetup: false, setupStart: .now))
        #expect(PicksCopy.showsEarlierLine(inSetup: false, setupStart: nil))
    }
}
