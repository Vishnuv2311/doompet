import DeviceActivity
import FamilyControls
import SwiftUI

/// Cat today: alive with its health, dead under a cold light with the apps locked, or in the dark while Screen Time
/// is off. The limit opens as a sheet.
struct HomeScreen: View {
    let model: AppModel
    /// Cat's "Made it through yesterday." is up (RootView decides when); a touch anywhere takes it down
    var greeting: Binding<Bool> = .constant(false)

    @State private var editing = false
    @State private var asking = false
    /// Apple's answer about notes; until it has one, Home offers "Hear each hit"
    @State private var noteStatus = NoteStatus.on
    @Environment(\.scenePhase) private var phase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                Text("DoomPet")
                    .modifier(TextStyle(size: 15, weight: 800, lineHeight: 20))
                    .frame(height: 44)
                switch model.homeState {
                case .off: off
                case .noPicks: noPicks
                case .alive(let day): alive(day)
                case .dead(let day): dead(day)
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
            .frame(maxWidth: .infinity)
        }
        .scrollBounceBehavior(.basedOnSize)
        .background(.bg)
        .multilineTextAlignment(.center)
        .task(id: phase) { if phase == .active { noteStatus = await NoteAccess.live.status() } }
        .simultaneousGesture(TapGesture().onEnded { greeting.wrappedValue = false })
        .sensoryFeedback(trigger: greeting.wrappedValue) { _, up in up ? .success : nil }
        .onChange(of: greeting.wrappedValue) { _, up in
            if up { AccessibilityNotification.Announcement(HomeCopy.goodMorning).post() }
        }
        .overlay { if asking { ContinuePointer() } }
        .animation(.easeOut(duration: 0.2), value: asking)
        .sheet(isPresented: $editing) {
            NavigationStack {
                AppsScreen(mode: .edit, selection: model.selection, minutes: model.limitMinutes) { selection, minutes in
                    model.save(selection, minutes: minutes)
                    editing = false
                }
            }
        }
    }

    private func alive(_ day: CatDay) -> some View {
        VStack(spacing: 0) {
            Text(day.status).tH1().padding(.top, 10)
            watching.padding(.top, 10)
            applyFailedLine
            noteAsk
            StageView(day: day, lights: .warm, size: 230).padding(.top, 4)
                .overlay(alignment: .topTrailing) {
                    if greeting.wrappedValue {
                        Text(HomeCopy.goodMorning)
                            .tSm(.t1)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(.raised, in: RoundedRectangle(cornerRadius: 18))
                            .shadow(color: .black.opacity(0.12), radius: 8, y: 2)
                            .accessibilityHidden(true)
                            // Clear of the Watching chip above the stage
                            .padding(.top, 20)
                            .transition(reduceMotion ? .opacity : .scale(scale: 0.6, anchor: .bottomLeading).combined(with: .opacity))
                    }
                }
                .animation(reduceMotion ? nil : .spring(response: 0.3, dampingFraction: 0.6), value: greeting.wrappedValue)
            MinutesToday(selection: model.selection, counted: model.setupDay ? day.hits * CatDay.minutesPerHit : nil)
            Chip("of \(model.limitMinutes) minutes", trailingImage: "pencil") { editing = true }
                .padding(.top, 8)
            HealthBar(day: day).padding(.top, 16)
            Text("Health \(Text("\(day.health) of \(day.limitHits)").foregroundStyle(.t1))")
                .tSm()
                .padding(.top, 8)
        }
    }

    private func dead(_ day: CatDay) -> some View {
        VStack(spacing: 0) {
            Text(day.status).tH1().padding(.top, 10)
            Button { editing = true } label: {
                HStack(spacing: 6) {
                    Image(systemName: "lock").font(.system(size: 12, weight: .semibold))
                    PicksLine(selection: model.selection, shown: 2)
                    Text("locked till midnight")
                }
                .capsuleLabel()
            }
            .buttonStyle(.plain)
            .padding(.top, 10)
            applyFailedLine
            noteAsk
            StageView(day: day, lights: .cold, size: 250).padding(.top, 6)
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text("OBITUARY").tXs()
                    Spacer()
                    Text(HomeCopy.date(.now)).tSm()
                }
                Text(HomeCopy.obituary(limitMinutes: model.limitMinutes))
                    .tH3(16)
                    .multilineTextAlignment(.leading)
            }
            .padding(16)
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(.card))
            .padding(.top, 4)
            Button("Bring Cat back early") { editing = true }
                .buttonStyle(QuietButtonStyle())
                .padding(.top, 6)
        }
    }

    private var off: some View {
        VStack(spacing: 0) {
            Text("Cat can't see a thing.").tH1().padding(.top, 10)
            HStack(spacing: 6) {
                Circle().fill(.t2).frame(width: 7, height: 7)
                Text("Watching nothing")
            }
            .capsuleLabel()
            .padding(.top, 10)
            StageView(day: nil, lights: .off, size: 220).padding(.top, 4)
            Text("No minutes, no hits, no locks until Screen Time is on.")
                .tBody()
                .frame(maxWidth: 290)
            AskAppleButton("Turn on Screen Time", access: model.screenTime, asking: $asking) { outcome in
                guard outcome == .approved else { return }
                model.approved()
                if model.selection.pickedCount == 0 { editing = true }
            }
            .padding(.top, 16)
            Text("Apple asks for Face ID or your passcode.").tSm().padding(.top, 10)
        }
    }

    private var noPicks: some View {
        VStack(spacing: 0) {
            Text("Cat is watching nothing.").tH1().padding(.top, 10)
            applyFailedLine
            StageView(day: nil, lights: .off, size: 220).padding(.top, 4)
            Text("Pick the apps that hurt Cat. Nothing counts until you do.")
                .tBody()
                .frame(maxWidth: 290)
            Button("Pick apps") { editing = true }
                .buttonStyle(OrangeButtonStyle())
                .padding(.top, 16)
        }
    }

    private var watching: some View {
        Button { editing = true } label: {
            HStack(spacing: 6) {
                Circle().fill(Color.accent).frame(width: 7, height: 7)
                Text("Watching")
                PicksLine(selection: model.selection)
                Image(systemName: "chevron.down").font(.system(size: 11, weight: .bold))
            }
            .capsuleLabel()
        }
        .buttonStyle(.plain)
    }

    /// For people set up before notes were asked in setup
    @ViewBuilder private var noteAsk: some View {
        if HomeCopy.showsNoteAsk(noteStatus) {
            Button {
                Task {
                    _ = await NoteAccess.live.request()
                    noteStatus = await NoteAccess.live.status()
                }
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: "bell").font(.system(size: 12, weight: .semibold))
                    Text("Hear each hit")
                }
                .capsuleLabel()
            }
            .buttonStyle(.plain)
            .padding(.top, 8)
        }
    }

    @ViewBuilder private var applyFailedLine: some View {
        if model.applyFailed {
            Text("Screen Time didn't take the limit. Save it again.")
                .tSm(.danger)
                .padding(.top, 8)
        }
    }
}

