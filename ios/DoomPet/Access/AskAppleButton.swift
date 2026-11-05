import SwiftUI

/// Asks Apple for Screen Time. While Apple's alert is up, asking is true so the screen can show ContinuePointer;
/// when Apple refuses by itself, the Can't allow sheet says why. A yes or a no goes to onOutcome.
struct AskAppleButton: View {
    private let title: String
    private let access: ScreenTimeAccess
    @Binding private var asking: Bool
    private let onOutcome: (AccessOutcome) -> Void
    @State private var problem: AccessProblem?

    init(_ title: String, access: ScreenTimeAccess, asking: Binding<Bool>,
         onOutcome: @escaping (AccessOutcome) -> Void) {
        self.title = title
        self.access = access
        _asking = asking
        self.onOutcome = onOutcome
    }

    var body: some View {
        Button(title) { Task { await ask() } }
            .buttonStyle(OrangeButtonStyle())
            .disabled(asking)
            .sheet(item: $problem) { problem in
                CantAllowSheet(problem: problem) {
                    self.problem = nil
                    // Apple's alert comes up once the sheet has gone
                    Task {
                        try? await Task.sleep(for: .milliseconds(450))
                        await ask()
                    }
                }
            }
            #if DEBUG
            .task {
                if DebugFakes.current.autoAsk { await ask() }
            }
            #endif
    }

    private func ask() async {
        asking = true
        let outcome = await access.request()
        asking = false
        if case .problem(let found) = outcome {
            problem = found
        } else {
            onOutcome(outcome)
        }
    }
}

/// Points at Continue on Apple's alert, the one step DoomPet can't take for the person
struct ContinuePointer: View {
    var body: some View {
        GeometryReader { geometry in
            VStack(alignment: .leading, spacing: 4) {
                Image(systemName: "arrow.up")
                    .font(.system(size: 30, weight: .bold))
                    .foregroundStyle(.accent)
                Text("Tap Continue.").tH3()
                Text("Cat can't do this part.").tSm()
            }
            .padding(.leading, geometry.size.width * 0.27)
            .padding(.top, geometry.size.height * 0.64)
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
        .accessibilityHidden(true)
        .transition(.opacity)
    }
}
