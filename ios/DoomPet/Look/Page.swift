import SwiftUI

/// A Night stage screen: content that scrolls when it has to (large text, small phones), with its actions held
/// above the home indicator
struct Page<Content: View, Actions: View>: View {
    private let alignment: HorizontalAlignment
    private let content: Content
    private let actions: Actions

    init(alignment: HorizontalAlignment = .leading, @ViewBuilder content: () -> Content,
         @ViewBuilder actions: () -> Actions) {
        self.alignment = alignment
        self.content = content()
        self.actions = actions()
    }

    var body: some View {
        ScrollView {
            VStack(alignment: alignment, spacing: 0) { content }
                .frame(maxWidth: .infinity, alignment: Alignment(horizontal: alignment, vertical: .top))
                .padding(.horizontal, 20)
                .padding(.bottom, 16)
        }
        .scrollBounceBehavior(.basedOnSize)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            VStack(alignment: alignment, spacing: 0) { actions }
                .padding(.horizontal, 20)
                .padding(.top, 8)
                .padding(.bottom, 8)
                .background(.bg)
        }
        .background(.bg)
    }
}
