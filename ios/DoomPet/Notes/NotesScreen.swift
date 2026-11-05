import SwiftUI

/// Setup, after Apps: Cat asks to be heard. Whatever Apple answers, setup goes on to the widgets.
struct NotesScreen: View {
    let access: NoteAccess
    let onDone: () -> Void

    var body: some View {
        Page {
            StageView(day: CatDay(hits: 1, limitMinutes: Ledger.defaultMinutes), lights: .warm, size: 120)
                .frame(maxWidth: .infinity)
                .padding(.top, 8)
            Text("Cat can only scream through notifications.").tBig().padding(.top, 18)
            Text("Only when Cat is hit. Nothing else.").tBody().padding(.top, 8)
            VStack(spacing: 8) {
                MockNote(time: "now", text: "Cat took a hit. 30 of 45 minutes.", day: CatDay(hits: 6, limitMinutes: 45))
                MockNote(time: "10:41", text: "5 minutes left. Cat is bracing.", day: CatDay(hits: 8, limitMinutes: 45))
            }
            .padding(.top, 22)
            VStack(alignment: .leading, spacing: 12) {
                Row(symbol: "bolt.fill", text: "A short note at each hit.")
                Row(symbol: "hourglass", text: "A warning 5 minutes before the end.")
            }
            .padding(.top, 22)
        } actions: {
            Button("Allow notifications") {
                Task {
                    _ = await access.request()
                    onDone()
                }
            }
            .buttonStyle(OrangeButtonStyle())
            Button("Not now", action: onDone).buttonStyle(QuietButtonStyle()).padding(.top, 6)
        }
    }
}

/// A note as iOS draws one with a picture: the app's icon on the left, the picture on the right
private struct MockNote: View {
    let time: String
    let text: String
    let day: CatDay

    var body: some View {
        HStack(alignment: .center, spacing: 10) {
            Image("AppMark").resizable().scaledToFit()
                .frame(width: 34, height: 34)
                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
            VStack(alignment: .leading, spacing: 2) {
                HStack {
                    Text("DoomPet").tSm(.t1)
                    Spacer()
                    Text(time).tSm()
                }
                Text(text).tBody(.t1)
            }
            Image(day.art).resizable().scaledToFit()
                .frame(width: 40, height: 40)
                .background(RoundedRectangle(cornerRadius: 8, style: .continuous).fill(.raised))
                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
        }
        .padding(12)
        .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(.card))
        .accessibilityElement(children: .combine)
    }
}

private struct Row: View {
    let symbol: String
    let text: String

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: symbol).font(.system(size: 14, weight: .semibold)).foregroundStyle(.t2).frame(width: 20)
            Text(text).tBody(.t1)
        }
    }
}

#Preview("Dark") { NotesScreen(access: .live) {}.preferredColorScheme(.dark) }
