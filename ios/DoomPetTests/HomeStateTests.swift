import FamilyControls
import Foundation
import Testing
@testable import DoomPet

/// What Home shows: the lights off without Screen Time, nothing watched without picks, then Cat alive or dead.
struct HomeStateTests {
    @Test func offWithoutAccess() {
        #expect(HomeState.make(access: false, picks: 3, day: CatDay(hits: 9, limitMinutes: 45)) == .off)
    }

    @Test func noPicksWithAccess() {
        #expect(HomeState.make(access: true, picks: 0, day: CatDay(hits: 0, limitMinutes: 45)) == .noPicks)
    }

    @Test func aliveBelowTheLimit() {
        let day = CatDay(hits: 4, limitMinutes: 45)
        #expect(HomeState.make(access: true, picks: 3, day: day) == .alive(day))
    }

    @Test func deadAtTheLimit() {
        let day = CatDay(hits: 9, limitMinutes: 45)
        #expect(HomeState.make(access: true, picks: 3, day: day) == .dead(day))
    }

    @Test func obituaryAndDate() {
        #expect(HomeCopy.obituary(limitMinutes: 45) == "45 minutes. Back at midnight.")
        let ist = TimeZone(identifier: "Asia/Kolkata")!
        let noon = ISO8601DateFormatter().date(from: "2026-11-04T06:30:00Z")!
        #expect(HomeCopy.date(noon, locale: Locale(identifier: "en_GB"), timeZone: ist) == "Wed 4 Nov")
    }

    /// Apple's status can read off while Screen Time is on, so a save always tries; Screen Time itself decides
    @MainActor @Test func saveTriesEvenWhenAccessReadsOff() {
        withModel(accessOn: false) { model, ledger, keeper in
            model.save(FamilyActivitySelection(), minutes: 30)
            #expect(keeper.applied.count == 1)
            #expect(keeper.applied.first?.minutes == 30)
            #expect(keeper.applied.first?.hits == 0)
            #expect(model.onboarded)
            #expect(ledger.limitMinutes == 30)
        }
    }

    /// Setup goes on to notes and widgets after Apps, so its save keeps the setup screens up; but the limit is live,
    /// so the ledger already counts setup as done (widgets, and a relaunch that lands on Home)
    @MainActor @Test func saveDuringSetupDoesntFinish() {
        withModel(accessOn: true) { model, ledger, keeper in
            model.save(FamilyActivitySelection(), minutes: 30, finish: false)
            #expect(keeper.applied.count == 1)
            #expect(!model.onboarded)
            #expect(ledger.onboarded)
            model.finishSetup()
            #expect(model.onboarded)
            #expect(ledger.onboarded)
        }
    }

    @Test func noteAskShowsOnlyBeforeApplesAnswer() {
        #expect(HomeCopy.showsNoteAsk(.notAsked))
        #expect(!HomeCopy.showsNoteAsk(.on))
        #expect(!HomeCopy.showsNoteAsk(.off))
    }

    @MainActor @Test func refusedMonitoringTurnsTheLightsOff() {
        withModel(accessOn: true) { model, _, keeper in
            keeper.failure = KeeperError.noAccess
            model.save(FamilyActivitySelection(), minutes: 30)
            #expect(!model.access)
            #expect(model.homeState == .off)
            #expect(!model.applyFailed)
        }
    }

    @MainActor @Test func otherRefusalsAskToSaveAgain() {
        withModel(accessOn: true) { model, _, keeper in
            keeper.failure = URLError(.unknown)
            model.save(FamilyActivitySelection(), minutes: 30)
            #expect(model.applyFailed)
            #expect(model.access)
            keeper.failure = nil
            model.refresh()
            #expect(!model.applyFailed)
        }
    }

    /// Apple's alert and sheet make the scene inactive; the read on return can still be the old status
    @MainActor @Test func approvalSurvivesAStaleRead() {
        withModel(accessOn: false) { model, _, _ in
            model.approved()
            model.refresh()
            #expect(model.access)
            model.statusChanged(false)
            #expect(model.access)
        }
    }

    /// The lock fix-up runs even when access reads off: lifting yesterday's lock needs no permission
    @MainActor @Test func refreshRepairsEvenWithoutAccess() {
        withModel(accessOn: false) { model, _, keeper in
            model.refresh()
            #expect(keeper.repaired.count == 1)
        }
    }

    @MainActor @Test func theNextDayRepairsWithNoHits() {
        withModel(accessOn: true) { model, ledger, keeper in
            let yesterday = Date.now.addingTimeInterval(-86_400)
            ledger.recordHit(9, at: yesterday)
            model.refresh(now: .now)
            #expect(keeper.repaired.last?.hits == 0)
        }
    }

    /// Setup day's schedule goes to Screen Time on setup day only, and Home's minutes come from the hits that day
    @MainActor @Test func setupDayHandsOverTheSetupMinute() {
        withModel(accessOn: true) { model, ledger, keeper in
            let now = Date.now
            ledger.startCounting(at: now)
            let minute = Calendar.current.dateInterval(of: .minute, for: now)!.start
            model.refresh(now: now)
            #expect(keeper.repaired.last?.setupStart == minute)
            #expect(model.setupDay)
            let tomorrow = Calendar.current.date(byAdding: .day, value: 1, to: now)!
            model.refresh(now: tomorrow)
            #expect(keeper.repaired.last?.setupStart == nil)
            #expect(!model.setupDay)
        }
    }

    final class Keeper {
        var applied: [(minutes: Int, hits: Int, setupStart: Date?)] = []
        var repaired: [(minutes: Int, hits: Int, setupStart: Date?)] = []
        var failure: Error?

        var limitKeeper: LimitKeeper {
            LimitKeeper(
                apply: { _, minutes, hits, setupStart in
                    self.applied.append((minutes, hits, setupStart))
                    if let failure = self.failure { throw failure }
                },
                repair: { _, minutes, hits, setupStart in
                    self.repaired.append((minutes, hits, setupStart))
                    if let failure = self.failure { throw failure }
                })
        }
    }

    @MainActor private func withModel(accessOn: Bool, _ body: (AppModel, Ledger, Keeper) -> Void) {
        let name = "HomeStateTests-\(UUID())"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let ledger = Ledger(defaults: defaults, calendar: .current)
        let keeper = Keeper()
        let access = ScreenTimeAccess(isOn: { accessOn }, request: { accessOn ? .approved : .saidNo })
        body(AppModel(ledger: ledger, access: access, keeper: keeper.limitKeeper), ledger, keeper)
    }
}
