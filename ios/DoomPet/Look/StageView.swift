import SwiftUI

/// Cat on its stage: a soft spotlight from above and a pool of light under the paws. Warm while alive, cold once
/// dead, and only the pool while Screen Time is off.
struct StageView: View {
    enum Lights { case warm, cold, off }

    let day: CatDay?
    let lights: Lights
    /// Cat's size; the spotlight and the pool scale with it
    let size: CGFloat

    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let spot = size * 1.44
        ZStack {
            if lights != .off {
                Circle()
                    .fill(RadialGradient(stops: spotStops, center: .center, startRadius: 0, endRadius: spot / 2))
                    .frame(width: spot, height: spot)
            }
            Ellipse()
                .fill(poolColor)
                .frame(width: size * 0.88, height: size * 0.15)
                .offset(y: size * (470.0 / 512 - 0.5))  // under the paws, which sit at 470 of the picture's 512
            Image(day?.art ?? "cat_worried")
                .resizable()
                .scaledToFit()
                .frame(width: size, height: size)
                .accessibilityLabel(day?.artLabel ?? "Cat, worried")
        }
        .frame(width: spot, height: size * 1.1)
    }

    // The canvas's --spot and --pool for each theme, and .cold for death
    private var spotStops: [Gradient.Stop] {
        let dark = scheme == .dark
        switch (lights, dark) {
        case (.cold, true):
            return [.init(color: rgba(74, 85, 99, 0.62), location: 0), .init(color: rgba(74, 85, 99, 0.26), location: 0.45),
                    .init(color: rgba(14, 14, 15, 0), location: 1)]
        case (.cold, false):
            return [.init(color: rgba(127, 135, 148, 1), location: 0), .init(color: rgba(127, 135, 148, 1), location: 0.44),
                    .init(color: rgba(127, 135, 148, 0.55), location: 0.58), .init(color: rgba(255, 255, 255, 0), location: 0.76)]
        case (_, true):
            return [.init(color: rgba(116, 114, 111, 0.55), location: 0), .init(color: rgba(116, 114, 111, 0.24), location: 0.45),
                    .init(color: rgba(14, 14, 15, 0), location: 1)]
        case (_, false):
            return [.init(color: rgba(120, 121, 125, 1), location: 0), .init(color: rgba(120, 121, 125, 1), location: 0.44),
                    .init(color: rgba(120, 121, 125, 0.55), location: 0.58), .init(color: rgba(255, 255, 255, 0), location: 0.76)]
        }
    }

    private var poolColor: Color {
        switch (lights, scheme == .dark) {
        case (.cold, true): rgba(150, 185, 220, 0.12)
        case (.cold, false): rgba(20, 30, 45, 0.16)
        case (_, true): rgba(255, 190, 130, 0.11)
        case (_, false): rgba(28, 28, 30, 0.085)
        }
    }

    private func rgba(_ r: Double, _ g: Double, _ b: Double, _ a: Double) -> Color {
        Color(red: r / 255, green: g / 255, blue: b / 255, opacity: a)
    }
}

#Preview("Stages") {
    HStack {
        StageView(day: CatDay(hits: 0, limitMinutes: 45), lights: .warm, size: 110)
        StageView(day: CatDay(hits: 9, limitMinutes: 45), lights: .cold, size: 110)
        StageView(day: nil, lights: .off, size: 110)
    }
    .padding()
    .background(.bg)
}
