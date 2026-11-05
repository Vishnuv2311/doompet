import SwiftUI
import WidgetKit

/// Whether any of DoomPet's widgets is on the phone, from Apple's list of placed widgets' kinds
nonisolated enum WidgetSteps {
    static func added(_ kinds: [String]) -> Bool {
        kinds.contains { WidgetKinds.all.contains($0) }
    }
}

/// Setup's last step: Cat on the Home Screen or the Lock Screen. iPhone doesn't let apps add widgets, so it shows
/// the three taps, and "I added it" checks Apple's list.
struct WidgetsScreen: View {
    /// What the widget will show today
    let face: WidgetFace
    let onDone: () -> Void

    enum Place: Hashable { case home, lock }

    @State private var place = Place.home
    @State private var notThere = false

    var body: some View {
        Page {
            HStack(alignment: .top, spacing: 10) {
                StageView(day: CatDay(hits: 0, limitMinutes: Ledger.defaultMinutes), lights: .warm, size: 64)
                    .frame(width: 80, height: 70)
                Text("I'll be on your Home Screen. Watching.")
                    .tH3(15)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(.card))
            }
            .padding(.top, 8)
            Text("Keep Cat where you look.").tBig().padding(.top, 22)
            Text("It changes with every hit. iPhone doesn't let apps add widgets themselves, so it's three taps.")
                .tBody()
                .padding(.top, 8)
            CatSmallFace(face: face)
                .padding(14)
                .frame(width: 170, height: 170)
                .background(RoundedRectangle(cornerRadius: 26, style: .continuous).fill(.card))
                .frame(maxWidth: .infinity)
                .padding(.top, 22)
            Picker("Where", selection: $place) {
                Text("Home Screen").tag(Place.home)
                Text("Lock Screen").tag(Place.lock)
            }
            .pickerStyle(.segmented)
            .padding(.top, 22)
            VStack(alignment: .leading, spacing: 12) {
                ForEach(Array(steps.enumerated()), id: \.offset) { index, step in
                    HStack(alignment: .firstTextBaseline, spacing: 12) {
                        Text("\(index + 1)").tH3(15).frame(width: 18)
                        Text(step).tBody(.t1)
                    }
                }
            }
            .padding(.top, 18)
            if notThere {
                Text("Cat isn't there yet.").tSm().padding(.top, 14)
            }
        } actions: {
            Button("I added it", action: check).buttonStyle(OrangeButtonStyle())
            Button("Not now", action: onDone).buttonStyle(QuietButtonStyle()).padding(.top, 6)
        }
    }

    private var steps: [String] {
        switch place {
        case .home: ["Touch and hold an empty spot.", "Tap Edit, then Add Widget.", "Find DoomPet and pick a size."]
        case .lock: ["Touch and hold the Lock Screen.", "Tap Customize, then Lock Screen.", "Tap under the clock and pick DoomPet."]
        }
    }

    private func check() {
        WidgetCenter.shared.getCurrentConfigurations { result in
            let kinds = (try? result.get())?.map(\.kind) ?? []
            Task { @MainActor in
                if WidgetSteps.added(kinds) { onDone() } else { notThere = true }
            }
        }
    }
}

#Preview("Dark") {
    WidgetsScreen(face: .alive(CatDay(hits: 0, limitMinutes: 45), minutes: 0, limit: 45)) {}.preferredColorScheme(.dark)
}
