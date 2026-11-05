import SwiftUI

/// Cat's Home Screen widgets, drawn in the widget and in setup's preview (the app can't import the widget's code)
struct CatSmallFace: View {
    let face: WidgetFace

    var body: some View {
        VStack(spacing: 4) {
            StageView(day: face.day, lights: face.lights, size: 96)
                .opacity(face == .watchingNothing ? 0.45 : 1)
                .frame(maxHeight: .infinity)
            Text(face.healthLine).tSm(face == .watchingNothing ? .t2 : .t1)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
    }
}

struct CatMediumFace: View {
    let face: WidgetFace

    var body: some View {
        HStack(spacing: 12) {
            StageView(day: face.day, lights: face.lights, size: 104)
                .opacity(face == .watchingNothing ? 0.45 : 1)
            VStack(alignment: .leading, spacing: 6) {
                Text(face.status).tH3().lineLimit(2).minimumScaleFactor(0.85)
                if let minutes = face.minutesLine { Text(minutes).tSm() }
                if let day = face.day, face != .watchingNothing { HealthSegments(day: day).padding(.top, 4) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

/// Health left today, one segment a hit
struct HealthSegments: View {
    let day: CatDay

    var body: some View {
        HStack(spacing: 3) {
            ForEach(0..<day.limitHits, id: \.self) { index in
                Capsule()
                    .fill(index < day.health ? Color(uiColor: Palette.accent) : .track)
                    .frame(height: 6)
            }
        }
        .accessibilityHidden(true)
    }
}

extension WidgetFace {
    /// The day to draw; watching nothing shows the healthy Cat, dimmed
    var day: CatDay? {
        switch self {
        case .watchingNothing: CatDay(hits: 0, limitMinutes: Ledger.defaultMinutes)
        case .alive(let day, _, _), .dead(let day, _): day
        }
    }

    var lights: StageView.Lights {
        switch self {
        case .watchingNothing: .off
        case .alive: .warm
        case .dead: .cold
        }
    }

    var status: String {
        switch self {
        case .watchingNothing: "Cat is watching nothing."
        case .alive(let day, _, _), .dead(let day, _): day.status
        }
    }

    var healthLine: String {
        switch self {
        case .watchingNothing: "Watching nothing"
        case .alive(let day, _, _), .dead(let day, _): "Health \(day.health) of \(day.limitHits)"
        }
    }

    var minutesLine: String? {
        switch self {
        case .watchingNothing: nil
        case .alive(_, let minutes, let limit): "\(minutes) of \(limit) minutes"
        case .dead(_, let limit): "\(limit) of \(limit) minutes"
        }
    }
}
