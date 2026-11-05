import SwiftUI
import WidgetKit

/// Home Screen: Cat at today's stage, small with its health, medium with the status and minutes too
struct CatWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: WidgetKinds.home, provider: CatProvider()) { entry in
            CatWidgetView(face: entry.face)
                .containerBackground(for: .widget) { Color.bg }
        }
        .configurationDisplayName("Cat")
        .description("Cat at today's stage. It changes with every hit.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

private struct CatWidgetView: View {
    let face: WidgetFace
    @Environment(\.widgetFamily) private var family

    var body: some View {
        switch family {
        case .systemMedium: CatMediumFace(face: face)
        default: CatSmallFace(face: face)
        }
    }
}
