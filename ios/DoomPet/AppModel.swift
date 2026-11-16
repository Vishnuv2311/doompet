import FamilyControls
import Foundation
import Observation
import WidgetKit

/// The app's state: Screen Time access, the limit and today's hits, read from the ledger the extensions write.
@Observable
final class AppModel {
    private(set) var access: Bool
    private(set) var onboarded: Bool
    private(set) var selection: FamilyActivitySelection
    private(set) var limitMinutes: Int
    private(set) var day: CatDay
    /// Today is the day the first apps were picked, so the hits count from the setup minute
    private(set) var setupDay: Bool
    /// Screen Time refused the limit for a reason other than access
    private(set) var applyFailed = false

    @ObservationIgnored let screenTime: ScreenTimeAccess
    @ObservationIgnored private let ledger: Ledger
    @ObservationIgnored private let keeper: LimitKeeper
    @ObservationIgnored private let reviews: ReviewAsks
    /// Apple said yes in this run; a later read of the old status must not undo it
    @ObservationIgnored private var approvedHere = false

    init(ledger: Ledger = .shared, access: ScreenTimeAccess = .live, keeper: LimitKeeper = .live,
         reviews: ReviewAsks = .standard) {
        var access = access
        var keeper = keeper
        #if DEBUG
        if DebugFakes.current.access {
            access = ScreenTimeAccess(isOn: { true }, request: { .approved })
            keeper = LimitKeeper(apply: { _, _, _, _ in }, repair: { _, _, _, _ in })
        }
        if let refusal = DebugFakes.current.refusal {
            access = ScreenTimeAccess(isOn: { false }, request: { .problem(refusal) })
        }
        #endif
        self.ledger = ledger
        self.screenTime = access
        self.keeper = keeper
        self.reviews = reviews
        self.access = access.isOn()
        ledger.keepPicksCount()
        onboarded = ledger.onboarded
        selection = ledger.selection
        limitMinutes = ledger.limitMinutes
        day = ledger.day(on: .now)
        setupDay = ledger.setupStart(on: .now) != nil
        applyFakes()
    }

    var homeState: HomeState { .make(access: access, picks: picks, day: day) }

    /// On each open and just after midnight: read everything again and put Screen Time right for today. The lock is
    /// put right even when access reads off; lifting yesterday's lock needs no permission.
    func refresh(now: Date = .now) {
        access = screenTime.isOn() || approvedHere
        let hits = day.hits
        reload(now: now)
        if day.hits != hits { WidgetCenter.shared.reloadAllTimelines() }
        keep { try keeper.repair(selection, limitMinutes, day.hits, ledger.setupStart(on: now)) }
    }

    /// Apple's status arrived or changed: at launch it can come after the first read
    func statusChanged(_ on: Bool) {
        let now = on || approvedHere
        guard now != access else { return }
        access = now
        if access { keep { try keeper.repair(selection, limitMinutes, day.hits, ledger.setupStart(on: .now)) } }
    }

    /// Apple said yes; its status can take a moment to catch up
    func approved() {
        approvedHere = true
        access = true
        reload(now: .now)
        keep { try keeper.repair(selection, limitMinutes, day.hits, ledger.setupStart(on: .now)) }
    }

    /// Saves the limit and hands it to Screen Time, which has the last word on access. The first apps picked start
    /// the count, so use from earlier that day doesn't hurt Cat. Setup saves without finishing: notes and widgets
    /// come after Apps.
    func save(_ selection: FamilyActivitySelection, minutes: Int, now: Date = .now, finish: Bool = true) {
        if ledger.selection.pickedCount == 0, selection.pickedCount > 0 { ledger.startCounting(at: now) }
        ledger.selection = selection
        ledger.limitMinutes = minutes
        reload(now: now)
        keep { try keeper.apply(selection, minutes, day.hits, ledger.setupStart(on: now)) }
        // The limit is live from here, so the ledger counts setup as done even while setup shows notes and widgets:
        // the widget watches, and a relaunch lands on Home
        ledger.onboarded = true
        WidgetCenter.shared.reloadAllTimelines()
        if finish { finishSetup() }
    }