/// Today's minutes in the picked apps, drawn by the Report extension: only it may see the number. Its data comes by
/// the hour and counts from midnight, so on setup day Home shows the minutes the hits stand for instead.
private struct MinutesToday: View {
    let selection: FamilyActivitySelection
    /// Setup day's minutes, in 5-minute steps; nil on other days
    let counted: Int?

    var body: some View {
        if let counted {
            Text("\(counted)")
                .tNum()
                .frame(maxWidth: .infinity)
                .frame(height: 100)
                .accessibilityLabel("\(counted) minutes today")
        } else {
            fromScreenTime
        }
    }

    @ViewBuilder private var fromScreenTime: some View {
        #if DEBUG
        if DebugFakes.current.hits != nil {
            // The Simulator has no Screen Time data; a stand-in keeps the layout honest
            Text("28").tNum().frame(height: 100)
        } else {
            report
        }
        #else
        report
        #endif
    }

    private var report: some View {
        // No devices: only this iPhone, where the hits are counted
        let today = Calendar.autoupdatingCurrent.dateInterval(of: .day, for: .now)!
        return DeviceActivityReport(.totalActivity, filter: DeviceActivityFilter(
            segment: .daily(during: today), applications: selection.applicationTokens,
            categories: selection.categoryTokens, webDomains: selection.webDomainTokens))
            .frame(height: 100)
    }
}

/// Health left today, as a bar
private struct HealthBar: View {
    let day: CatDay

    var body: some View {
        Capsule()
            .fill(.track)
            .frame(width: 190, height: 6)
            .overlay(alignment: .leading) {
                Capsule()
                    .fill(Color.accent)
                    .frame(width: 190 * CGFloat(day.health) / CGFloat(day.limitHits))
            }
            .accessibilityHidden(true)
    }
}

private extension View {
    /// The small status capsules under Home's title
    func capsuleLabel() -> some View {
        modifier(TextStyle(size: 12, weight: 600, lineHeight: 16, relativeTo: .caption))
            .lineLimit(1)
            .padding(.horizontal, 12)
            .frame(minHeight: 30)
            .background(Capsule().fill(.card))
    }
}
