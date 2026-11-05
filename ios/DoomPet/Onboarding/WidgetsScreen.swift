import SwiftUI
import WidgetKit

/// Whether any of DoomPet's widgets is on the phone, from Apple's list of placed widgets' kinds
nonisolated enum WidgetSteps {
    static func added(_ kinds: [String]) -> Bool {
        kinds.contains { WidgetKinds.all.contains($0) }
    }
}

/// Setup's last step: Cat on the Home Screen. As in Duolingo's and Luvu's, Cat asks in a bubble and the real widget
/// sits in a drawn phone; the taps come in a sheet after "Add widget", because iPhone doesn't let apps add widgets.
struct WidgetsScreen: View {
    /// What the widget will show today
    let face: WidgetFace
    let onDone: () -> Void

    @State private var showingSteps = false

    var body: some View {
        Page {
            HStack(alignment: .center, spacing: 6) {
                StageView(day: CatDay(hits: 0, limitMinutes: Ledger.defaultMinutes), lights: .warm, size: 64)
                    .frame(width: 84, height: 72)
                Text("I'll be on your Home Screen. Watching.")
                    .tH3(15)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 11)
                    .background(SpeechBubble().fill(.card))
            }
            .padding(.top, 8)
            Text("Keep Cat where you look.").tBig().padding(.top, 20)
            Text("It changes with every hit.").tBody().padding(.top, 8)
            PhoneWithWidget(face: face)
                .frame(maxWidth: .infinity)
                .padding(.top, 24)
        } actions: {
            Button("Add widget") { showingSteps = true }.buttonStyle(OrangeButtonStyle())
            Button("Not now", action: onDone).buttonStyle(QuietButtonStyle()).padding(.top, 6)
        }
        .sheet(isPresented: $showingSteps) {
            WidgetStepsSheet(onAdded: {
                showingSteps = false
                onDone()
            })
            .presentationDetents([.medium])
            .presentationDragIndicator(.visible)
        }
    }
}

/// A rounded bubble with its tail on the left, pointing at Cat
private struct SpeechBubble: Shape {
    func path(in rect: CGRect) -> Path {
        var path = Path(roundedRect: rect, cornerRadius: 18, style: .continuous)
        let y = rect.midY
        path.move(to: CGPoint(x: rect.minX + 1, y: y - 7))
        path.addLine(to: CGPoint(x: rect.minX - 8, y: y))
        path.addLine(to: CGPoint(x: rect.minX + 1, y: y + 7))
        path.closeSubpath()
        return path
    }
}

/// A drawn iPhone's Home Screen with Cat's small widget top left among placeholder apps, fading out at the bottom
private struct PhoneWithWidget: View {
    let face: WidgetFace

    private let tile: CGFloat = 52
    private let gap: CGFloat = 14

    var body: some View {
        let widget = tile * 2 + gap
        VStack(spacing: 0) {
            Capsule().fill(.track).frame(width: 64, height: 18).padding(.top, 12)
            HStack(alignment: .top, spacing: gap) {
                // Drawn at a real small widget's size (170 pt), then scaled into the 2 × 2 slot
                CatSmallFace(face: face)
                    .padding(16)
                    .frame(width: 170, height: 170)
                    .background(RoundedRectangle(cornerRadius: 30, style: .continuous).fill(.bg))
                    .scaleEffect(widget / 170)
                    .frame(width: widget, height: widget)
                    .shadow(color: .black.opacity(0.12), radius: 8, y: 3)
                VStack(spacing: gap) {
                    HStack(spacing: gap) { app; app }
                    HStack(spacing: gap) { app; app }
                }
            }
            .padding(.top, 22)
            HStack(spacing: gap) { app; app; app; app }.padding(.top, gap)
            HStack(spacing: gap) { app; app; app; app }.padding(.top, gap)
            Spacer(minLength: 0)
        }
        .frame(width: widget + gap + tile * 2 + gap + 44, height: 330)
        .background(RoundedRectangle(cornerRadius: 44, style: .continuous).fill(.card))
        .overlay(RoundedRectangle(cornerRadius: 44, style: .continuous).strokeBorder(.track, lineWidth: 8))
        .mask(LinearGradient(stops: [.init(color: .black, location: 0.62), .init(color: .clear, location: 1)],
                             startPoint: .top, endPoint: .bottom))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Cat's widget on a Home Screen")
    }

    private var app: some View {
        RoundedRectangle(cornerRadius: 13, style: .continuous).fill(.track).frame(width: tile, height: tile)
    }
}

/// The taps, for either screen. "I added it" checks Apple's list of DoomPet widgets on the phone.
private struct WidgetStepsSheet: View {
    let onAdded: () -> Void

    enum Place: Hashable { case home, lock }

    @State private var place = Place.home
    @State private var notThere = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("Three taps").tH2().padding(.top, 28)
            Picker("Where", selection: $place) {
                Text("Home Screen").tag(Place.home)
                Text("Lock Screen").tag(Place.lock)
            }
            .pickerStyle(.segmented)
            .padding(.top, 16)
            VStack(alignment: .leading, spacing: 14) {
                ForEach(Array(steps.enumerated()), id: \.offset) { index, step in
                    HStack(alignment: .firstTextBaseline, spacing: 12) {
                        Text("\(index + 1)")
                            .tSm(.selT)
                            .frame(width: 24, height: 24)
                            .background(Circle().fill(.selBg))
                        Text(step).tBody(.t1)
                    }
                }
            }
            .padding(.top, 20)
            if notThere {
                Text("Cat isn't there yet.").tSm().padding(.top, 14)
            }
            Spacer(minLength: 16)
            Button("I added it", action: check).buttonStyle(OrangeButtonStyle())
        }
        .padding(.horizontal, 20)
        .padding(.bottom, 8)
        .background(.sheet)
    }

    private var steps: [String] {
        switch place {
        case .home: ["Touch and hold an empty spot.", "Tap Edit, then Add Widget.", "Find DoomPet and pick a size."]
        case .lock: ["Touch and hold the Lock Screen.", "Tap Customize, then Lock Screen.", "Tap under the clock and pick DoomPet."]
        }
    }

    private func check() {
        Task {
            let kinds = (try? await WidgetCenter.shared.currentConfigurations())?.map(\.kind) ?? []
            if WidgetSteps.added(kinds) { onAdded() } else { notThere = true }
        }
    }
}

#Preview("Dark") {
    WidgetsScreen(face: .alive(CatDay(hits: 1, limitMinutes: 45), minutes: 5, limit: 45)) {}.preferredColorScheme(.dark)
}
