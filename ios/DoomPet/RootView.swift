import StoreKit
import SwiftUI

/// Setup until it's done, then Home. Finishing setup swaps the root, so back can't return to it.
struct RootView: View {
    @State private var model = AppModel()
    @Environment(\.scenePhase) private var phase
    @Environment(\.requestReview) private var requestReview
    /// Goes up each time DoomPet comes to the front, for the review check
    @State private var opens = 0
    /// Cat's "Made it through yesterday." is up
    @State private var greeting = false

    var body: some View {
        Group {
            if model.onboarded {
                HomeScreen(model: model, greeting: $greeting)
            } else {
                OnboardingFlow(model: model)
            }
        }
        .onChange(of: phase) { _, phase in
            if phase == .active {
                model.refresh()
                opens += 1
            }
        }
        .task(id: opens) {
            // Once Home has settled. Launch runs this twice (appearing, then becoming active), so nothing is
            // claimed before the first wait has ended uncancelled.
            try? await Task.sleep(for: .seconds(0.5))
            guard !Task.isCancelled else { return }
            // The first open of a good morning, Cat says so first, and nothing is asked while its line is up
            if model.claimGoodMorning() {
                greeting = true
                try? await Task.sleep(for: .seconds(2.6))
                greeting = false
                guard !Task.isCancelled else { return }
                try? await Task.sleep(for: .seconds(0.5))
            }
            // The review sheet doesn't land on the opening animation or on Cat's line
            try? await Task.sleep(for: .seconds(0.7))
            guard !Task.isCancelled, model.claimReview() else { return }
            requestReview()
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
                let midnight = Calendar.autoupdatingCurrent.nextDate(after: .now, matching: DateComponents(hour: 0, minute: 0),
                                                         matchingPolicy: .nextTime) ?? .now.addingTimeInterval(3600)
                try? await Task.sleep(for: .seconds(max(midnight.timeIntervalSinceNow, 0) + 1))
                model.refresh()
            }
        }
    }
}

/// Welcome → Screen Time → (Said no) → Apps and minutes → notes → widgets
private struct OnboardingFlow: View {
    let model: AppModel

    enum Step: Hashable { case access, saidNo, apps, notes, widgets }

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
                            model.save($0, minutes: $1, finish: false)
                            path.append(.notes)
                        }
                    case .notes:
                        NotesScreen(access: .live) { path.append(.widgets) }
                    case .widgets:
                        WidgetsScreen(face: .make(picks: model.selection.pickedCount, onboarded: true, day: model.day,
                                                  limitMinutes: model.limitMinutes),
                                      onDone: model.finishSetup)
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
        case "notes": path = [.access, .apps, .notes]
        case "widgets": path = [.access, .apps, .notes, .widgets]
        default: break
        }
        #endif
    }
}
