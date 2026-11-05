import SwiftUI

/// First launch: Cat in the spotlight, and what the deal is
struct WelcomeScreen: View {
    let onContinue: () -> Void

    var body: some View {
        Page(alignment: .center) {
            Text("DoomPet")
                .modifier(TextStyle(size: 15, weight: 800, lineHeight: 20))
                .padding(.top, 8)
            StageView(day: CatDay(hits: 0, limitMinutes: Ledger.defaultMinutes), lights: .warm, size: 236)
                .padding(.top, 26)
            Text("Meet your victim.")
                .tBig()
                .padding(.top, 34)
            Text("Every 5 minutes in your scroll apps is a hit. Cat can take 45 minutes a day.")
                .tBody()
                .frame(maxWidth: 300)
                .padding(.top, 10)
        } actions: {
            Button("Continue", action: onContinue).buttonStyle(OrangeButtonStyle())
        }
        .multilineTextAlignment(.center)
    }
}

#Preview("Dark") { WelcomeScreen {}.preferredColorScheme(.dark) }
#Preview("Light") { WelcomeScreen {}.preferredColorScheme(.light) }
