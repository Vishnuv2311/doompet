import SwiftUI

// Press feedback lands on press-in: strong ease-out, about 120 ms
private let press = Animation.timingCurve(0.23, 1, 0.32, 1, duration: 0.12)

/// The one big action on a screen: an orange capsule
struct OrangeButtonStyle: ButtonStyle {
    @Environment(\.isEnabled) private var isEnabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .modifier(TextStyle(size: 16, weight: 700, lineHeight: 20, color: .onAccent, relativeTo: .headline))
            .frame(maxWidth: .infinity, minHeight: 54)
            .padding(.horizontal, 20)
            .background(Capsule().fill(.accent))
            .contentShape(Capsule())
            .opacity(isEnabled ? 1 : 0.4)
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(press, value: configuration.isPressed)
    }
}

/// A second choice under the big one: plain grey text
struct QuietButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .modifier(TextStyle(size: 16, weight: 600, lineHeight: 20, color: .t2, relativeTo: .headline))
            .frame(maxWidth: .infinity, minHeight: 44)
            .contentShape(Rectangle())
            .opacity(configuration.isPressed ? 0.5 : 1)
            .animation(press, value: configuration.isPressed)
    }
}

/// A small capsule: a choice that can be on (the minutes chips) or a button that opens something
struct Chip: View {
    let title: String
    var on = false
    var systemImage: String?
    var trailingImage: String?
    var fill: Color = .card
    /// Shares a row's width with its neighbours, as the minutes chips do
    var stretch = false
    let action: () -> Void

    init(_ title: String, on: Bool = false, systemImage: String? = nil, trailingImage: String? = nil,
         fill: Color = .card, stretch: Bool = false, action: @escaping () -> Void) {
        self.title = title
        self.on = on
        self.systemImage = systemImage
        self.trailingImage = trailingImage
        self.fill = fill
        self.stretch = stretch
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let systemImage { Image(systemName: systemImage).font(.system(size: 13, weight: .semibold)) }
                Text(title)
                if let trailingImage { Image(systemName: trailingImage).font(.system(size: 12, weight: .semibold)) }
            }
            .modifier(TextStyle(size: 14, weight: 600, lineHeight: 18, color: on ? .selT : .t1, relativeTo: .subheadline))
            .lineLimit(1)
            .padding(.horizontal, 14)
            .frame(maxWidth: stretch ? .infinity : nil, minHeight: 34)
            .background(Capsule().fill(on ? .selBg : fill))
            .contentShape(Capsule())
        }
        .buttonStyle(ChipPress())
    }
}

private struct ChipPress: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(press, value: configuration.isPressed)
    }
}

/// A round glass button (back, minus, plus)
struct GlassCircle: View {
    let systemImage: String
    let label: String
    var size: CGFloat = 44
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: size * 0.42, weight: .semibold))
                .foregroundStyle(.t1)
                .frame(width: size, height: size)
                .background(Circle().fill(.glass))
                .overlay(Circle().strokeBorder(.glassLine, lineWidth: 0.5))
                .contentShape(Circle())
        }
        .buttonStyle(ChipPress())
        .accessibilityLabel(label)
    }
}
