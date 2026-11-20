import FamilyControls
import SwiftUI

/// The limit: which apps hurt Cat (Apple's picker) and how many minutes a day they get, together. Used in setup and,
/// as an edit, from Home.
struct AppsScreen: View {
    enum Mode { case onboarding, edit }

    let mode: Mode
    let onDone: (FamilyActivitySelection, Int) -> Void

    @State private var selection: FamilyActivitySelection
    @State private var minutes: Int
    @State private var picking = false
    @Environment(\.dismiss) private var dismiss
    private let showsEarlier: Bool

    init(mode: Mode, selection: FamilyActivitySelection, minutes: Int,
         onDone: @escaping (FamilyActivitySelection, Int) -> Void) {
        self.mode = mode
        self.onDone = onDone
        showsEarlier = PicksCopy.showsEarlierLine(inSetup: mode == .onboarding, setupStart: Ledger.shared.setupStart(on: .now))
        _selection = State(initialValue: selection)
        _minutes = State(initialValue: minutes)
    }

    var body: some View {
        let count = selection.pickedCount
        Page {
            Text("Which apps hurt Cat?")
                .tH1()
                .padding(.top, 14)
            Text("Pick the ones you lose time in. Apple shows the list, and your picks stay with Screen Time.")
                .tBody()
                .padding(.top, 8)
            PicksCard(selection: selection) { picking = true }
                .padding(.top, 20)
            Text(PicksCopy.howLong(count))
                .tXs()
                .padding(.top, 26)
            HStack {
                GlassCircle(systemImage: "minus", label: "Five minutes less", size: 52) {
                    minutes = LimitPlan.stepped(minutes, by: -CatDay.minutesPerHit)
                }
                Spacer()
                VStack(spacing: 2) {
                    Text("\(minutes)")
                        .tNum(80)
                        .contentTransition(.numericText(value: Double(minutes)))
                    Text("minutes a day").tSm()
                }
                .accessibilityElement(children: .combine)
                Spacer()
                GlassCircle(systemImage: "plus", label: "Five minutes more", size: 52) {
                    minutes = LimitPlan.stepped(minutes, by: CatDay.minutesPerHit)
                }
            }
            .padding(.top, 10)
            HStack(spacing: 8) {
                ForEach(LimitPlan.chips, id: \.self) { chip in
                    Chip("\(chip)", on: chip == minutes, stretch: true) { minutes = chip }
                }
            }
            .padding(.top, 18)
            HitsCard(minutes: minutes, count: count, showsEarlier: showsEarlier)
                .padding(.top, 18)
        } actions: {
            Button(mode == .onboarding ? "Continue" : "Save") { onDone(selection, minutes) }
                .buttonStyle(OrangeButtonStyle())
                .disabled(!LimitPlan.savable(picks: count, inSetup: mode == .onboarding))
        }
        .animation(.snappy(duration: 0.2), value: minutes)
        .sensoryFeedback(.selection, trigger: minutes)
        .familyActivityPicker(isPresented: $picking, selection: $selection)
        .toolbar {
            if mode == .edit {
                ToolbarItem(placement: .cancellationAction) {
                    Button(role: .cancel) { dismiss() }
                }
            }
        }
    }
}

private struct PicksCard: View {
    let selection: FamilyActivitySelection
    let onChange: () -> Void

    var body: some View {
        let count = selection.pickedCount
        HStack(spacing: 12) {
            PickIcons(selection: selection)
            VStack(alignment: .leading, spacing: 2) {
                Text(PicksCopy.summary(apps: selection.applicationTokens.count, categories: selection.categoryTokens.count,
                                       sites: selection.webDomainTokens.count))
                    .tH3(16)
                if count > 0 {
                    PicksLine(selection: selection).tSm()
                }
            }
            Spacer(minLength: 8)
            Chip(count == 0 ? "Pick apps" : "Change", fill: .raised, action: onChange)
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(.card))
    }
}

/// One segment per hit, the last one red: the day Cat can take
private struct HitsCard: View {
    let minutes: Int
    let count: Int
    let showsEarlier: Bool

    var body: some View {
        let hits = CatDay(hits: 0, limitMinutes: minutes).limitHits
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: hits > 24 ? 2 : 4) {
                ForEach(0..<hits, id: \.self) { index in
                    RoundedRectangle(cornerRadius: 4, style: .continuous)
                        .fill(index == hits - 1 ? Color.danger : Color.accent)
                        .frame(height: 8)
                }
            }
            .accessibilityHidden(true)
            Text(PicksCopy.hitsLine(minutes)).tSm(.t1)
            Text(PicksCopy.endLine(minutes, count: count) + (showsEarlier ? " " + PicksCopy.earlierLine : "")).tSm()
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(.card))
    }
}

#Preview("Dark") {
    NavigationStack { AppsScreen(mode: .onboarding, selection: FamilyActivitySelection(), minutes: 45) { _, _ in } }
        .preferredColorScheme(.dark)
}

#Preview("Light, edit") {
    NavigationStack { AppsScreen(mode: .edit, selection: FamilyActivitySelection(), minutes: 10) { _, _ in } }
        .preferredColorScheme(.light)
}
