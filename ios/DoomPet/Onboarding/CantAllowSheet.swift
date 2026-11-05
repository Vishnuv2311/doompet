import SwiftUI

/// Apple refused by itself: why, where to fix it, and the way to ask again. Sized to its content.
struct CantAllowSheet: View {
    let problem: AccessProblem
    let onAskAgain: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var height: CGFloat = 420

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Image(systemName: problem.symbol)
                .font(.system(size: 21, weight: .medium))
                .foregroundStyle(.t1)
                .frame(width: 48, height: 48)
                .background(Circle().fill(.glass))
            Text(problem.title).tH2().padding(.top, 14)
            Text(problem.body).tBody().padding(.top, 8)
            HStack(spacing: 6) {
                Image(systemName: "chevron.right").font(.system(size: 11, weight: .bold))
                Text(problem.fix)
            }
            .modifier(TextStyle(size: 13, weight: 600, lineHeight: 16, relativeTo: .footnote))
            .padding(.horizontal, 12)
            .frame(minHeight: 32)
            .background(Capsule().fill(.glass))
            .padding(.top, 14)
            Button("Ask Apple again", action: onAskAgain)
                .buttonStyle(OrangeButtonStyle())
                .padding(.top, 24)
            Button("Not now") { dismiss() }
                .buttonStyle(QuietButtonStyle())
                .padding(.top, 4)
        }
        .padding(.horizontal, 20)
        .padding(.top, 30)
        .fixedSize(horizontal: false, vertical: true)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
        .presentationDetents([.height(height)])
        .presentationDragIndicator(.visible)
        // Solid, as on the board: glass lets the screen behind show through the text
        .presentationBackground(.sheet)
    }
}

#Preview("Passcode") {
    Color.bg.sheet(isPresented: .constant(true)) { CantAllowSheet(problem: .passcode) {} }
}

#Preview("Offline, light") {
    Color.bg.sheet(isPresented: .constant(true)) { CantAllowSheet(problem: .offline) {} }
        .preferredColorScheme(.light)
}
