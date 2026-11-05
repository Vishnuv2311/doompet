import DeviceActivity
import Foundation

// Counts Cat's hits: Screen Time calls this at every 5-minute mark of use in the picked apps, and when each
// schedule's interval starts (the day's at midnight, setup day's at the setup minute). It runs in about 6 MB, so it only reads and writes the ledger, sets the lock and signals DoomPet.
// The class name must match NSExtensionPrincipalClass in Info.plist.
class DeviceActivityMonitorExtension: DeviceActivityMonitor {
    override func intervalDidStart(for activity: DeviceActivityName) {
        super.intervalDidStart(for: activity)
        if MonitorSteps.onDayStart(ledger: .shared, now: .now) {
            Locks.lock(Ledger.shared.selection)
        } else {
            Locks.unlock()
        }
        LedgerSignal.post()
    }

    override func eventDidReachThreshold(_ event: DeviceActivityEvent.Name, activity: DeviceActivityName) {
        super.eventDidReachThreshold(event, activity: activity)
        let ledger = Ledger.shared
        let now = Date.now
        _ = MonitorSteps.onEvent(event.rawValue, activity: activity.rawValue, ledger: ledger, now: now)
        // Locked whenever today is dead, also for a mark fired again, so a restart never leaves the apps open
        if ledger.day(on: now).dead {
            Locks.lock(ledger.selection)
        }
        // DoomPet may be open: a changed limit fires the passed marks again within seconds
        LedgerSignal.post()
    }
}
