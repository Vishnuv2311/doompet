import DeviceActivity
import FamilyControls

/// Screen Time said DoomPet has no access: the lights go off
enum KeeperError: Error {
    case noAccess
}

/// Puts the limit into Screen Time: the day's schedule with its marks, and the lock when Cat is already dead today.
/// Held as values so tests can stand in. The arguments are the picks, the minutes and today's hits. The lock is set
/// first, so it is right even when Screen Time then refuses the marks.
struct LimitKeeper {
    /// After the picks or the minutes change: the marks start over (passed ones fire again, harmlessly)
    var apply: (FamilyActivitySelection, Int, Int) throws -> Void
    /// Whenever DoomPet opens: puts the lock right for today, and starts the marks if Screen Time lost them
    var repair: (FamilyActivitySelection, Int, Int) throws -> Void

    static let live = LimitKeeper(
        apply: { selection, minutes, hits in
            setLock(selection, minutes: minutes, hits: hits)
            let center = DeviceActivityCenter()
            guard selection.pickedCount > 0 else {
                center.stopMonitoring([LimitPlan.activity])
                return
            }
            // Starting again replaces the old schedule and marks; stopping first would leave nothing if this throws
            try monitor(selection, minutes: minutes, center: center)
        },
        repair: { selection, minutes, hits in
            setLock(selection, minutes: minutes, hits: hits)
            let center = DeviceActivityCenter()
            if selection.pickedCount > 0, !center.activities.contains(LimitPlan.activity) {
                try monitor(selection, minutes: minutes, center: center)
            }
        })

    private static func monitor(_ selection: FamilyActivitySelection, minutes: Int, center: DeviceActivityCenter) throws {
        do {
            try center.startMonitoring(LimitPlan.activity, during: LimitPlan.schedule,
                                       events: LimitPlan.events(selection, minutes: minutes))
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
