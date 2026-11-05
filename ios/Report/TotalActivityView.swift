import SwiftUI

// Home's big number, drawn in this extension's own process with the app's type and colours
struct TotalActivityView: View {
    let minutes: Int

    var body: some View {
        Text("\(minutes)")
            .tNum()
            .frame(maxWidth: .infinity)
            .accessibilityLabel("\(minutes) minutes today")
    }
}

#Preview {
    TotalActivityView(minutes: 28)
}
