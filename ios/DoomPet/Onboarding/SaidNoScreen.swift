import SwiftUI

/// After a Don't Allow: what Apple's alert actually lets DoomPet do, a way to ask again, and a way in without it
struct SaidNoScreen: View {
    let access: ScreenTimeAccess
    let onApproved: () -> Void
    let onLookAround: () -> Void

    @State private var asking = false

    var body: some View {
        Page {
            Image("cat_worried")
                .resizable()
                .scaledToFit()
                .frame(width: 112, height: 112)
                .padding(.leading, -6)
                .padding(.top, 4)
                .accessibilityLabel("Cat, worried")
            Text("Then Cat can't see the clock.")
                .tH1()
                .padding(.top, 10)
            Text("Nothing counts and nothing locks. Cat just sits here.")
                .tBody()
                .padding(.top, 8)
            Text("WHAT APPLE'S ALERT MEANS HERE")
                .tXs()
                .padding(.top, 22)
            VStack(spacing: 0) {
                MeaningRow(symbol: "clock", name: "Cat hears when 5 minutes pass", detail: "Only in the apps you pick")
                RowDivider()
                MeaningRow(symbol: "lock", name: "DoomPet locks those apps", detail: "When their time is up")
                RowDivider()
                MeaningRow(symbol: "eye.slash", name: "Apple keeps the rest",
                           detail: "What you watch, type or send never reaches DoomPet")
            }
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(.card))
            .padding(.top, 8)
        } actions: {
            Text("Apple asks twice: tap Continue, then allow with Face ID or your passcode.")
                .tSm()
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
                .padding(.bottom, 12)
            AskAppleButton("Ask Apple again", access: access, asking: $asking) { outcome in
                if outcome == .approved { onApproved() }
            }
            Button("Look around first", action: onLookAround)
                .buttonStyle(QuietButtonStyle())
                .padding(.top, 4)
        }
        .overlay { if asking { ContinuePointer() } }
        .animation(.easeOut(duration: 0.2), value: asking)
    }
}

private struct MeaningRow: View {
    let symbol: String
    let name: String
    let detail: String

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: symbol)
                .font(.system(size: 16, weight: .medium))
                .foregroundStyle(.t1)
                .frame(width: 34, height: 34)
                .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(.glass))
            VStack(alignment: .leading, spacing: 1) {
                Text(name).tH3(15)
                Text(detail).modifier(TextStyle(size: 12, weight: 600, lineHeight: 16, color: .t2, relativeTo: .caption))
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .frame(minHeight: 60)
        .accessibilityElement(children: .combine)
    }
}

/// A hairline between rows of a card, starting where the text does
struct RowDivider: View {
    var inset: CGFloat = 62

    var body: some View {
        Rectangle().fill(.line).frame(height: 0.5).padding(.leading, inset)
    }
}

#Preview("Dark") {
    NavigationStack {
        SaidNoScreen(access: ScreenTimeAccess(isOn: { false }, request: { .saidNo }), onApproved: {}, onLookAround: {})
    }
    .preferredColorScheme(.dark)
}

#Preview("Light") {
    NavigationStack {
        SaidNoScreen(access: ScreenTimeAccess(isOn: { false }, request: { .saidNo }), onApproved: {}, onLookAround: {})
    }
    .preferredColorScheme(.light)
}
