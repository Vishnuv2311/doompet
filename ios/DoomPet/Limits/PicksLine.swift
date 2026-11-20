import FamilyControls
import ManagedSettings
import SwiftUI

/// One picked app, category or website. Apple draws its name and icon; DoomPet never learns either.
enum Pick: Hashable {
    case app(ApplicationToken)
    case category(ActivityCategoryToken)
    case site(WebDomainToken)

    static func all(in selection: FamilyActivitySelection) -> [Pick] {
        selection.applicationTokens.map(Pick.app) + selection.categoryTokens.map(Pick.category)
            + selection.webDomainTokens.map(Pick.site)
    }

    @ViewBuilder var label: some View {
        switch self {
        case .app(let token): Label(token)
        case .category(let token): Label(token)
        case .site(let token): Label(token)
        }
    }
}

/// The picks by name, the first few and then how many more
struct PicksLine: View {
    let selection: FamilyActivitySelection
    var shown = 3

    var body: some View {
        let picks = Pick.all(in: selection)
        HStack(spacing: 0) {
            // Keyed by the pick, not its place: Apple's Label keeps the first token it was given, so a swapped pick
            // at the same place would keep the old name
            ForEach(Array(picks.prefix(shown).enumerated()), id: \.element) { index, pick in
                if index > 0 { Text(", ") }
                pick.label.labelStyle(.titleOnly)
            }
            if picks.count > shown { Text(" +\(picks.count - shown)") }
        }
        .lineLimit(1)
    }
}

/// The first few picks' icons, overlapping
struct PickIcons: View {
    let selection: FamilyActivitySelection
    var size: CGFloat = 36

    var body: some View {
        let picks = Array(Pick.all(in: selection).prefix(3))
        HStack(spacing: -size * 0.22) {
            if picks.isEmpty {
                Image(systemName: "app.dashed")
                    .font(.system(size: size * 0.5, weight: .regular))
                    .foregroundStyle(.t2)
                    .frame(width: size, height: size)
                    .background(Circle().fill(.glass))
            }
            ForEach(picks, id: \.self) { pick in
                pick.label
                    .labelStyle(.iconOnly)
                    .frame(width: size, height: size)
                    .background(Circle().fill(.raised))
                    .clipShape(Circle())
                    .overlay(Circle().strokeBorder(.card, lineWidth: 3))
            }
        }
        .accessibilityHidden(true)
    }
}
