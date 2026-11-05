import SwiftUI
import WidgetKit

/// Lock Screen: tinted by iOS into one tone, so text and a gauge only, no picture
struct CatLockWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: WidgetKinds.lock, provider: CatProvider()) { entry in
            CatLockView(face: entry.face)
                .containerBackground(for: .widget) { Color.clear }
        }
        .configurationDisplayName("Cat's health")
        .description("Cat's health today, on your Lock Screen.")
        .supportedFamilies([.accessoryCircular, .accessoryRectangular])
    }
}

private struct CatLockView: View {
    let face: WidgetFace
    @Environment(\.widgetFamily) private var family

    var body: some View {
        switch family {
        case .accessoryCircular: circular
        default: rectangular
        }
    }

    private var circular: some View {
        let day = face.day ?? CatDay(hits: 0, limitMinutes: Ledger.defaultMinutes)
        return Gauge(value: Double(face == .watchingNothing ? 0 : day.health), in: 0...Double(day.limitHits)) {
            Text("Health")
        } currentValueLabel: {
            Text(face == .watchingNothing ? "–" : "\(day.health)")
                .font(.manrope(18, 800))
        }
        .gaugeStyle(.accessoryCircularCapacity)
        .widgetAccentable()
        .accessibilityLabel(face.healthLine)
    }

    private var rectangular: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(face.status)
                .font(.manrope(15, 800))
                .lineLimit(2)
                .widgetAccentable()
            Text(face.healthLine)
                .font(.manrope(13, 600))
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