    /// Whether to ask for a review now (ReviewRule); a yes counts as the ask
    func claimReview(now: Date = .now) -> Bool {
        #if DEBUG
        if DebugFakes.current.hits != nil { return false }
        #endif
        guard onboarded, case .alive = homeState else { return false }
        guard ReviewRule.due(setupAt: ledger.setupAt, now: now, lastDeadDay: ledger.lastDeadDay, catAlive: true,
                             asks: reviews.count, lastAsked: reviews.last, calendar: .autoupdatingCurrent) else { return false }
        reviews.record(now)
        return true
    }

    /// Whether Cat says "Made it through yesterday." now (GoodMorning); a yes is recorded as today's
    func claimGoodMorning(now: Date = .now) -> Bool {
        #if DEBUG
        if DebugFakes.current.greet { return true }
        if DebugFakes.current.hits != nil { return false }
        #endif
        guard onboarded, case .alive = homeState else { return false }
        guard GoodMorning.due(setupAt: ledger.setupAt, now: now, lastDeadDay: ledger.lastDeadDay, catAlive: true,
                              lastShown: reviews.greeted, calendar: .autoupdatingCurrent) else { return false }
        reviews.greet(now)
        return true
    }

    func lookAround() {
        finishSetup()
    }

    private func keep(_ step: () throws -> Void) {
        do {
            try step()
            applyFailed = false
        } catch KeeperError.noAccess {
            access = false
            approvedHere = false
            applyFailed = false
        } catch {
            applyFailed = true
        }
    }

    /// Setup is done: Home from now on
    func finishSetup() {
        ledger.onboarded = true
        onboarded = true
        WidgetCenter.shared.reloadAllTimelines()
    }

    private func reload(now: Date) {
        selection = ledger.selection
        limitMinutes = ledger.limitMinutes
        day = ledger.day(on: now)
        setupDay = ledger.setupStart(on: now) != nil
        applyFakes()
    }

    private var picks: Int {
        #if DEBUG
        if DebugFakes.current.hits != nil { return max(selection.pickedCount, 3) }
        #endif
        return selection.pickedCount
    }

    private func applyFakes() {
        #if DEBUG
        if let hits = DebugFakes.current.hits {
            day = CatDay(hits: hits, limitMinutes: limitMinutes)
            onboarded = true
        }
        #endif
    }
}

#if DEBUG
/// Launch arguments for Simulator screenshots, which has no Screen Time. They do nothing unless passed:
/// -fakeAccess YES (access on, Apple always says yes, nothing reaches Screen Time),
/// -fakeHits N (today's hits, straight to Home), -fakeScreen access|saidno|apps|notes|widgets (a setup step),
/// -fakeAutoAsk YES (each "ask Apple" button asks as its screen opens, as if tapped),
/// -fakeGreet YES (Cat says its good morning at every open),
/// -fakeRefusal passcode|offline|icloud|restricted|other (Apple refuses by itself).
struct DebugFakes {
    let access: Bool
    let hits: Int?
    let screen: String?
    let autoAsk: Bool
    let greet: Bool
    let refusal: AccessProblem?

    static let current = DebugFakes(
        access: UserDefaults.standard.bool(forKey: "fakeAccess"),
        hits: UserDefaults.standard.string(forKey: "fakeHits").flatMap { Int($0) },
        screen: UserDefaults.standard.string(forKey: "fakeScreen"),
        autoAsk: UserDefaults.standard.bool(forKey: "fakeAutoAsk"),
        greet: UserDefaults.standard.bool(forKey: "fakeGreet"),
        refusal: [AccessProblem.passcode, .offline, .iCloud, .restricted, .other]
            .first { $0.id == UserDefaults.standard.string(forKey: "fakeRefusal") })
}
#endif
