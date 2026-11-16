import DeviceActivity
import FamilyControls
import Foundation

/// Screen Time said DoomPet has no access: the lights go off
enum KeeperError: Error {
    case noAccess
}

/// Puts the limit into Screen Time: the day's schedule with its marks, setup day's schedule, and the lock when Cat is
/// already dead today. Held as values so tests can stand in. The arguments are the picks, the minutes, today's hits
/// and the setup minute when today is setup day. The lock is set first, so it is right even when Screen Time then
/// refuses the marks.
struct LimitKeeper {
    /// After the picks or the minutes change: the marks start over (passed ones fire again, harmlessly)
    var apply: (FamilyActivitySelection, Int, Int, Date?) throws -> Void
    /// Whenever DoomPet opens: puts the lock right for today, and starts the marks if Screen Time lost them
    var repair: (FamilyActivitySelection, Int, Int, Date?) throws -> Void

    static let live = LimitKeeper(
        apply: { selection, minutes, hits, setupStart in
            setLock(selection, minutes: minutes, hits: hits)
            let center = DeviceActivityCenter()
            guard selection.pickedCount > 0 else {
                center.stopMonitoring([LimitPlan.activity, LimitPlan.setupActivity])
                return
            }
            // Starting again replaces the old schedule and marks; stopping first would leave nothing if this throws
            try monitor(LimitPlan.activity, LimitPlan.schedule, selection, minutes: minutes, center: center)
            try monitorSetup(setupStart, selection, minutes: minutes, center: center)
        },
        repair: { selection, minutes, hits, setupStart in
            setLock(selection, minutes: minutes, hits: hits)
            let center = DeviceActivityCenter()
            guard selection.pickedCount > 0 else { return }
            if !center.activities.contains(LimitPlan.activity) {
                try monitor(LimitPlan.activity, LimitPlan.schedule, selection, minutes: minutes, center: center)
            }
            if setupStart == nil || !center.activities.contains(LimitPlan.setupActivity) {
                try monitorSetup(setupStart, selection, minutes: minutes, center: center)
            }
        })

    /// Setup day's marks, from the setup minute; on any other day there are none
    private static func monitorSetup(_ setupStart: Date?, _ selection: FamilyActivitySelection, minutes: Int,
                                     center: DeviceActivityCenter) throws {
        guard let setupStart, let schedule = LimitPlan.setupSchedule(from: setupStart, calendar: .autoupdatingCurrent) else {
            center.stopMonitoring([LimitPlan.setupActivity])
            return
        }
        try monitor(LimitPlan.setupActivity, schedule, selection, minutes: minutes, center: center)
    }

    private static func monitor(_ activity: DeviceActivityName, _ schedule: DeviceActivitySchedule,
                                _ selection: FamilyActivitySelection, minutes: Int, center: DeviceActivityCenter) throws {
        do {
            try center.startMonitoring(activity, during: schedule, events: LimitPlan.events(selection, minutes: minutes))
        } catch DeviceActivityCenter.MonitoringError.unauthorized {
            throw KeeperError.noAccess
        }
    }

    private static func setLock(_ selection: FamilyActivitySelection, minutes: Int, hits: Int) {
        if LimitPlan.lockWanted(picks: selection.pickedCount, hits: hits, limitMinutes: minutes) {
            Locks.lock(selection)
        } else {
            Locks.unlock()
        }
    }
}
