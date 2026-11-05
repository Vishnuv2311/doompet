import SwiftUI

/// Setup until it's done, then Home. Finishing setup swaps the root, so back can't return to it.
struct RootView: View {
    @State private var model = AppModel()
    @Environment(\.scenePhase) private var phase

    var body: some View {
        Group {
            if model.onboarded {
                HomeScreen(model: model)
            } else {
                OnboardingFlow(model: model)
            }
        }
        .onChange(of: phase) { _, phase in
            if phase == .active { model.refresh() }
        }
        .task {
            // Apple's status can arrive after launch, or change while DoomPet is open
            for await on in model.screenTime.changes() {
                model.statusChanged(on)
            }
        }
        .task {
            // The Monitor recorded a hit, or a new day started, while DoomPet is open
            for await _ in LedgerSignal.changes() {
                model.refresh()
            }
        }
        .task {
            model.refresh()
            // Again just after midnight, so a screen left open rolls over to the new day
            while !Task.isCancelled {
                let midnight = Calendar.current.nextDate(after: .now, matching: DateComponents(hour: 0, minute: 0),
                                                         matchingPolicy: .nextTime) ?? .now.addingTimeInterval(3600)
                try? await Task.sleep(for: .seconds(max(midnight.timeIntervalSinceNow, 0) + 1))
                model.refresh()
            }
        }
    }
}

/// Welcome → Screen Time → (Said no) → Apps and minutes
private struct OnboardingFlow: View {
    let model: AppModel

    enum Step: Hashable { case access, saidNo, apps }

    @State private var path: [Step] = []

    var body: some View {
        NavigationStack(path: $path) {
            WelcomeScreen { path.append(model.access ? .apps : .access) }
                .toolbarVisibility(.hidden, for: .navigationBar)
                .navigationDestination(for: Step.self) { step in
                    switch step {
                    case .access:
                        AccessScreen(access: model.screenTime, onApproved: approved, onSaidNo: { path.append(.saidNo) })
                    case .saidNo:
                        SaidNoScreen(access: model.screenTime, onApproved: approved, onLookAround: model.lookAround)
                    case .apps:
                        AppsScreen(mode: .onboarding, selection: model.selection, minutes: model.limitMinutes) {
                            model.save($0, minutes: $1)
                        }
                    }
                }
        }
        .onAppear(perform: startAtFakeScreen)
    }

    private func approved() {
        model.approved()
        path.append(.apps)
    }

    private func startAtFakeScreen() {
        #if DEBUG
        switch DebugFakes.current.screen {
        case "access": path = [.access]
        case "saidno": path = [.access, .saidNo]
        case "apps": path = [.access, .apps]
        default: break
        }
        #endif
    }
}
