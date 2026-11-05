import SwiftUI

/// Why Cat needs Screen Time, then Apple's two steps. DoomPet points at Continue while Apple's alert is up.
struct AccessScreen: View {
    let access: ScreenTimeAccess
    let onApproved: () -> Void
    let onSaidNo: () -> Void

    @State private var asking = false

    var body: some View {
        Page {
            Text("Cat needs Screen Time to watch the clock.")
                .tH1()
                .padding(.top, 14)
            Text("It counts minutes in the apps you pick and locks them when Cat is done. It never sees what you watch or type.")
                .tBody()
                .padding(.top, 10)
        } actions: {
            VStack(spacing: 0) {
                Image("cat_worried")
                    .resizable()
                    .scaledToFit()
                    .frame(width: 150, height: 150)
                    .frame(maxWidth: .infinity, alignment: .trailing)
                    .padding(.trailing, 6)
                    .accessibilityLabel("Cat, worried")
                AskAppleButton("Turn on Screen Time", access: access, asking: $asking) { outcome in
                    if outcome == .approved { onApproved() } else { onSaidNo() }
                }
                .padding(.top, 12)
                Text("Apple asks for Face ID or your passcode.")
                    .tSm()
                    .padding(.top, 10)
            }
        }
        .overlay { if asking { ContinuePointer() } }
        .animation(.easeOut(duration: 0.2), value: asking)
    }
}

#Preview("Dark") {
    NavigationStack {
        AccessScreen(access: ScreenTimeAccess(isOn: { false }, request: { .saidNo }), onApproved: {}, onSaidNo: {})
    }
    .preferredColorScheme(.dark)
}

#Preview("Light") {
    NavigationStack {
        AccessScreen(access: ScreenTimeAccess(isOn: { false }, request: { .problem(.offline) }), onApproved: {},
                     onSaidNo: {})
    }
    .preferredColorScheme(.light)
}
