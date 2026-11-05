import SwiftUI
import WidgetKit

/// Cat on the Home Screen and the Lock Screen. The Monitor and the app reload the timelines at each hit and save.
@main
struct DoomPetWidgets: WidgetBundle {
    var body: some Widget {
        CatWidget()
        CatLockWidget()
    }
}

/// Kinds, shared with the app's "I added it" check (WidgetSteps)
enum WidgetKinds {
    static let home = "doompet.cat"
    static let lock = "doompet.cat.lock"
}

struct CatEntry: TimelineEntry {
    let date: Date
    let face: WidgetFace
}

/// Now and the next midnight, read from the ledger at each date; reloads come from the Monitor and the app
struct CatProvider: TimelineProvider {
    func placeholder(in context: Context) -> CatEntry {
        CatEntry(date: .now, face: .alive(CatDay(hits: 2, limitMinutes: 45), minutes: 10, limit: 45))
    }

    func getSnapshot(in context: Context, completion: @escaping (CatEntry) -> Void) {
        Manrope.register()
        completion(context.isPreview ? placeholder(in: context) : CatEntry(date: .now, face: .make(ledger: .shared, at: .now)))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<CatEntry>) -> Void) {
        Manrope.register()
        let ledger = Ledger.shared
        let entries = WidgetFace.dates(after: .now, calendar: .current).map { CatEntry(date: $0, face: .make(ledger: ledger, at: $0)) }
        completion(Timeline(entries: entries, policy: .never))
    }
}
